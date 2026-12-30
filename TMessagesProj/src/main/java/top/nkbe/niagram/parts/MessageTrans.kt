package top.nkbe.niagram.parts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BuildVars
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.TranslateController
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_iv
import org.telegram.tlgen.TLGen_PageCaption
import org.telegram.tlgen.TLGen_PageListItem_pageListItemBlocks
import org.telegram.tlgen.TLGen_PageListItem_pageListItemText
import org.telegram.tlgen.TLGen_PageListOrderedItem_pageListOrderedItemBlocks
import org.telegram.tlgen.TLGen_PageListOrderedItem_pageListOrderedItemText
import org.telegram.tlgen.TLGen_RichMessage
import org.telegram.tlgen.TLGen_messages_Messages
import org.telegram.tlgen.TLMethod_messages_getRichMessage
import org.telegram.ui.ChatActivity
import top.nkbe.niagram.helpers.MessageHelper
import top.nkbe.niagram.helpers.RichTranslateChunkHelper
import top.nkbe.niagram.translate.Translator
import top.nkbe.niagram.translate.code2Locale
import top.nkbe.niagram.translate.locale2code
import top.nkbe.niagram.translate.source.LLMTranslator
import top.nkbe.niagram.utils.AlertUtil
import top.nkbe.niagram.utils.AppScope
import top.nkbe.niagram.config.NyaConfig
import top.nkbe.niagram.llm.LlmConfig
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// const val TRANSLATE_MODE_WITH_ORIGINAL_OFF = 0
const val TRANSLATE_MODE_WITH_ORIGINAL_MANUAL_ONLY = 1
const val TRANSLATE_MODE_WITH_ORIGINAL_ALL = 2

const val TRANSLATION_SEPARATOR = "\n\n--------\n\n"

object RichMessageTransHelper {
    private const val MAX_CACHE_SIZE = 2048

    private data class CacheKey(val language: String, val text: String)

    private val cache = object : LinkedHashMap<CacheKey, String>(MAX_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, String>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }
    private val messageCache = WeakHashMap<TLGen_RichMessage, MutableMap<CacheKey, String>>()

    @JvmStatic
    fun isTranslated(messageObject: MessageObject?): Boolean {
        val message = messageObject?.messageOwner ?: return false
        return message.rich_message != null &&
                message.translated &&
                !message.translatedToLanguage.isNullOrBlank()
    }

    @JvmStatic
    fun getTranslatedLanguage(messageObject: MessageObject?): String? {
        return if (isTranslated(messageObject)) {
            normalizeLanguage(messageObject?.messageOwner?.translatedToLanguage)
        } else {
            null
        }
    }

    @JvmStatic
    fun getCachedTranslation(messageObject: MessageObject?, text: String?): String? {
        val language = getTranslatedLanguage(messageObject) ?: return null
        val richMessage = messageObject?.messageOwner?.rich_message
        if (text.isNullOrEmpty()) return null
        return getCachedTranslation(richMessage, language, text)
    }

    fun getCachedTranslation(richMessage: TLGen_RichMessage?, language: String, text: String): String? {
        synchronized(cache) {
            val key = CacheKey(normalizeLanguage(language), text)
            return richMessage?.let { messageCache[it]?.get(key) } ?: cache[key]
        }
    }

    fun putCachedTranslation(richMessage: TLGen_RichMessage?, language: String, text: String, translated: String) {
        synchronized(cache) {
            val key = CacheKey(normalizeLanguage(language), text)
            cache[key] = translated
            if (richMessage != null) {
                messageCache.getOrPut(richMessage) { HashMap() }[key] = translated
            }
        }
    }

    fun hasFullCache(richMessage: TLGen_RichMessage?, language: String): Boolean {
        if (richMessage == null) return false
        val texts = collectPlainTexts(richMessage)
        if (texts.isEmpty()) return false
        val normalizedLanguage = normalizeLanguage(language)
        synchronized(cache) {
            val currentMessageCache = messageCache.getOrPut(richMessage) { HashMap() }
            texts.forEach { text ->
                val key = CacheKey(normalizedLanguage, text)
                val translated = currentMessageCache[key] ?: cache[key] ?: return false
                currentMessageCache[key] = translated
            }
            return true
        }
    }

    fun hasActiveTranslation(messageObject: MessageObject?): Boolean {
        val language = getTranslatedLanguage(messageObject) ?: return false
        return hasFullCache(messageObject?.messageOwner?.rich_message, language)
    }

    @JvmStatic
    fun collectPlainTexts(richMessage: TLGen_RichMessage?): LinkedHashSet<String> {
        val texts = LinkedHashSet<String>()
        richMessage?.blocks?.forEach { collectBlock(it, texts) }
        return texts
    }

    fun normalizeLanguage(language: String?): String {
        return language.orEmpty().lowercase()
    }

    private fun collectCaption(caption: TLGen_PageCaption?, out: MutableSet<String>) {
        collectRichText(caption?.text, out)
        collectRichText(caption?.credit, out)
    }

    private fun collectBlock(block: TL_iv.PageBlock?, out: MutableSet<String>) {
        if (block == null) return
        when (block) {
            is TL_iv.pageBlockPreformatted -> return
            is TL_iv.pageBlockBlockquote -> {
                collectRichText(block.text, out)
                return
            }
            is TL_iv.pageBlockBlockquoteBlocks -> {
                block.blocks.forEach { collectBlock(it, out) }
                return
            }
        }

        collectRichText(block.text, out)
        when (block) {
            is TL_iv.pageBlockAuthorDate -> collectRichText(block.author, out)
            is TL_iv.pageBlockList -> block.items.forEach { item ->
                when (item) {
                    is TLGen_PageListItem_pageListItemText -> collectRichText(item.text, out)
                    is TLGen_PageListItem_pageListItemBlocks -> item.blocks.forEach { collectBlock(it, out) }
                }
            }
            is TL_iv.pageBlockPullquote -> collectRichText(block.caption, out)
            is TL_iv.pageBlockCover -> collectBlock(block.cover, out)
            is TL_iv.pageBlockEmbedPost -> {
                block.blocks.forEach { collectBlock(it, out) }
                collectCaption(block.caption, out)
            }
            is TL_iv.pageBlockCollage -> {
                block.items.forEach { collectBlock(it, out) }
                collectCaption(block.caption, out)
            }
            is TL_iv.pageBlockSlideshow -> {
                block.items.forEach { collectBlock(it, out) }
                collectCaption(block.caption, out)
            }
            is TL_iv.pageBlockTable -> {
                collectRichText(block.title, out)
                block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        collectRichText(cell.text, out)
                    }
                }
            }
            is TL_iv.pageBlockOrderedList -> block.items.forEach { item ->
                when (item) {
                    is TLGen_PageListOrderedItem_pageListOrderedItemText -> collectRichText(item.text, out)
                    is TLGen_PageListOrderedItem_pageListOrderedItemBlocks -> item.blocks.forEach { collectBlock(it, out) }
                }
            }
            is TL_iv.pageBlockDetails -> {
                block.blocks.forEach { collectBlock(it, out) }
                collectRichText(block.title, out)
            }
            is TL_iv.pageBlockRelatedArticles -> collectRichText(block.title, out)
            else -> collectCaption(block.caption, out)
        }
    }

    private fun collectRichText(richText: TL_iv.RichText?, out: MutableSet<String>) {
        when (richText) {
            null,
            is TL_iv.textEmpty,
            is TL_iv.textEmail,
            is TL_iv.textPhone,
            is TL_iv.textMention,
            is TL_iv.textHashtag,
            is TL_iv.textBotCommand,
            is TL_iv.textAutoUrl,
            is TL_iv.textAutoEmail,
            is TL_iv.textAutoPhone,
            is TL_iv.textBankCard,
            is TL_iv.textMentionName -> return
            is TL_iv.textPlain -> {
                val text = richText.text
                if (!text.isNullOrBlank()) {
                    out.add(text)
                }
            }
            is TL_iv.textConcat -> richText.texts.forEach { collectRichText(it, out) }
            else -> collectRichText(richText.text, out)
        }
    }
}

private val ChatActivity.translateController: TranslateController
    get() = messagesController.translateController


@JvmName("translateMessages")
fun ChatActivity.translateMessagesWithProvider(provider: Int) =
    translateMessages(provider = provider)

@JvmName("translateMessages")
fun ChatActivity.translateMessagesWithMessages(messages: List<MessageObject>) =
    translateMessages(messages = messages)

@JvmOverloads
fun ChatActivity.translateMessages(
    targetLocale: Locale = NyaConfig.translateToLang.String().code2Locale,
    provider: Int = 0,
    messages: List<MessageObject> = messageForTranslate?.let { listOf(it) }
        ?: selectedObjectGroup?.messages
        ?: emptyList()
) {
    if (messages.any { translateController.isTranslating(it) }) return

    val targetLanguage = targetLocale.locale2code.lowercase(Locale.getDefault())
    val translatorMode = NyaConfig.translatorMode.Int()
    val canReuseCache = provider == 0

    // Check if all messages are already translated, hide translation if so
    val allTranslated = messages.all { msg ->
        if (msg.isRich) {
            RichMessageTransHelper.hasActiveTranslation(msg)
        } else {
            msg.translated || (msg.isPoll && msg.messageOwner.translated)
        }
    }
    if (allTranslated) {
        messages.forEach { msg ->
            hideTranslation(msg, translatorMode)
        }
        return
    }

    // Try to use cached translation if available
    if (canReuseCache) {
        applyCachedTranslations(messages, targetLanguage, translatorMode)
    }

    // Filter messages that actually need translation
    val messagesToTranslate = messages.filter { msg ->
        msg.needsTranslation(canReuseCache, targetLanguage, translateController)
    }

    if (messagesToTranslate.isEmpty()) return

    // Mark messages as translating
    messagesToTranslate.forEach { msg ->
        messageHelper.detectLanguageNow(msg)
        translateController.addAsTranslatingItem(msg)
        translateController.addAsManualTranslate(msg)
        notificationCenter.postNotificationName(NotificationCenter.messageTranslating, msg)
    }

    // Perform translations concurrently with cached adaptive dispatchers
    val dispatcher = getBatchTranslationDispatcher(provider)
    val failures = TranslationFailures()

    AppScope.io.launch {
        supervisorScope {
            messagesToTranslate.map { msg ->
                launch(dispatcher) {
                    if (!isActive) return@launch
                    translateSingleMessage(
                        msg,
                        provider,
                        targetLocale,
                        targetLanguage,
                        translatorMode,
                        canReuseCache,
                        failures
                    )
                }
            }.joinAll()
        }
        showTranslationFailures(failures, targetLocale, provider)
    }
}

private class TranslationFailures {
    val items = ConcurrentLinkedQueue<Pair<MessageObject, Throwable>>()

    fun add(controller: TranslateController, msg: MessageObject, throwable: Throwable) {
        controller.removeAsTranslatingItem(msg)
        controller.removeAsManualTranslate(msg)
        items.add(msg to throwable)
    }
}

private fun ChatActivity.showTranslationFailures(
    failures: TranslationFailures,
    targetLocale: Locale,
    provider: Int,
) {
    if (failures.items.isEmpty()) return
    val activity = parentActivity ?: return
    val failed = failures.items.map { it.first }.distinct()
    val throwables = failures.items.map { it.second }
    val message = throwables
        .map { it.message ?: it.javaClass.simpleName }
        .distinct()
        .take(3)
        .joinToString("\n\n")

    AlertUtil.showTransFailedDialog(
        activity,
        throwables.all { it is UnsupportedOperationException },
        message,
        // After switching provider, retry with the new global one instead of the pinned `provider`.
        { translateMessages(targetLocale, 0, failed) }
    ) {
        translateMessages(targetLocale, provider, failed)
    }
}

private suspend fun ChatActivity.translateSingleMessage(
    msg: MessageObject,
    provider: Int,
    targetLocale: Locale,
    targetLanguage: String,
    translatorMode: Int,
    canReuseCache: Boolean,
    failures: TranslationFailures,
) {
    val needsSummary = msg.needsSummaryTranslation(canReuseCache, targetLanguage)
    val needsOriginal = msg.needsOriginalTranslation(canReuseCache, targetLanguage)

    val shouldUseContext = shouldUseLlmContext(provider)
    val llmContext = if (shouldUseContext) {
        buildLlmContext(this@translateSingleMessage, msg)
    } else null

    // Translate summary if needed
    if (needsSummary) {
        val success =
            translateSummary(msg, targetLocale, provider, llmContext, failures)
        if (!success) return
    }

    // Translate original content if needed
    if (needsOriginal) {
        val success = when {
            msg.isRich -> translateRichMessageContent(msg, provider, targetLocale, failures)
            msg.isPoll -> translatePoll(msg, targetLocale, provider, failures) &&
                    (msg.messageOwner.message.isNullOrEmpty() ||
                            translateMessageContent(msg, targetLocale, provider, translatorMode, llmContext, failures))
            else -> translateMessageContent(
                msg,
                targetLocale,
                provider,
                translatorMode,
                llmContext,
                failures,
            )
        }
        if (!success) return

        msg.messageOwner.translatedToLanguage =
            targetLocale.locale2code.lowercase(Locale.getDefault())
    }

    // Mark translation as complete
    finalizeTranslation(msg, translatorMode)
}

private suspend fun ChatActivity.translateSummary(
    msg: MessageObject,
    targetLocale: Locale,
    provider: Int,
    llmContext: String?,
    failures: TranslationFailures,
): Boolean {
    val summaryText = msg.messageOwner.summaryText ?: return false

    // Translate summary
    val translatedSummary = runCatching {
        translateText(targetLocale, summaryText.text, summaryText.entities, provider, llmContext)
    }.getOrElse { e ->
        failures.add(translateController, msg, e)
        return false
    }

    // Store translated summary
    msg.messageOwner.translatedSummaryText = translatedSummary
    msg.messageOwner.translatedSummaryLanguage = targetLocale.locale2code.lowercase(Locale.getDefault())

    return true
}

private suspend fun ChatActivity.loadFullRichMessageIfNeeded(msg: MessageObject): TLGen_RichMessage? {
    val currentRich = msg.messageOwner?.rich_message ?: return null
    if (!currentRich.part) {
        return currentRich
    }
    val peer = messagesController.getInputPeer(msg.dialogId) ?: return currentRich
    val loaded = runCatching {
        suspendCancellableCoroutine<TLGen_RichMessage?> { cont ->
            val req = TLMethod_messages_getRichMessage().apply {
                this.peer = peer
                this.id = msg.id
            }
            val reqId = ConnectionsManager.getInstance(currentAccount).sendRequest(req) { response, error ->
                if (!cont.isActive) return@sendRequest
                if (error != null || response !is TLGen_messages_Messages) {
                    cont.resume(null)
                    return@sendRequest
                }
                val fetched = response.messages.firstOrNull { it.id == msg.id }?.rich_message
                    ?: response.messages.firstOrNull()?.rich_message
                cont.resume(fetched)
            }
            cont.invokeOnCancellation {
                ConnectionsManager.getInstance(currentAccount).cancelRequest(reqId, true)
            }
        }
    }.getOrNull() ?: return currentRich

    withContext(Dispatchers.Main) {
        msg.messageOwner.rich_message = loaded
        msg.richLayout = null
    }
    return loaded
}

private suspend fun translatePlainBlockWithChunks(
    target: Locale,
    text: String,
    primaryProvider: Int,
): String {
    val chunks = RichTranslateChunkHelper.splitTextIntoChunks(text, RichTranslateChunkHelper.DEFAULT_MAX_CHUNK_LENGTH)
    if (chunks.isEmpty()) {
        return ""
    }
    val translatedChunks = ArrayList<String>(chunks.size)
    for (chunk in chunks) {
        val translatedChunk = try {
            Translator.translate(target, chunk, primaryProvider)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            if (primaryProvider != Translator.providerGoogle) {
                Translator.translate(target, chunk, Translator.providerGoogle)
            } else {
                throw primaryError
            }
        }
        translatedChunks.add(translatedChunk)
    }
    return RichTranslateChunkHelper.joinTranslatedChunks(translatedChunks)
}

private suspend fun ChatActivity.translateRichMessageContent(
    msg: MessageObject,
    provider: Int,
    target: Locale,
    failures: TranslationFailures,
): Boolean {
    val richMessage = loadFullRichMessageIfNeeded(msg) ?: return false
    val targetLanguage = target.locale2code
    val texts = RichMessageTransHelper.collectPlainTexts(richMessage)
        .filter { RichMessageTransHelper.getCachedTranslation(richMessage, targetLanguage, it) == null }
    if (texts.isEmpty()) {
        return RichMessageTransHelper.hasFullCache(richMessage, targetLanguage)
    }

    val effectiveProvider = if (provider != 0) provider else NyaConfig.translationProvider.Int().takeIf { it != 0 } ?: Translator.providerGoogle
    val dispatcher = Dispatchers.IO.limitedParallelism(3)
    return runCatching {
        supervisorScope {
            texts.map { text ->
                async(dispatcher) {
                    if (!isActive) return@async
                    val translated = translatePlainBlockWithChunks(target, text, effectiveProvider)
                    RichMessageTransHelper.putCachedTranslation(richMessage, targetLanguage, text, translated)
                }
            }.awaitAll()
        }
        RichMessageTransHelper.hasFullCache(richMessage, targetLanguage)
    }.getOrElse { e ->
        failures.add(translateController, msg, e)
        false
    }
}

private suspend fun ChatActivity.translatePoll(
    msg: MessageObject,
    target: Locale,
    provider: Int,
    failures: TranslationFailures,
): Boolean {
    val media = msg.messageOwner.media as TLRPC.TL_messageMediaPoll
    val poll = media.poll
    val solution = media.results?.solution?.takeIf { it.isNotEmpty() }

    // Question, answers and solution are independent requests: run them together.
    return runCatching {
        coroutineScope {
            val question = async { Translator.translate(target, poll.question.text, provider) }
            val answers = poll.answers.map { answer ->
                async { Translator.translate(target, answer.text.text, provider) }
            }
            val translatedSolution = solution?.let { async { Translator.translate(target, it, provider) } }

            poll.translatedQuestion = question.await()
            answers.awaitAll().forEachIndexed { index, translated ->
                poll.answers[index].translatedText = translated
            }
            translatedSolution?.let { media.results.translatedSolution = it.await() }
        }
        true
    }.getOrElse { e ->
        failures.add(translateController, msg, e)
        false
    }
}

private suspend fun ChatActivity.translateMessageContent(
    msg: MessageObject,
    target: Locale,
    provider: Int,
    translatorMode: Int,
    llmContext: String?,
    failures: TranslationFailures,
): Boolean {
    val result = runCatching {
        translateText(
            target,
            msg.messageOwner.message,
            msg.messageOwner.entities,
            provider,
            llmContext
        ).also { translated ->
            if (!msg.messageOwner.message.isNullOrBlank() && translated.text.isNullOrBlank()) {
                error("Empty translation result")
            }
        }
    }.getOrElse { e ->
        failures.add(translateController, msg, e)
        return false
    }

    val keepOriginal = MessageHelper.shouldKeepOriginalForManualTranslation(translatorMode)
    msg.messageOwner.translatedMessage = MessageHelper.buildTranslatedDisplayText(
        msg.messageOwner.message,
        result,
        keepOriginal
    )
    msg.messageOwner.translatedText = result

    return true
}

private suspend fun ChatActivity.finalizeTranslation(
    msg: MessageObject,
    translatorMode: Int
) {
    translateController.removeAsTranslatingItem(msg)

    // Persist translation to storage
    if (!msg.isRich && !BuildVars.LOGS_ENABLED) {
        MessagesStorage.getInstance(currentAccount).updateMessageCustomParams(
            msg.dialogId, msg.messageOwner
        )
    }

    // Update UI
    val keepOriginal = MessageHelper.shouldKeepOriginalForManualTranslation(translatorMode)
    if (msg.isRich) {
        withContext(Dispatchers.Main) {
            msg.messageOwner.translated = true
            messageHelper.resetMessageContent(msg.dialogId, msg)
        }
    } else if (msg.messageOwner.summarizedOpen) {
        AndroidUtilities.runOnUIThread {
            msg.messageOwner.translated = true
            postTranslatedNotification(msg)
            notificationCenter.postNotificationName(NotificationCenter.updateInterfaces, 0)
        }
    } else if (msg.messageOwner.translatedText != null && !keepOriginal) {
        AndroidUtilities.runOnUIThread {
            msg.messageOwner.translated = true
            postTranslatedNotification(msg)
            notificationCenter.postNotificationName(NotificationCenter.updateInterfaces, 0)
        }
    } else {
        withContext(Dispatchers.Main) {
            msg.messageOwner.translated = true
            clearTranslated(msg, currentAccount)
            messageHelper.resetMessageContent(msg.dialogId, msg)
        }
    }
}

private fun ChatActivity.postTranslatedNotification(msg: MessageObject) {
    if (msg.messageOwner.summarizedOpen) {
        notificationCenter.postNotificationName(
            NotificationCenter.messageTranslated, msg, true
        )
    } else {
        notificationCenter.postNotificationName(
            NotificationCenter.messageTranslated, msg
        )
    }
}

private fun ChatActivity.hideTranslation(
    msg: MessageObject,
    translatorMode: Int,
) {
    translateController.removeAsTranslatingItem(msg)
    translateController.removeAsManualTranslate(msg)
    msg.messageOwner.translated = false
    msg.messageOwner.translatedMessage = null
    if (msg.isRich) {
        AndroidUtilities.runOnUIThread {
            messageHelper.resetMessageContent(msg.dialogId, msg)
        }
        return
    }

    AndroidUtilities.runOnUIThread {
        if ((MessageHelper.shouldKeepOriginalForManualTranslation(translatorMode) && !msg.messageOwner.summarizedOpen) || msg.isPoll) {
            messageHelper.resetMessageContent(msg.dialogId, msg)
        } else {
            postTranslatedNotification(msg)
        }
    }
}

private fun ChatActivity.applyCachedTranslations(
    messages: List<MessageObject>,
    targetLanguage: String,
    translatorMode: Int,
) {
    val hasCachedTranslation = messages.any { msg ->
        msg.isTranslatedPoll() ||
            (msg.isRich && RichMessageTransHelper.hasFullCache(msg.messageOwner.rich_message, targetLanguage)) ||
            (msg.messageOwner.translatedText?.text?.isNotEmpty() == true) ||
            (
                msg.messageOwner.summarizedOpen &&
                msg.messageOwner.translatedSummaryText?.text?.isNotEmpty() == true
            )
    }
    if (!hasCachedTranslation) return

    messages.forEach { msg ->
        if (msg.isRich) {
            if (!RichMessageTransHelper.hasFullCache(msg.messageOwner.rich_message, targetLanguage)) {
                return@forEach
            }
            translateController.removeAsTranslatingItem(msg)
            translateController.addAsManualTranslate(msg)
            msg.messageOwner.translatedToLanguage = targetLanguage
            AndroidUtilities.runOnUIThread {
                msg.messageOwner.translated = true
                messageHelper.resetMessageContent(msg.dialogId, msg)
            }
            return@forEach
        }

        if (!msg.matchesCachedLanguage(targetLanguage)) return@forEach

        translateController.removeAsTranslatingItem(msg)
        translateController.addAsManualTranslate(msg)
        msg.messageOwner.translatedMessage = if (!msg.messageOwner.summarizedOpen && msg.messageOwner.translatedText != null) {
            MessageHelper.buildTranslatedDisplayText(
                msg.messageOwner.message,
                msg.messageOwner.translatedText,
                MessageHelper.shouldKeepOriginalForManualTranslation(translatorMode)
            )
        } else {
            null
        }

        AndroidUtilities.runOnUIThread {
            msg.messageOwner.translated = true
            when {
                msg.messageOwner.summarizedOpen -> {
                    postTranslatedNotification(msg)
                    notificationCenter.postNotificationName(
                        NotificationCenter.updateInterfaces, 0
                    )
                }

                msg.isPoll -> {
                    messageHelper.resetMessageContent(msg.dialogId, msg)
                }

                MessageHelper.shouldKeepOriginalForManualTranslation(translatorMode) -> {
                    messageHelper.resetMessageContent(msg.dialogId, msg)
                }

                else -> {
                    notificationCenter.postNotificationName(
                        NotificationCenter.messageTranslating, msg
                    )
                    postTranslatedNotification(msg)
                }
            }
        }
    }
}

private fun MessageObject.needsTranslation(
    canReuseCache: Boolean,
    targetLanguage: String,
    controller: TranslateController
): Boolean {
    if (controller.isTranslating(this)) return false

    val hasRichText = isRich && RichMessageTransHelper.collectPlainTexts(messageOwner.rich_message).isNotEmpty()

    if (!(hasRichText || isPoll || messageOwner.message.isNotEmpty())) return false

    val needsSummary = needsSummaryTranslation(canReuseCache, targetLanguage)
    val needsOriginal = needsOriginalTranslation(canReuseCache, targetLanguage)

    return needsSummary || needsOriginal
}

private fun MessageObject.needsSummaryTranslation(
    canReuseCache: Boolean,
    targetLanguage: String
): Boolean {
    if (!messageOwner.summarizedOpen) return false

    return !canReuseCache ||
            messageOwner.translatedSummaryText?.text.isNullOrEmpty() ||
            !messageOwner.translatedSummaryLanguage.equals(targetLanguage, ignoreCase = true)
}

private fun MessageObject.needsOriginalTranslation(
    canReuseCache: Boolean,
    targetLanguage: String
): Boolean {
    if (!canReuseCache) return true

    val languageMatches =
        messageOwner.translatedToLanguage.equals(targetLanguage, ignoreCase = true)

    return when {
        isRich -> {
            !RichMessageTransHelper.isTranslated(this) || !languageMatches
                    || !RichMessageTransHelper.hasFullCache(messageOwner.rich_message, targetLanguage)
        }
        isPoll -> !isTranslatedPoll() || !languageMatches

        else -> messageOwner.translatedText?.text.isNullOrEmpty() || !languageMatches
    }
}

private fun MessageObject.matchesCachedLanguage(targetLanguage: String): Boolean {
    return if (messageOwner.summarizedOpen) {
        messageOwner.translatedSummaryText?.text?.isNotEmpty() == true &&
                messageOwner.translatedSummaryLanguage.equals(targetLanguage, ignoreCase = true)
    } else if (isPoll) {
        isTranslatedPoll() && messageOwner.translatedToLanguage.equals(targetLanguage, ignoreCase = true)
    } else {
        messageOwner.translatedText?.text?.isNotEmpty() == true &&
                messageOwner.translatedToLanguage.equals(targetLanguage, ignoreCase = true)
    }
}

private fun MessageObject.isTranslatedPoll() =
    isPoll && (messageOwner.media as? TLRPC.TL_messageMediaPoll)?.let { media ->
        val poll = media.poll
        val questionOk = poll.translatedQuestion?.isNotEmpty() == true
        val answersOk = poll.answers.all { it.translatedText?.isNotEmpty() == true }
        val solutionOk = media.results?.solution.isNullOrEmpty() || media.results?.translatedSolution?.isNotEmpty() == true
        questionOk && answersOk && solutionOk
    } ?: false

private suspend fun translateText(
    target: Locale,
    text: String,
    entities: ArrayList<TLRPC.MessageEntity>?,
    provider: Int,
    llmContext: String?
): TLRPC.TL_textWithEntities {
    val safeEntities = entities ?: ArrayList()

    return if (llmContext != null) {
        LLMTranslator.withTranslationContext(llmContext) {
            Translator.translate(target, text, safeEntities, provider)
        }
    } else {
        Translator.translate(target, text, safeEntities, provider)
    }
}

private fun clearTranslated(
    messageObject: MessageObject,
    currentAccount: Int,
) {
    messageObject.messageOwner.translatedPoll = null
    MessagesStorage.getInstance(currentAccount).updateMessageCustomParams(
        messageObject.dialogId, messageObject.messageOwner
    )
}

private val llmBatchDispatcher2 by lazy { Dispatchers.IO.limitedParallelism(2) }
private val llmBatchDispatcher4 by lazy { Dispatchers.IO.limitedParallelism(4) }
private val defaultBatchDispatcher5 by lazy { Dispatchers.IO.limitedParallelism(5) }

private fun getBatchTranslationDispatcher(provider: Int): kotlinx.coroutines.CoroutineDispatcher {
    val effectiveProvider = provider.takeIf { it != 0 } ?: NyaConfig.translationProvider.Int()
    if (effectiveProvider != Translator.providerLLMTranslator) {
        return defaultBatchDispatcher5
    }
    val rawKeys = LlmConfig.getApiKeyConfigItem(NyaConfig.llmProviderPreset.Int()).String()
    val keyCount = rawKeys?.split(",")?.count { it.trim().isNotEmpty() } ?: 0
    return when {
        keyCount >= 3 -> defaultBatchDispatcher5
        keyCount == 2 -> llmBatchDispatcher4
        else -> llmBatchDispatcher2
    }
}

private fun shouldUseLlmContext(provider: Int): Boolean {
    val effectiveProvider = provider.takeIf { it != 0 } ?: NyaConfig.translationProvider.Int()
    return effectiveProvider == Translator.providerLLMTranslator && NyaConfig.llmUseContext.Bool()
}

private fun extractLlmContextText(message: MessageObject): String? {
    val text = MessageHelper.getMessagePlainText(message, null)?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (MessageHelper.shouldSkipTranslation(text)) return null
    return text
}

private fun buildLlmContext(chatActivity: ChatActivity, message: MessageObject): String? {
    val maxMessages = LLMTranslator.getContextMessageLimit()
    if (maxMessages <= 0) return null

    val seen = HashSet<String>(maxMessages * 2)

    fun extractWithDedup(candidate: MessageObject): String? {
        val key = "${candidate.dialogId}:${candidate.id}"
        if (!seen.add(key)) return null
        return extractLlmContextText(candidate)
    }

    // Reply chain
    val replyChainTexts = ArrayList<String>()
    var reply = message.replyMessageObject
    var isDirectReplyIncluded = false
    while (reply != null && replyChainTexts.size < maxMessages) {
        val text = extractWithDedup(reply)
        if (text != null) {
            replyChainTexts.add(text)
            if (reply === message.replyMessageObject) isDirectReplyIncluded = true
        }
        reply = reply.replyMessageObject
    }
    if (replyChainTexts.isNotEmpty()) {
        replyChainTexts.reverse() // oldest first
    }

    // Context messages
    val contextTexts = ArrayList<String>()
    val currentChat = chatActivity.currentChat
    if (currentChat == null || !ChatObject.isChannelAndNotMegaGroup(currentChat)) {
        val messages = chatActivity.chatAdapter?.messages
        if (messages != null) {
            val index = messages.indexOf(message).takeIf { it >= 0 }
                ?: messages.indexOfFirst { it.dialogId == message.dialogId && it.id == message.id }
                    .takeIf { it >= 0 }
            if (index != null) {
                val remaining = maxMessages - replyChainTexts.size
                for (i in (index + 1) until messages.size) {
                    if (contextTexts.size >= remaining) break
                    val msg = messages[i]
                    if (msg.isAyuDeleted) continue
                    extractWithDedup(msg)?.let { contextTexts.add(it) }
                }
                if (contextTexts.isNotEmpty()) {
                    contextTexts.reverse() // oldest first
                }
            }
        }
    }

    if (replyChainTexts.isEmpty() && contextTexts.isEmpty()) return null

    return buildString {
        val dialogTitle = DialogObject.getName(chatActivity.currentAccount, message.dialogId).trim()
        if (dialogTitle.isNotEmpty()) {
            append("Chat: ").append(dialogTitle).append("\n\n")
        }

        if (replyChainTexts.isNotEmpty()) {
            append("Reply chain (oldest → newest):\n")
            replyChainTexts.forEachIndexed { index, text ->
                append("R").append(index + 1).append(": ").append(text).append('\n')
            }
            if (isDirectReplyIncluded) {
                append("\nMessage to translate replies to: R").append(replyChainTexts.size).append('\n')
            } else if (message.replyMessageObject != null) {
                append("\nMessage to translate is a reply, but the replied message text is unavailable.\n")
            }
            append('\n')
        }

        if (contextTexts.isNotEmpty()) {
            append("Other context messages (chronological):\n")
            contextTexts.forEachIndexed { index, text ->
                append("C").append(index + 1).append(": ").append(text).append('\n')
            }
        }
    }.trim().takeIf { it.isNotEmpty() }
}
