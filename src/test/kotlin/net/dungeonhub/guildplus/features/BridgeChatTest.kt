package net.dungeonhub.guildplus.features

import io.mockk.*
import net.dungeonhub.guildplus.GuildPlus
import net.dungeonhub.guildplus.config.categories.AppearanceCategory
import net.dungeonhub.guildplus.config.categories.FeaturesCategory
import net.dungeonhub.guildplus.feature.BridgeChatFeature
import net.dungeonhub.guildplus.feature.BridgeSpamSuffixRemover
import net.dungeonhub.guildplus.feature.DiscordWarningRemover
import net.dungeonhub.guildplus.overlay.FiveOptionsTriviaOverlay
import net.dungeonhub.promptoverlay.PromptOverlayApi
import net.dungeonhub.promptoverlay.api.KeyMappingProvider
import net.dungeonhub.promptoverlay.api.SetOverlayResult
import net.dungeonhub.promptoverlay.api.render.Overlay
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DISCORD_WARNING =
    "Please be mindful of Discord links in chat as they may pose a security risk"

class BridgeChatTest {
    private val tempConfigDir: Path = Files.createTempDirectory("guildplus-test")

    @Test
    fun testBridgeChatParsing() {
        val formatResult = BridgeChatFeature.handleBridgeMessage(Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: test2 @qX"))

        assertNotNull(formatResult)
        assertEquals("Bridge > [DC] Taubsie: test2 @qX", formatResult.string)
    }

    @Test
    fun testBlockedUser() {
        every { FeaturesCategory.blockedUsers } returns arrayOf("Taubsie")

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Taubsie: blocked message")

        assertTrue(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testBotMessageWithoutUserIsNotBlocked() {
        every { FeaturesCategory.blockedUsers } returns arrayOf("Taubsie")

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Quick Trivia: A question")

        assertFalse(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testSimilarUsernameIsNotBlocked() {
        every { FeaturesCategory.blockedUsers } returns arrayOf("Taubsie")

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Taubsie2: visible message")

        assertFalse(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testBlockedUsernameMatchingIsCaseInsensitive() {
        every { FeaturesCategory.blockedUsers } returns arrayOf("tAuBsIe")

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: TAUBSIE: blocked message")

        assertTrue(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testBlockedUsernameIgnoresOriginTag() {
        every { FeaturesCategory.blockedUsers } returns arrayOf("Taubsie")

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: blocked message")

        assertTrue(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testDarkAuctionReminderIsBlockedWhenEnabled() {
        every { FeaturesCategory.hideDarkAuctionReminder } returns true

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Dark Auction in 5 minutes!")

        assertTrue(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testDarkAuctionReminderIsNotBlockedWhenDisabled() {
        every { FeaturesCategory.hideDarkAuctionReminder } returns false

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Dark Auction in 5 minutes!")

        assertFalse(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testStarfallReminderIsBlockedWhenEnabled() {
        every { FeaturesCategory.hideStarfallReminder } returns true

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Reminder: Star Cult is here.")

        assertTrue(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testStarfallReminderIsNotBlockedWhenDisabled() {
        every { FeaturesCategory.hideStarfallReminder } returns false

        val message = Component.literal("Guild > [VIP] DHMain [Admin]: Reminder: Star Cult is here.")

        assertFalse(BridgeChatFeature.shouldBlockBridgeMessage(message))
    }

    @Test
    fun testUsernameDetection() {
        val overwrite = AppearanceCategory.BridgeMessageOverwrite()
        overwrite.tag = "TAG"
        overwrite.prefix = "OverwrittenPrefix"
        overwrite.displayTag = false

        mockkObject(AppearanceCategory)
        AppearanceCategory.bridgeMessageOverwriteByTags = mutableListOf(overwrite)

        val formatResult = BridgeChatFeature.handleBridgeMessage(Component.literal("Guild > [VIP] DHMain [Admin]: [TAG] Ploik: Party > [MVP+] GoldenSword6: some chat message"))

        assertNotNull(formatResult)
        assertEquals("OverwrittenPrefix > Ploik: Party > [MVP+] GoldenSword6: some chat message", formatResult.string)

        val untaggedFormatResult = BridgeChatFeature.handleBridgeMessage(Component.literal("Guild > [VIP] DHMain [Admin]: Ploik: Party > [MVP+] GoldenSword6: some chat message"))

        assertNotNull(untaggedFormatResult)
        assertEquals("Bridge > Ploik: Party > [MVP+] GoldenSword6: some chat message", untaggedFormatResult.string)
    }

    @Test
    fun testMessageOverwrite() {
        val overwrite = AppearanceCategory.BridgeMessageOverwrite()
        overwrite.tag = "TAG"
        overwrite.prefix = "OverwrittenPrefix"

        mockkObject(AppearanceCategory)
        AppearanceCategory.bridgeMessageOverwriteByTags = mutableListOf(overwrite)

        val testMessage = "Guild > [VIP] DHMain [Admin]: [TAG] Taubsie: test2 @qX"

        assertEquals("OverwrittenPrefix > [TAG] Taubsie: test2 @qX", BridgeChatFeature.handleBridgeMessage(Component.literal(testMessage))?.string)
    }

    @Test
    fun testTriviaOverlay() {
        mockkObject(BridgeChatFeature, recordPrivateCalls = true)

        val testMessage = "Guild > [VIP] DHMain [Admin]: Quick Trivia: Which desert stretches across northern China and southern Mongolia? " +
                "A. Sahara " +
                "B. Atacama " +
                "C. Mojave " +
                "D. Kalahari " +
                "E. Gobi"

        BridgeChatFeature.handleBridgeMessage(Component.literal(testMessage))

        verify(exactly = 1) { BridgeChatFeature["handleBotMessage"](any<String>(), any<Boolean>()) }
        verify(exactly = 1) { PromptOverlayApi.setOverlay(any<FiveOptionsTriviaOverlay>()) }
    }

    @Test
    fun testTriviaOverlayWithFormattingPrefix() {
        mockkObject(BridgeChatFeature, recordPrivateCalls = true)

        val testMessage = "Guild > [VIP] DHMain [Admin]: {f} Quick Trivia: Which desert stretches across northern China and southern Mongolia? " +
                "A. Sahara " +
                "B. Atacama " +
                "C. Mojave " +
                "D. Kalahari " +
                "E. Gobi"

        BridgeChatFeature.handleBridgeMessage(Component.literal(testMessage))

        verify(exactly = 1) { BridgeChatFeature["handleBotMessage"](any<String>(), any<Boolean>()) }
        verify(exactly = 1) { PromptOverlayApi.setOverlay(any<FiveOptionsTriviaOverlay>()) }
    }

@Test
    fun testAlphanumericSuffixIsRemoved() {
        val result = BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: test2 @qX"))

        assertNotNull(result)
        assertEquals("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: test2", result.string)
    }

    @Test
    fun testNumericSuffixIsRemoved() {
        val result = BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > DHMain: Dark Auction in 5 minutes! @482901"))

        assertNotNull(result)
        assertEquals("Guild > DHMain: Dark Auction in 5 minutes!", result.string)
    }

    @Test
    fun testMessageWithoutSuffixIsUnchanged() {
        assertNull(BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > DHMain: [DC] Taubsie: test2")))
    }

    @Test
    fun testNonBridgeMessageIsUnchanged() {
        // "Player" is not a configured bridge bot, so a legitimate "@mention" at the end must be kept
        assertNull(BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > [MVP+] Player: gg @Taubsie")))
    }

    @Test
    fun testSuffixRemovalIsDisabled() {
        every { FeaturesCategory.removeSpamSuffix } returns false

        assertNull(BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > DHMain: test2 @qX")))
    }

    @Test
    fun testSuffixRemovalPreservesSiblings() {
        val component = Component.literal("Guild > ")
            .append(Component.literal("[VIP] DHMain [Admin]: "))
            .append(Component.literal("[DC] Taubsie: test2 @qX"))

        val result = BridgeSpamSuffixRemover.handleMessage(component)

        assertNotNull(result)
        assertEquals("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: test2", result.string)
        assertEquals(2, result.siblings.size)
    }

    @Test
    fun testSuffixInOwnSiblingIsRemoved() {
        val component = Component.literal("Guild > DHMain: ")
            .append(Component.literal("test2"))
            .append(Component.literal(" @qX"))

        val result = BridgeSpamSuffixRemover.handleMessage(component)

        assertNotNull(result)
        assertEquals("Guild > DHMain: test2", result.string)
    }

    @Test
    fun testFormattedMessageHasNoSuffix() {
        val cleaned = BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: test2 @qX"))
        val formatted = BridgeChatFeature.handleBridgeMessage(assertNotNull(cleaned))

        assertEquals("Bridge > [DC] Taubsie: test2", formatted?.string)
    }

    @Test
    fun testSpamSuffixAndDiscordWarning() {
        val result = processMessage(bridgeMessage("discord 3 @JlWe", withDiscordWarning = true))

        assertEquals("Bridge > [DC] Taubsie: discord 3", result)
    }

    @Test
    fun testDiscordWarningWithoutSpamSuffix() {
        val result = processMessage(bridgeMessage("discord 3", withDiscordWarning = true))

        assertEquals("Bridge > [DC] Taubsie: discord 3", result)
    }

    @Test
    fun testSpamSuffixWithoutDiscordWarning() {
        val result = processMessage(bridgeMessage("discord 3 @JlWe", withDiscordWarning = false))

        assertEquals("Bridge > [DC] Taubsie: discord 3", result)
    }

    @Test
    fun testNeitherSpamSuffixNorDiscordWarning() {
        val result = processMessage(bridgeMessage("discord 3", withDiscordWarning = false))

        assertEquals("Bridge > [DC] Taubsie: discord 3", result)
    }

    @Test
    fun testSuffixRemovedAndWarningKeptWhenDiscordWarningRemovalDisabled() {
        every { FeaturesCategory.hideDiscordWarning } returns false

        val result = processMessage(bridgeMessage("discord 3 @JlWe", withDiscordWarning = true))

        assertEquals("Bridge > [DC] Taubsie: discord 3\n$DISCORD_WARNING", result)
    }

    @Test
    fun testSuffixBeforeDiscordWarningIsRemovedWithoutDroppingWarning() {
        val component = Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3 @JlWe")
            .append(Component.literal("\n"))
            .append(Component.literal(DISCORD_WARNING))

        val result = BridgeSpamSuffixRemover.handleMessage(component)

        assertNotNull(result)
        assertEquals("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3\n$DISCORD_WARNING", result.string)
    }

    @Test
    fun testSuffixRemovalWithFormattingCodes() {
        val result = BridgeSpamSuffixRemover.handleMessage(Component.literal("§7Guild > §6[VIP] §bDHMain§7: §fdiscord 3 @JlWe"))

        assertNotNull(result)
        assertEquals("§7Guild > §6[VIP] §bDHMain§7: §fdiscord 3", result.string)
    }

    @Test
    fun testSuffixRemovalWithTrailingResetAfterSuffix() {
        val result = BridgeSpamSuffixRemover.handleMessage(Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3 @JlWe§r"))

        assertNotNull(result)
        assertEquals("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3", result.string)
    }

    @Test
    fun testSuffixRemovalWithTrailingResetAfterDiscordWarning() {
        val component = Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3 @JlWe")
            .append(Component.literal("\n"))
            .append(Component.literal("${DISCORD_WARNING}§r"))

        val result = BridgeSpamSuffixRemover.handleMessage(component)

        assertNotNull(result)
        assertEquals("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: discord 3\n${DISCORD_WARNING}§r", result.string)
    }

    @Test
    fun testSuffixRemovalInSiblingPreservesParentStyle() {
        // The suffix is in an unstyled sibling, so removeRange takes the plainCopy() branch for the
        // root; the root's style must survive so the unstyled sibling keeps inheriting its color
        val parentStyle = Style.EMPTY.withColor(ChatFormatting.RED)

        val component = Component.literal("Guild > DHMain: ")
            .setStyle(parentStyle)
            .append(Component.literal("discord 3 @JlWe"))

        val result = BridgeSpamSuffixRemover.handleMessage(component)

        assertNotNull(result)
        assertEquals("Guild > DHMain: discord 3", result.string)
        assertEquals(parentStyle, result.style)
        assertEquals(Style.EMPTY, result.siblings[0].style)
    }

    private fun bridgeMessage(message: String, withDiscordWarning: Boolean): Component {
        val component = Component.literal("Guild > [VIP] DHMain [Admin]: [DC] Taubsie: $message")

        if(withDiscordWarning) {
            component.append(Component.literal("\n"))
            component.append(Component.literal(DISCORD_WARNING))
        }

        return component
    }

    /**
     * Mirrors the transformation chain in BridgeChatMixin.addServerSystemMessage
     * (spam suffix removal -> discord warning removal -> bridge formatting)
     * and returns the text of the component that would be displayed.
     */
    private fun processMessage(message: Component): String {
        val spamSuffixResult = BridgeSpamSuffixRemover.handleMessage(message)
        val baseMessage = spamSuffixResult ?: message

        val discordWarningResult = DiscordWarningRemover.handleMessage(baseMessage)
        val cleanedMessage = discordWarningResult ?: baseMessage

        val bridgeResult = BridgeChatFeature.handleBridgeMessage(cleanedMessage)

        return (bridgeResult ?: discordWarningResult ?: spamSuffixResult ?: message).string
    }

    @BeforeTest
    fun setup() {
        mockkStatic(FabricLoader::class)
        val mockLoader = mockk<FabricLoader>(relaxed = true)
        every { FabricLoader.getInstance() } returns mockLoader
        every { mockLoader.isDevelopmentEnvironment } returns false
        every { mockLoader.configDir } returns tempConfigDir
        every { mockLoader.isModLoaded(any<String>()) } returns true

        mockkObject(GuildPlus)
        every { GuildPlus.isDev } returns false

        mockkObject(FeaturesCategory)
        every { FeaturesCategory.formatBridgeChat } returns true
        every { FeaturesCategory.bridgeUsers } returns arrayOf("DHMain")
        every { FeaturesCategory.blockedUsers } returns emptyArray()
        every { FeaturesCategory.hideDarkAuctionReminder } returns false
        every { FeaturesCategory.hideStarfallReminder } returns false
        every { FeaturesCategory.hideDiscordWarning } returns true
        every { FeaturesCategory.removeSpamSuffix } returns true

        mockkObject(PromptOverlayApi)
        every { PromptOverlayApi["getKeyMappingProvider"]() }.answers {
            object : KeyMappingProvider {
                override val acceptKeyName = "Y"
                override val denyKeyName = "N"
                override val dismissKeyName = "X"
                override val firstOptionKeyName = "1"
                override val secondOptionKeyName = "2"
                override val thirdOptionKeyName = "3"
                override val fourthOptionKeyName = "4"
                override val fifthOptionKeyName = "5"
            }
        }

        mockkStatic(PromptOverlayApi::class)
        every { PromptOverlayApi.setOverlay(any<Overlay>()) }.returns(SetOverlayResult.Queued)
    }

    @AfterTest
    fun tearDown() {
        // Clears object/static mocks (e.g. AppearanceCategory) so tests don't depend on execution order
        unmockkAll()
    }
}
