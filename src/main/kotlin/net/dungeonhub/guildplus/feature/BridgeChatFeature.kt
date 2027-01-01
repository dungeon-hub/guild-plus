package net.dungeonhub.guildplus.feature

import net.dungeonhub.guildplus.config.categories.AppearanceCategory
import net.dungeonhub.guildplus.config.categories.FeaturesCategory
import net.dungeonhub.guildplus.overlay.FiveOptionsTriviaOverlay
import net.dungeonhub.guildplus.overlay.FourOptionsTriviaOverlay
import net.dungeonhub.guildplus.util.MessageUtil.sendDevDebug
import net.dungeonhub.guildplus.util.MessageUtil.sendMessage
import net.dungeonhub.promptoverlay.PromptOverlayApi
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory
import java.util.regex.Pattern

object BridgeChatFeature {
    private val logger = LoggerFactory.getLogger(BridgeChatFeature::class.java)
    private val pattern = Pattern.compile("^(?<type>Guild|Officer) > (?:\\[[A-Z]+\\+*] )?(?<bot>(?:[A-z]|[0-9]|_){3,16})(?: \\[(?:[A-z]|[0-9]|_)+])?: (?<fullmessage>(?:(?<user>(?:\\[[^\\]]+] )?[^:> ]+)(?::| >) )?(?<message>(?:\\s|.)*))")
    private val darkAuctionReminderRegex = Regex("Dark Auction in (\\d)+ minutes?!( @.*)?")
    private val starfallReminderRegex = Regex("Reminder: Star Cult is here\\..*")
    val triviaRegex = Regex("(\\{f} )?Quick Trivia: (?<question>.*?) (?<options>[A-E]\\..*)")
    val optionsRegex = Regex("""[A-E]\.\s*(.*?)(?=\s+[A-E]\.\s|$)""")
    val originTagRegex = Regex("\\[(?<tag>.+)] [^:> ]+")

    fun shouldBlockBridgeMessage(component: Component): Boolean {
        val text = ChatFormatting.stripFormatting(component.string) ?: return false
        val matcher = pattern.matcher(text)

        if(!matcher.find() || matcher.groupCount() < 3) return false

        val bot = matcher.group("bot")

        if(FeaturesCategory.bridgeUsers.none { it.equals(bot, true) }) {
            return false
        }

        val fullMessage = matcher.group("fullmessage") ?: return false
        if(shouldHideReminderMessage(fullMessage)) return true

        val user = matcher.group("user")
        return user != null && shouldHideBlockedUsers(user)
    }

    fun isBridgeBotMessage(text: String): Boolean {
        val matcher = pattern.matcher(text)
        if(!matcher.find()) return false

        val bot = matcher.group("bot") ?: return false
        return FeaturesCategory.bridgeUsers.any { it.equals(bot, true) }
    }

    fun shouldHideBlockedUsers(user: String): Boolean {
        val userName = user.substringAfter("] ", user)
        return FeaturesCategory.blockedUsers.any { it.equals(userName, true) }
    }

    fun shouldHideReminderMessage(message: String): Boolean {
        if(message.matches(darkAuctionReminderRegex)) {
            return FeaturesCategory.hideDarkAuctionReminder
        }

        if(message.matches(starfallReminderRegex)) {
            return FeaturesCategory.hideStarfallReminder
        }

        return false
    }

    fun handleBridgeMessage(component: Component): Component? {
        if(!FeaturesCategory.formatBridgeChat) return null

        val text = ChatFormatting.stripFormatting(component.string) ?: return null
        val matcher = pattern.matcher(text)

        if(!matcher.find() || matcher.groupCount() < 3) return null

        val type = matcher.group("type")
        val isOfficer = type == "Officer"
        val bot = matcher.group("bot")
        val user: String? = matcher.group("user")
        val message = matcher.group("message")

        if(FeaturesCategory.bridgeUsers.none { it.equals(bot, true) }) return null

        logger.sendDevDebug("Original message:")
        logger.sendDevDebug(component)

        val originTag = user?.let { originTagRegex.matchEntire(it) }?.groups?.get("tag")?.value

        val messageOverwrite = AppearanceCategory.bridgeMessageOverwriteByTags.firstOrNull { overwrite ->
            originTag != null && overwrite.enabled && overwrite.tag == originTag
        }

        val displayUser = if(!(messageOverwrite?.displayTag ?: true)) {
            user?.replaceFirst("[$originTag] ", "")
        } else user

        val messageColor = messageOverwrite?.messageColor ?: AppearanceCategory.messageColor
        val prefixColor = messageOverwrite?.prefixColor ?: AppearanceCategory.prefixColor
        val userColor = messageOverwrite?.userColor ?: AppearanceCategory.userColor

        val prefix = "${(messageOverwrite?.prefix?.takeIf { it.isNotBlank() } ?: "Bridge")}${
            if(isOfficer) " (Staff)" else ""
        } ${AppearanceCategory.separator} "

        if(user == null) {
            handleBotMessage(message, isOfficer)
        }

        return buildBridgeMessage(prefix, prefixColor, displayUser, userColor, message, messageColor)
    }

    fun buildBridgeMessage(prefix: String, prefixColor: Int, user: String?, userColor: Int, message: String, messageColor: Int): Component {
        val messageComponent = Component.literal(message)
            .withColor(messageColor)

        return Component.literal(prefix).withColor(prefixColor)
            .append(
                if(user != null) {
                    Component.literal(user).withColor(userColor)
                        .append(
                            Component.literal(": ").withStyle(ChatFormatting.GRAY)
                                .append(messageComponent)
                        )
                } else {
                    messageComponent
                }
            )
    }

    private fun handleBotMessage(message: String, isOfficer: Boolean) {
        val match = triviaRegex.matchEntire(message) ?: return

        val question = match.groups["question"]?.value ?: return
        val optionsText = match.groups["options"]?.value ?: return

        val options = optionsRegex.findAll(optionsText).map { it.groupValues[1] }.toList()

        when (options.size) {
            4 -> {
                PromptOverlayApi.setOverlay(FourOptionsTriviaOverlay(question, options, isOfficer))
            }
            5 -> {
                PromptOverlayApi.setOverlay(FiveOptionsTriviaOverlay(question, options, isOfficer))
            }
            else -> {
                Minecraft.getInstance().sendMessage(Component.literal("[G+] Encountered a trivia quiz with an incorrect amount of options. Please report this!").withStyle(ChatFormatting.RED))
            }
        }
    }
}