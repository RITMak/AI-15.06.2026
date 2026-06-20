package com.aichat.features.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aichat.core.domain.repository.ProfileRepository
import com.aichat.core.domain.usecase.CreateChatUseCase
import com.aichat.core.domain.usecase.DeleteChatUseCase
import com.aichat.core.domain.usecase.GetChatsUseCase
import com.aichat.core.model.AiProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatsViewModel @Inject constructor(
    private val getChatsUseCase: GetChatsUseCase,
    private val createChatUseCase: CreateChatUseCase,
    private val deleteChatUseCase: DeleteChatUseCase,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatsUiState())
    val uiState: StateFlow<ChatsUiState> = _uiState.asStateFlow()

    init {
        observeProfile()
        observeProfiles()
    }

    private fun observeProfiles() {
        viewModelScope.launch {
            profileRepository.getAllProfiles().collect { profiles ->
                _uiState.value = _uiState.value.copy(profiles = profiles)
            }
        }
    }

    private fun observeProfile() {
        viewModelScope.launch {
            profileRepository.getActiveProfile().collect { profile ->
                _uiState.value = _uiState.value.copy(activeProfile = profile)
                if (profile != null) {
                    loadChats(profile.id)
                }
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

    fun refreshChats() {
        val profile = _uiState.value.activeProfile ?: return
        loadChats(profile.id)
    }

    fun createChat(provider: AiProvider, modelId: String, profileId: String) {
        viewModelScope.launch {
            createChatUseCase(provider, modelId, profileId)
        }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            deleteChatUseCase(chatId)
        }
    }

    fun createProfile(name: String) {
        viewModelScope.launch {
            profileRepository.createProfile(name)
        }
    }

    fun switchProfile(profileId: String) {
        viewModelScope.launch {
            profileRepository.setActiveProfile(profileId)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            profileRepository.deleteProfile(profileId)
        }
    }
}
