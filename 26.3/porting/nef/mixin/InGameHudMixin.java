package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nef.notenoughfakepixel.config.ClientConfig;
import com.nef.notenoughfakepixel.features.skyblock.overlays.stats.PlayerStatBars;
import com.nef.notenoughfakepixel.features.skyblock.qol.SwordOffhandShield;
import com.nef.notenoughfakepixel.serverdata.SkyblockData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class InGameHudMixin {
    @ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
    private Component nef$observeActionBarStats(Component message) {
        return PlayerStatBars.INSTANCE.actionBar(Minecraft.getInstance(), message);
    }

    @Inject(method = {"extractPlayerHealth", "extractVehicleHealth"}, at = @At("HEAD"), cancellable = true)
    private void nef$hideVanillaStatBars(CallbackInfo callback) {
        if (PlayerStatBars.INSTANCE.hidesVanillaHud(Minecraft.getInstance())) callback.cancel();
    }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
    private boolean nef$showExperienceLevel(GuiGraphicsExtractor context, Font font, int level) {
        return !PlayerStatBars.INSTANCE.hidesVanillaHud(Minecraft.getInstance());
    }

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void nef$hidePotionEffectHud(CallbackInfo callback) {
        if (SkyblockData.isSkyblock() && ClientConfig.configuration().qol.qolDisablePotionEffectsHud) callback.cancel();
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack nef$hideSwordShieldSlot(Player player, Operation<ItemStack> original) {
        ItemStack stack = original.call(player);
        return SwordOffhandShield.hidden(player, stack) ? ItemStack.EMPTY : stack;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void nef$drawStatBars(GuiGraphicsExtractor context, DeltaTracker delta, CallbackInfo callback) {
        PlayerStatBars.INSTANCE.renderClosedChatHud(context);
    }
}
