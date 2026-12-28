package com.nef.notenoughfakepixel.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nef.notenoughfakepixel.features.skyblock.qol.SwordOffhandShield;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class LocalOffhandRenderMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void nef$hideLocalShield(ArmedEntityRenderState state, ItemStackRenderState itemState, ItemStack stack,
            HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        var player = Minecraft.getInstance().player;
        if (player != null && state instanceof AvatarRenderState avatar && avatar.id == player.getId()
                && arm != player.getMainArm() && SwordOffhandShield.hidden(player, stack)) {
            callback.cancel();
        }
    }
}
