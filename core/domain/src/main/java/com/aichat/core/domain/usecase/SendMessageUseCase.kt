package com.aichat.core.domain.usecase

import com.aichat.core.common.util.TextCleaner
import com.aichat.core.domain.model.MessageDomain
import com.aichat.core.domain.repository.ContextSettingsRepository
import com.aichat.core.domain.repository.MessageRepository
import com.aichat.core.domain.service.AiProviderService
import com.aichat.core.domain.service.CompressedContext
import com.aichat.core.domain.service.ContextCompressor
import com.aichat.core.domain.service.ContextSummaryData
import com.aichat.core.domain.service.SummaryResult
import com.aichat.core.model.AiProvider
import com.aichat.core.model.MessageType
import com.aichat.core.model.Role
import java.util.UUID
import javax.inject.Inject

data class SendMessageResult(
    val userMessage: MessageDomain,
    val assistantMessage: MessageDomain,
    val compressedContext: CompressedContext? = null,
    val summaryResult: SummaryResult? = null,
    val summaryMessage: MessageDomain? = null
)

data class MemoryContext(
    val taskName: String? = null,
    val userInfo: List<Pair<String, String>> = emptyList()
)

class SendMessageUseCase @Inject constructor(
    private val messageRepository: MessageRepository,
    private val contextSettingsRepository: ContextSettingsRepository,
    private val contextCompressor: ContextCompressor,
    private val aiProviders: Map<String, @JvmSuppressWildcards AiProviderService>
) {
    suspend operator fun invoke(
        chatId: String,
        text: String,
        provider: AiProvider,
        modelId: String,
        messagesHistory: List<MessageDomain>,
        customApiKey: String,
        memoryContext: MemoryContext? = null
    ): SendMessageResult {
        val cleanText = TextCleaner.clean(text)

        val userMessage = MessageDomain(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = Role.USER,
            text = text,
            textClean = cleanText
        )
        messageRepository.insertMessage(userMessage)

        val providerService = aiProviders[provider.name]
            ?: throw IllegalArgumentException("No provider service for ${provider.name}")

        // Use textClean from history, filter out messages that become empty after cleaning
        val cleanHistory = messagesHistory
            .filter { TextCleaner.isEmptyAfterClean(it.text).not() }
            .map { it.copy(text = it.textClean.ifBlank { it.text }) }

        val cleanUserMessage = userMessage.copy(text = cleanText)

        // --- Summary logic: generate summary BEFORE main request ---
        val settings = contextSettingsRepository.getSettings(chatId)
        var summaryResult: SummaryResult? = null
        var currentSummaryText: String? = null

        if (settings != null && settings.summaryEvery > 0) {
            // Count user messages (pairs question+answer = 1)
            val userMsgCount = (messagesHistory.size + 1) / 2 // +1 for current user msg

            if (userMsgCount > 0 && userMsgCount % settings.summaryEvery == 0) {
                val lastSummaryData = contextCompressor.getLastSummary(chatId)

                if (lastSummaryData == null || userMsgCount != lastSummaryData.lastSummarizedUserMsgCount) {
                    // We need to generate a new summary
                    val messagesToSummarize: List<MessageDomain>
                    val existingSummaryForPrompt: String?

                    if (lastSummaryData != null) {
                        // Take last N pairs
                        val lastNPairs = settings.summaryEvery * 2
                        messagesToSummarize = cleanHistory
                            .takeLast(lastNPairs.coerceAtMost(cleanHistory.size))
                        existingSummaryForPrompt = lastSummaryData.summaryText
                    } else {
                        // First summary: take first N pairs
                        val firstNPairs = settings.summaryEvery * 2
                        messagesToSummarize = cleanHistory
                            .take(firstNPairs.coerceAtMost(cleanHistory.size))
                        existingSummaryForPrompt = null
                    }

                    if (messagesToSummarize.isNotEmpty()) {
                        val result = contextCompressor.generateSummary(
                            providerService = providerService,
                            apiKey = customApiKey,
                            modelId = modelId,
                            newMessages = messagesToSummarize,
                            existingSummary = existingSummaryForPrompt
                        )

                        summaryResult = result
                        currentSummaryText = result.summaryText

                        // Create and persist summary bubble in DB
                        val summaryMessage = MessageDomain(
                            id = UUID.randomUUID().toString(),
                            chatId = chatId,
                            role = Role.SYSTEM,
                            messageType = MessageType.SUMMARY,
                            text = "📝 summary | ↑${result.totalTokens} | \$${"%.6f".format(result.costUsd)}",
                            textClean = "",
                            totalTokens = result.totalTokens,
                            costUsd = result.costUsd
                        )
                        messageRepository.insertMessage(summaryMessage)

                        // Save summary with lastSummarizedUserMsgCount
                        val data = ContextSummaryData(
                            chatId = chatId,
                            summaryText = result.summaryText,
                            messageCount = messagesToSummarize.size,
                            lastSummarizedUserMsgCount = userMsgCount
                        )
                        contextCompressor.saveSummary(data)
                    }
                } else {
                    // Summary already exists for this userMsgCount — use it
                    currentSummaryText = lastSummaryData.summaryText
                }
            } else {
                // Not time for new summary — just load existing one
                currentSummaryText = contextCompressor.getLastSummary(chatId)?.summaryText
            }
        }
        // --- End summary logic ---

        // Build system prompt from memory context
        val memorySystemPrompt = if (memoryContext != null) {
            val parts = mutableListOf<String>()
            if (memoryContext.taskName != null) {
                parts.add("[Task: ${memoryContext.taskName}]")
            }
            if (memoryContext.userInfo.isNotEmpty()) {
                parts.add("[User Info: ${memoryContext.userInfo.joinToString("; ") { "${it.first}: ${it.second}" }}]")
            }
            if (parts.isNotEmpty()) parts.joinToString(" ") else null
        } else null

        // Compress context with current summary text and memory context
        val compressed = contextCompressor.compress(
            messages = cleanHistory + cleanUserMessage,
            settings = settings,
            chatId = chatId,
            currentSummaryText = currentSummaryText,
            memorySystemPrompt = memorySystemPrompt
        )

        val result = providerService.chat(
            apiKey = customApiKey,
            modelId = modelId,
            messages = compressed.history
        )

        val assistantMessage = MessageDomain(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = Role.ASSISTANT,
            text = result.fullText,
            textClean = TextCleaner.clean(result.fullText),
            totalTokens = result.totalTokens,
            promptTokens = result.promptTokens,
            completionTokens = result.completionTokens,
            costUsd = result.costUsd,
            promptCost = result.promptCost,
            completionCost = result.completionCost
        )

        return SendMessageResult(
            userMessage = userMessage,
            assistantMessage = assistantMessage,
            compressedContext = if (compressed.usedSummary) compressed else null,
            summaryResult = summaryResult,
            summaryMessage = null // summary already persisted in DB above if needed
        )
    }
}