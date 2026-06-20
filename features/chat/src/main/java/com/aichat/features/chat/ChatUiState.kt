package com.aichat.features.chat

import com.aichat.core.domain.model.MessageDomain

data class ChatUiState(
    val modelName: String = "",
    val messages: List<MessageDomain> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val streamingText: String? = null,
    val totalTokens: Int = 0,
    val totalCost: Double = 0.0,
    val contextLimit: Int = 0,
    val summaryEvery: Int = 0,
    val taskName: String? = null,
    val userInfo: List<Pair<String, String>> = emptyList()
)
