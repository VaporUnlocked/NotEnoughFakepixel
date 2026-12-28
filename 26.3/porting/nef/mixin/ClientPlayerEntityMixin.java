package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.nef.notenoughfakepixel.config.ClientConfig;
import com.nef.notenoughfakepixel.features.skyblock.inventory.PagedMenuTracker;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class ClientPlayerEntityMixin {
    @Inject(method = "closeContainer", at = @At("HEAD"))
    private void nef$closeTrackedMenu(CallbackInfo callback) {
        PagedMenuTracker.menuClosed();
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Input;sprint()Z"))
    private boolean nef$alwaysSprint(boolean pressed) {
        return pressed || ClientConfig.configuration().misc.qolAlwaysSprint;
    }
}
