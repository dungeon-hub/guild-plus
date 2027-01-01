package net.dungeonhub.guildplus.feature

import net.dungeonhub.guildplus.config.categories.FeaturesCategory
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.contents.PlainTextContents

object BridgeSpamSuffixRemover {
    // Matches the spam suffix at the absolute end of the message, or directly before the discord
    // warning. The lookahead keeps the match range limited to the suffix itself, so a trailing
    // discord warning is preserved.
    private val suffixRegex = Regex(""" @\w+(?=(\n${Regex.escape(DiscordWarningRemover.DISCORD_WARNING)})?\z)""")

    fun handleMessage(component: Component): Component? {
        if(!FeaturesCategory.removeSpamSuffix) return null

        val rawText = component.string
        val strippedText = ChatFormatting.stripFormatting(rawText) ?: return null
        if(!BridgeChatFeature.isBridgeBotMessage(strippedText)) return null

        // Match against the stripped text like the rest of the bridge handling, then translate the
        // match range back to raw text offsets, since formatting codes shift offsets
        val match = suffixRegex.find(strippedText) ?: return null
        val rawOffsets = strippedToRawOffsets(rawText, strippedText) ?: return null
        val rawRange = rawOffsets[match.range.first] until rawOffsets[match.range.last + 1]

        return removeRange(component, rawRange)
    }

    /**
     * Maps offsets in the formatting-stripped text to offsets in the raw text, or null if the two
     * texts are inconsistent. [ChatFormatting.stripFormatting] removes '§' formatting codes,
     * which shifts all following offsets. The mapped range of a stripped range also covers any
     * formatting codes between its characters and after its last character, up to the next
     * stripped character or the end of the raw text.
     */
    private fun strippedToRawOffsets(rawText: String, strippedText: String): IntArray? {
        val offsets = IntArray(strippedText.length + 1)
        var rawIndex = 0
        var strippedIndex = 0

        while(strippedIndex < strippedText.length) {
            if(rawIndex >= rawText.length) return null

            if(isFormattingCodeAt(rawText, rawIndex)) {
                rawIndex += 2
                continue
            }

            offsets[strippedIndex] = rawIndex
            rawIndex++
            strippedIndex++
        }

        // Consume any remaining formatting codes (e.g. a reset after the suffix or the discord
        // warning) so they don't fail the consistency check below
        while(rawIndex < rawText.length && isFormattingCodeAt(rawText, rawIndex)) {
            rawIndex += 2
        }

        // Any other unconsumed content means the texts are inconsistent
        if(rawIndex != rawText.length) return null

        offsets[strippedText.length] = rawIndex
        return offsets
    }

    private fun isFormattingCodeAt(text: String, index: Int): Boolean {
        if(text[index] != '§' || index + 1 >= text.length) return false

        // a real formatting code is stripped to an empty string
        return ChatFormatting.stripFormatting(text.substring(index, index + 2))?.isEmpty() == true
    }

    /**
     * Returns a copy of [component] with the characters at [range] (offsets into its flattened raw text)
     * removed, or null if any of the affected text is held in a non-literal component that cannot be modified.
     */
    private fun removeRange(component: Component, range: IntRange): Component? {
        if(range.isEmpty()) return component

        val start = range.first
        val end = range.last + 1 // exclusive

        val siblings = component.siblings
        val totalLength = component.string.length
        if(start < 0 || end > totalLength) return null

        // The component's own text occupies [0, ownLength), followed by its siblings' text
        val ownText = (component.contents as? PlainTextContents)?.text()
        val ownLength = totalLength - siblings.sumOf { it.string.length }

        val copy = if(start < ownLength) {
            if(ownText == null) return null
            val newOwnText = ownText.removeRange(start until minOf(end, ownLength))
            MutableComponent.create(PlainTextContents.create(newOwnText)).setStyle(component.style)
        } else {
            // plainCopy() does not retain the style, so restore it to keep unstyled children
            // inheriting the parent's color (same pattern as DiscordWarningRemover)
            component.plainCopy().setStyle(component.style)
        }

        var offset = ownLength
        for(sibling in siblings) {
            val siblingLength = sibling.string.length
            val siblingStart = maxOf(start, offset)
            val siblingEnd = minOf(end, offset + siblingLength)

            copy.append(
                if(siblingStart < siblingEnd) {
                    removeRange(sibling, (siblingStart - offset) until (siblingEnd - offset)) ?: return null
                } else {
                    sibling
                }
            )

            offset += siblingLength
        }

        return copy
    }
}
