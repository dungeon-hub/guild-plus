package net.dungeonhub.guildplus.config.categories

import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import com.teamresourceful.resourcefulconfigkt.api.CategoryKt

object FeaturesCategory : CategoryKt("features") {
    override val name: TranslatableValue
        get() = Literal("Features")

    val formatBridgeChat by boolean("format_bridge_chat", true) {
        name = Literal("Format Bridge messages")
        description = Literal("Enable this if you want guild chat messages by your bridge bot to be formatted.")
    }

    val bridgeUsers by stringsWithId("bridge_bots") {
        name = Literal("Bridge Bot Users")
        description = Literal("Add the bridge bots in your guild here.")
    }

    val blockedUsers by stringsWithId("blocked_users") {
        name = Literal("Blocked Users")
        description = Literal("Messages from these bridge users will not be displayed.")
    }

    val hideDarkAuctionReminder by boolean("hide_dark_auction_reminder", false) {
        name = Literal("Hide Dark Auction reminder")
        description = Literal("Hides the Dark Auction reminder sent by some bridge bots, since other mods like Prompt Overlay already have this feature integrated.")
    }

    val hideStarfallReminder by boolean("hide_starfall_reminder", false) {
        name = Literal("Hide Starfall reminder")
        description = Literal("Hides the starfall reminder sent by some bridge bots, since other mods like Prompt Overlay already have this feature integrated.")
    }

    val hideDiscordWarning by boolean("hide_discord_warning", false) {
        name = Literal("Hide Discord Warning")
        description = Literal("Hides the discord warning that appears when \"Discord\" is written in the chat.")
    }

    val removeSpamSuffix by boolean("remove_spam_suffix", true) {
        name = Literal("Remove Spam Suffix")
        description = Literal("Removes the \"@<random characters>\" suffix that bridge bots append to the end of messages to bypass Hypixel's spam prevention.")
    }

    val unlimitedChat by boolean("unlimited_chat", false) {
        name = Literal("Unlimited Chat")
        description = Literal("Makes your chat unlimited (old messages don't get removed).\nNote: A lot of other mods do the exact same thing, and probably better, so please use them instead!")
    }
}
