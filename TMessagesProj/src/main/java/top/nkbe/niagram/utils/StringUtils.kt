package top.nkbe.niagram.utils

import org.telegram.tgnet.TLRPC
import top.nkbe.niagram.helpers.MessageHelper
import ws.vinta.pangu.Pangu
import kotlin.math.ceil

object StringUtils {
    private val pangu = Pangu()

    /**
     * Return a string with a maximum length of `length` characters.
     * If there are more than `length` characters, then string ends with an ellipsis ("...").
     *
     * @param text   text
     * @param length maximum length you want
     * @return Return a string with a maximum length of `length` characters.
     */
    @JvmStatic
    @Suppress("NAME_SHADOWING")
    fun ellipsis(text: String, length: Int): String {
        // The letters [iIl1] are slim enough to only count as half a character.
        var length = length
        length += ceil(text.replace("[^iIl]".toRegex(), "").length / 2.0).toInt()
        return if (text.length > length) {
            text.substring(0, length - 3) + "..."
        } else text
    }

    @JvmStatic
    fun spacingText(message: TLRPC.TL_textWithEntities): TLRPC.TL_textWithEntities {
        return TLRPC.TL_textWithEntities().apply {
            val pair = spacingText(message.text, message.entities)
            text = pair.first
            entities = pair.second
        }
    }

    @JvmStatic
    fun canUsePangu(text: String?): Boolean {
        if (text.isNullOrEmpty() || text.startsWith("/")) return false
        val panguText = pangu.spacingText(text)
        return panguText != text
    }

    @JvmStatic
    fun spacingText(text: String?, entities: ArrayList<TLRPC.MessageEntity>?): Pair<String, ArrayList<TLRPC.MessageEntity>?> {
        if (text.isNullOrEmpty()) return Pair("", entities)
        if (text.startsWith("/")) return Pair(text, entities) // command

        val panguText = pangu.spacingText(text)
        if (entities.isNullOrEmpty() || panguText == text) {
            return Pair(panguText, entities)
        }

        val indexMap = IntArray(text.length + 1)
        val removed = BooleanArray(text.length)
        var i = 0
        var j = 0
        while (i < text.length && j < panguText.length) {
            if (text[i] == panguText[j]) {
                indexMap[i] = j
                i++
                j++
            } else if (panguText[j].isWhitespace() && !text[i].isWhitespace()) {
                j++
            } else if (text[i].isWhitespace()) {
                indexMap[i] = j
                removed[i] = true
                i++
            } else {
                indexMap[i] = j
                i++
                j++
            }
        }
        while (i < text.length) {
            indexMap[i] = j.coerceAtMost(panguText.length)
            removed[i] = true
            i++
        }
        indexMap[text.length] = panguText.length

        val mappedEntities = ArrayList<TLRPC.MessageEntity>(entities.size)
        for (entity in entities) {
            val copied = MessageHelper.copyMessageEntity(entity) ?: continue
            val origStart = copied.offset.coerceIn(0, text.length)
            val origEnd = (copied.offset + copied.length).coerceIn(origStart, text.length)
            if (origEnd <= origStart) {
                copied.offset = indexMap[origStart].coerceIn(0, panguText.length)
                copied.length = 0
                mappedEntities.add(copied)
                continue
            }
            val newStart = indexMap[origStart]
            val lastIndex = origEnd - 1
            val newEnd = (indexMap[lastIndex] + if (removed[lastIndex]) 0 else 1).coerceIn(newStart, panguText.length)
            copied.offset = newStart.coerceIn(0, panguText.length)
            copied.length = (newEnd - copied.offset).coerceAtLeast(0)
            mappedEntities.add(copied)
        }

        return Pair(panguText, mappedEntities)
    }
}
