package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.nef.notenoughfakepixel.config.ClientConfig;
import com.nef.notenoughfakepixel.config.features.QualityOfLife.ItemAnimation;
import com.nef.notenoughfakepixel.features.skyblock.qol.SwordOffhandShield;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HeldItemRendererMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void nef$hideOffhandShield(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        if (hand == InteractionHand.OFF_HAND && SwordOffhandShield.hidden(Minecraft.getInstance().player, item)) {
            callback.cancel();
        }
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void nef$positionHeldItem(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        var settings = ClientConfig.configuration().qol.itemAnimation;
        if (item.isEmpty() || item.is(Items.FILLED_MAP) || !settings.customAnimations) return;
        var local = Minecraft.getInstance().player;
        if (item.getUseAnimation() == ItemUseAnimation.DRINK && local != null && local.isUsingItem()
                && local.getUseItemRemainingTicks() > 0 && local.getUsedItemHand() == hand) return;
        nef$offsetHeldItem(pose, nef$arm(player, hand), settings);
    }

    @WrapOperation(method = "swingArm", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void nef$scaleSwingOffset(PoseStack pose, float x, float y, float z, Operation<Void> original) {
        var settings = ClientConfig.configuration().qol.itemAnimation;
        float scale = settings.customAnimations && settings.doesScaleSwing ? nef$itemScale(settings) : 1f;
        original.call(pose, x * scale, y * scale, z * scale);
    }

    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyEatTransform(Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/world/entity/HumanoidArm;FI)V"))
    private void nef$adjustDrinkingAnimation(FirstPersonHandsAndItemsRenderer renderer, PoseStack pose,
            float delta, HumanoidArm arm, float ticksLeft, int duration, Operation<Void> original,
            @Local(argsOnly = true) ItemStack item) {
        var settings = ClientConfig.configuration().qol.itemAnimation;
        if (item.getUseAnimation() == ItemUseAnimation.DRINK && settings.customAnimations) {
            if (settings.drinkingSelector == 1) {
                float remaining = ticksLeft - delta + 1f;
                if (remaining / Math.max(1, duration) < .8f) {
                    pose.translate(0f, (float) Math.abs(Math.cos(remaining * Math.PI / 4.0) * .1), 0f);
                }
                return;
            }
            if (settings.drinkingSelector == 2) nef$offsetHeldItem(pose, arm, settings);
        }
        original.call(renderer, pose, delta, arm, ticksLeft, duration);
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void nef$adjustItemRender(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        var settings = ClientConfig.configuration().qol.itemAnimation;
        if (item.isEmpty() || !settings.customAnimations) return;
        float side = nef$arm(player, hand) == HumanoidArm.LEFT ? -1f : 1f;
        if (settings.customPitch != 0f) pose.rotateDegrees(Axis.XP, settings.customPitch);
        if (settings.customYaw != 0f) pose.rotateDegrees(Axis.YP, side * settings.customYaw);
        if (settings.customRoll != 0f) pose.rotateDegrees(Axis.ZP, side * settings.customRoll);
        if (settings.customSize != 0f) {
            float scale = nef$itemScale(settings);
            pose.scale(scale, scale, scale);
        }
    }

    @Unique private static HumanoidArm nef$arm(PlayerRenderState player, InteractionHand hand) {
        HumanoidArm main = player.avatarRenderState.mainArm;
        return hand == InteractionHand.MAIN_HAND ? main : main.getOpposite();
    }

    @Unique private static void nef$offsetHeldItem(PoseStack pose, HumanoidArm arm, ItemAnimation settings) {
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
        pose.translate(side * .56f * settings.customX, .52f * settings.customY, -.72f * settings.customZ);
    }

    @Unique private static float nef$itemScale(ItemAnimation settings) {
        return (float) Math.exp(settings.customSize);
    }
}
