package com.aichat.features.chat

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aichat.core.data.datastore.SettingsDataStore
import com.aichat.core.domain.model.ApiCallException
import com.aichat.core.domain.model.AuthException
import com.aichat.core.domain.model.ChatDomain
import com.aichat.core.domain.model.MessageDomain
import com.aichat.core.domain.model.RateLimitException
import com.aichat.core.domain.repository.ChatRepository
import com.aichat.core.domain.repository.ContextSettingsRepository
import com.aichat.core.domain.repository.LongTermMemoryRepository
import com.aichat.core.domain.repository.MessageRepository
import com.aichat.core.domain.repository.ModelRepository
import com.aichat.core.domain.repository.WorkingMemoryRepository
import com.aichat.core.domain.usecase.MemoryContext
import com.aichat.core.domain.usecase.SendMessageUseCase
import com.aichat.core.domain.model.NetworkException
import com.aichat.core.model.AiProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val messageRepository: MessageRepository,
    private val modelRepository: ModelRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val settingsDataStore: SettingsDataStore,
    private val contextSettingsRepository: ContextSettingsRepository,
    private val workingMemoryRepository: WorkingMemoryRepository,
    private val longTermMemoryRepository: LongTermMemoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var currentChat: ChatDomain? = null
    private var userMessageText: String = ""
    private var observeMessagesJob: Job? = null

    fun loadChat(chatId: String) {
        viewModelScope.launch {
            val chat = chatRepository.getChatById(chatId) ?: return@launch
            currentChat = chat

            val cachedModels = modelRepository.getModels(chat.provider)
            val modelForChat = cachedModels.find { it.id == chat.modelId }
        val modelName = modelForChat?.name ?: chat.modelId
        val contextLimit = modelForChat?.contextLength ?: 0

        _uiState.value = _uiState.value.copy(
            modelName = modelName,
            contextLimit = contextLimit
        )

            // Load summary settings
            val contextSettings = contextSettingsRepository.getSettings(chatId)
            if (contextSettings != null) {
                _uiState.value = _uiState.value.copy(
                    summaryEvery = contextSettings.summaryEvery
                )
            }

            // Load memory context
            val wmId = chat.workingMemoryId
            if (wmId != null) {
                val workingMemory = workingMemoryRepository.getById(wmId)
                if (workingMemory != null) {
                    _uiState.value = _uiState.value.copy(
                        taskName = workingMemory.title
                    )
                }
            }

            // Load long-term memory (user info) for current profile
            val longTermMemories = longTermMemoryRepository.getByProfileId(chat.profileId).first()
            _uiState.value = _uiState.value.copy(
                userInfo = longTermMemories.map { Pair(it.key, it.value) }
            )

            // Load messages
            observeMessages(chatId)
        }
    }

    private fun observeMessages(chatId: String) {
        observeMessagesJob?.cancel()
        observeMessagesJob = viewModelScope.launch {
            messageRepository.getMessagesByChatId(chatId).collect { messages ->
                val totalTokens = messages.sumOf { it.totalTokens }
                val totalCost = messages.sumOf { it.costUsd }

                _uiState.value = _uiState.value.copy(
                    messages = messages,
                    totalTokens = totalTokens,
                    totalCost = totalCost
                )
            }
        }
    }

    fun updateMessageText(text: String) {
        userMessageText = text
    }

    fun sendMessage() {
        val text = userMessageText.trim()
        if (text.isEmpty() || currentChat == null) return

        val chat = currentChat!!
        _uiState.value = _uiState.value.copy(isLoading = true, error = null, streamingText = null)
        userMessageText = ""

        viewModelScope.launch {
            try {
                // Generate chat title from first message if still default
                val currentTitle = chatRepository.getChatById(chat.id)?.title
                if (currentTitle == "New Chat") {
                    val title = text.take(50).replace("\n", " ")
                    chatRepository.updateChatTitle(chat.id, title)
                }

                // Load messages history
                val history = messageRepository.getMessagesByChatId(chat.id).first()

                // Get custom API key from settings
                val customApiKey = when (chat.provider) {
                    AiProvider.OPENROUTER -> settingsDataStore.openRouterApiKey.first() ?: ""
                    AiProvider.DEEPSEEK -> settingsDataStore.deepSeekApiKey.first() ?: ""
                }

                // Build memory context from current state
                val memoryContext = MemoryContext(
                    taskName = _uiState.value.taskName,
                    userInfo = _uiState.value.userInfo
                )

                // Send request — useCase inserts user message into DB, returns result
                val result = sendMessageUseCase(
                    chatId = chat.id,
                    text = text,
                    provider = chat.provider,
                    modelId = chat.modelId,
                    messagesHistory = history,
                    customApiKey = customApiKey,
                    memoryContext = memoryContext
                )

                // Update total tokens and cost (assistant message only)
                val assMsg = result.assistantMessage
                val s = _uiState.value
                _uiState.value = _uiState.value.copy(
                    totalTokens = s.totalTokens + assMsg.totalTokens,
                    totalCost = s.totalCost + assMsg.costUsd
                )

                // Streaming animation
                val fullText = assMsg.text
                _uiState.value = _uiState.value.copy(isLoading = false, streamingText = "")

                for (i in fullText.indices) {
                    val partial = fullText.substring(0, i + 1)
                    _uiState.value = _uiState.value.copy(streamingText = partial)
                    delay(25)
                }

                // Done — insert assistant message into DB, then clear streaming
                messageRepository.insertMessage(result.assistantMessage)
                _uiState.value = _uiState.value.copy(streamingText = null)

            } catch (e: AuthException) {
                Log.e("ChatViewModel", "sendMessage auth error", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamingText = null,
                    error = "❌ Неверный API ключ"
                )
            } catch (e: RateLimitException) {
                Log.e("ChatViewModel", "sendMessage rate limited", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamingText = null,
                    error = "⏳ Превышен лимит запросов, подождите"
                )
            } catch (e: ApiCallException) {
                Log.e("ChatViewModel", "sendMessage api error: ${e.statusCode}", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamingText = null,
                    error = "⚠️ Ошибка сервера: ${e.message}"
                )
            } catch (e: NetworkException) {
                Log.e("ChatViewModel", "sendMessage network error", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamingText = null,
                    error = "🌐 Нет соединения с сервером"
                )
            } catch (e: Exception) {
                Log.e("ChatViewModel", "sendMessage failed", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    streamingText = null,
                    error = "❓ Неизвестная ошибка: ${e.message}"
                )
            }
        }
    }

    fun updateSummaryEvery(summaryEvery: Int) {
        val chatId = currentChat?.id ?: return
        viewModelScope.launch {
            val settings = com.aichat.core.domain.model.ContextSettingsDomain(
                chatId = chatId,
                summaryEvery = summaryEvery
            )
            contextSettingsRepository.upsertSettings(settings)
            _uiState.value = _uiState.value.copy(
                summaryEvery = summaryEvery
            )
        }
    }
}