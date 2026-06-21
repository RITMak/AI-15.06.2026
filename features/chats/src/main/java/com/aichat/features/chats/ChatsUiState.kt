package com.aichat.features.chats

import com.aichat.core.domain.model.ChatDomain
import com.aichat.core.domain.model.LongTermMemoryDomain
import com.aichat.core.domain.model.ProfileDomain
import com.aichat.core.domain.model.WorkingMemoryDomain

data class ChatsUiState(
    val chats: List<ChatDomain> = emptyList(),
    val activeProfile: ProfileDomain? = null,
    val profiles: List<ProfileDomain> = emptyList(),
    val isLoading: Boolean = false,
    val isSwitchingProfile: Boolean = false,
    val isInitialized: Boolean = false,
    val workingMemories: List<WorkingMemoryDomain> = emptyList(),
    val longTermMemories: List<LongTermMemoryDomain> = emptyList(),
    val showMemoryDialog: Boolean = false
)
