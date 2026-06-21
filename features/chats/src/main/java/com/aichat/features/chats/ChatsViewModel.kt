package com.aichat.features.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aichat.core.domain.model.LongTermMemoryDomain
import com.aichat.core.domain.model.WorkingMemoryDomain
import com.aichat.core.domain.repository.LongTermMemoryRepository
import com.aichat.core.domain.repository.ProfileRepository
import com.aichat.core.domain.repository.WorkingMemoryRepository
import com.aichat.core.domain.usecase.CreateChatUseCase
import com.aichat.core.domain.usecase.DeleteChatUseCase
import com.aichat.core.domain.usecase.GetChatsUseCase
import com.aichat.core.model.AiProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ChatsViewModel @Inject constructor(
    private val getChatsUseCase: GetChatsUseCase,
    private val createChatUseCase: CreateChatUseCase,
    private val deleteChatUseCase: DeleteChatUseCase,
    private val profileRepository: ProfileRepository,
    private val workingMemoryRepository: WorkingMemoryRepository,
    private val longTermMemoryRepository: LongTermMemoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatsUiState())
    val uiState: StateFlow<ChatsUiState> = _uiState.asStateFlow()

    init {
        observeData()
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                profileRepository.getAllProfiles(),
                profileRepository.getActiveProfile()
            ) { profiles, activeProfile ->
                profiles to activeProfile
            }.collect { (profiles, activeProfile) ->
                _uiState.update { current ->
                    current.copy(
                        profiles = profiles,
                        activeProfile = activeProfile,
                        isSwitchingProfile = false,
                        isInitialized = true
                    )
                }
            }
        }

        viewModelScope.launch {
            profileRepository.getActiveProfile().collect { profile ->
                val id = profile?.id ?: return@collect
                loadChats(id)
                observeWorkingMemories(id)
                observeLongTermMemories(id)
            }
        }
    }

    private fun loadChats(profileId: String) {
        viewModelScope.launch {
            getChatsUseCase(profileId).collect { chats ->
                _uiState.value = _uiState.value.copy(chats = chats)
            }
        }
    }

    private fun observeWorkingMemories(profileId: String) {
        viewModelScope.launch {
            workingMemoryRepository.getByProfileId(profileId).collect { memories ->
                _uiState.value = _uiState.value.copy(workingMemories = memories)
            }
        }
    }

    private fun observeLongTermMemories(profileId: String) {
        viewModelScope.launch {
            longTermMemoryRepository.getByProfileId(profileId).collect { memories ->
                _uiState.value = _uiState.value.copy(longTermMemories = memories)
            }
        }
    }

    fun refreshChats() {
        val profile = _uiState.value.activeProfile ?: return
        loadChats(profile.id)
    }

    fun toggleMemoryDialog() {
        _uiState.value = _uiState.value.copy(showMemoryDialog = !_uiState.value.showMemoryDialog)
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            deleteChatUseCase(chatId)
        }
    }

    fun createProfile(name: String) {
        viewModelScope.launch {
            val created = profileRepository.createProfile(name)
            profileRepository.setActiveProfile(created.id)
        }
    }

    fun switchProfile(profileId: String) {
        _uiState.value = _uiState.value.copy(isSwitchingProfile = true)
        viewModelScope.launch {
            profileRepository.setActiveProfile(profileId)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            profileRepository.deleteProfile(profileId)
        }
    }

    // --- Working Memory ---

    fun addWorkingMemory(title: String, description: String) {
        val profileId = _uiState.value.activeProfile?.id ?: return
        viewModelScope.launch {
            workingMemoryRepository.upsert(
                WorkingMemoryDomain(
                    id = UUID.randomUUID().toString(),
                    profileId = profileId,
                    title = title,
                    description = description
                )
            )
        }
    }

    fun updateWorkingMemory(memory: WorkingMemoryDomain, title: String, description: String) {
        viewModelScope.launch {
            workingMemoryRepository.upsert(memory.copy(title = title, description = description))
        }
    }

    fun deleteWorkingMemory(memoryId: String) {
        viewModelScope.launch {
            workingMemoryRepository.delete(memoryId)
        }
    }

    // --- Long Term Memory ---

    fun addLongTermMemory(key: String, value: String) {
        val profileId = _uiState.value.activeProfile?.id ?: return
        viewModelScope.launch {
            longTermMemoryRepository.upsert(
                LongTermMemoryDomain(
                    id = UUID.randomUUID().toString(),
                    profileId = profileId,
                    key = key,
                    value = value
                )
            )
        }
    }

    fun updateLongTermMemory(memory: LongTermMemoryDomain, key: String, value: String) {
        viewModelScope.launch {
            longTermMemoryRepository.upsert(memory.copy(key = key, value = value))
        }
    }

    fun deleteLongTermMemory(memoryId: String) {
        viewModelScope.launch {
            longTermMemoryRepository.delete(memoryId)
        }
    }
}