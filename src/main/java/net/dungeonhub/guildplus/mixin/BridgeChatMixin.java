package net.dungeonhub.guildplus.mixin;

import net.dungeonhub.guildplus.config.categories.FeaturesCategory;
import net.dungeonhub.guildplus.feature.BridgeChatFeature;
import net.dungeonhub.guildplus.feature.BridgeSpamSuffixRemover;
import net.dungeonhub.guildplus.feature.DiscordWarningRemover;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChatComponent.class, priority = 800)
public abstract class BridgeChatMixin {
    @Shadow
    public abstract void addClientSystemMessage(Component message);

    @Inject(method = "addServerSystemMessage", at = @At("HEAD"), cancellable = true)
    public void addServerSystemMessage(Component message, CallbackInfo ci) {
        if (BridgeChatFeature.INSTANCE.shouldBlockBridgeMessage(message)) {
            ci.cancel();
            return;
        }

        // The spam suffix can sit directly before the discord warning; the suffix remover only removes
        // the suffix itself and leaves the warning intact for the discord warning removal below
        Component spamSuffixResult = BridgeSpamSuffixRemover.INSTANCE.handleMessage(message);
        Component baseMessage = spamSuffixResult != null ? spamSuffixResult : message;

        Component discordWarningResult = DiscordWarningRemover.INSTANCE.handleMessage(baseMessage);
        Component cleanedMessage = discordWarningResult != null ? discordWarningResult : baseMessage;

        Component bridgeResult = BridgeChatFeature.INSTANCE.handleBridgeMessage(cleanedMessage);

        if(bridgeResult != null) {
            addClientSystemMessage(bridgeResult);
            ci.cancel();

            return;
        }

        if(discordWarningResult != null) {
            addClientSystemMessage(discordWarningResult);
            ci.cancel();

            return;
        }

        if(spamSuffixResult != null) {
            addClientSystemMessage(spamSuffixResult);
            ci.cancel();
        }
    }

    @Inject(method = "addMessageToQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;removeLast()Ljava/lang/Object;"), cancellable = true)
    private void addMessage(GuiMessage message, CallbackInfo ci) {
        if(FeaturesCategory.INSTANCE.getUnlimitedChat()) ci.cancel();
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;removeLast()Ljava/lang/Object;"), cancellable = true)
    private void addVisibleMessage(GuiMessage message, CallbackInfo ci) {
        if(FeaturesCategory.INSTANCE.getUnlimitedChat()) ci.cancel();
    }
}
