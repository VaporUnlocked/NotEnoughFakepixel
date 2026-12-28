package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nef.notenoughfakepixel.config.ClientConfig;
import com.nef.notenoughfakepixel.features.skyblock.mining.crystalhollows.waypoints.CrystalHollowsWaypoints;
import com.nef.notenoughfakepixel.features.skyblock.qol.CopyChatMessage;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatComponent.class)
abstract class ChatHudMixin {
    @WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
    private List<FormattedCharSequence> nef$addChatButtons(GuiMessage message, Font font, int width,
            Operation<List<FormattedCharSequence>> original) {
        var settings = ClientConfig.configuration().misc;
        Component content = message.content();
        Component displayed = settings.qolCopyChatMsg ? CopyChatMessage.withCopyButton(content, settings.copyChatString) : content;
        Component decorated = CrystalHollowsWaypoints.decorateChat(content, displayed);
        if (decorated == content) return original.call(message, font, width);
        var presentation = new GuiMessage(message.addedTime(), decorated, message.signature(), message.source(), message.tag());
        return original.call(presentation, font, width);
    }
}
