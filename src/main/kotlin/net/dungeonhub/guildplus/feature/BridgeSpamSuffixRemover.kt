package net.dungeonhub.guildplus.feature

import net.dungeonhub.guildplus.config.categories.FeaturesCategory
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.contents.PlainTextContents

object BridgeSpamSuffixRemover {
    private val suffixRegex = Regex(""" @\w+$""")

    fun handleMessage(component: Component): Component? {
        if(!FeaturesCategory.removeSpamSuffix) return null

        val text = ChatFormatting.stripFormatting(component.string) ?: return null
        if(!BridgeChatFeature.isBridgeBotMessage(text)) return null

        // Match against the raw text so the match length corresponds to the actual characters in the component tree
        val match = suffixRegex.find(component.string) ?: return null

        return dropFromEnd(component, match.value.length)
    }

    /**
     * Returns a copy of [component] with [count] characters removed from the end of its flattened text,
     * or null if any of the affected text is held in a non-literal component that cannot be modified.
     */
    private fun dropFromEnd(component: Component, count: Int): Component? {
        if(count <= 0) return component

        val siblings = component.siblings
        var remaining = count
        val newSiblings = arrayOfNulls<Component>(siblings.size)

        for(i in siblings.indices.reversed()) {
            val sibling = siblings[i]

            if(remaining <= 0) {
                newSiblings[i] = sibling
                continue
            }

            val length = sibling.string.length
            newSiblings[i] = dropFromEnd(sibling, minOf(remaining, length)) ?: return null
            remaining -= length
        }

        val ownText = (component.contents as? PlainTextContents)?.text()

        val copy = if(remaining > 0) {
            if(ownText == null || remaining > ownText.length) return null
            MutableComponent.create(PlainTextContents.create(ownText.dropLast(remaining))).setStyle(component.style)
        } else {
            component.plainCopy()
        }

        newSiblings.forEach { copy.append(it!!) }

        return copy
    }
}
