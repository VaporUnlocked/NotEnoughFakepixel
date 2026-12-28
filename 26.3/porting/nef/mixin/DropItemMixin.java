package com.nef.notenoughfakepixel.mixin;

import com.nef.notenoughfakepixel.features.skyblock.slotlocking.SlotLocking;
import com.nef.notenoughfakepixel.utils.Logger;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class DropItemMixin {
    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void nef$protectItemDrop(LocalPlayer player, boolean entireStack, CallbackInfo callback) {
        if (SlotLocking.INSTANCE.blocksDrop(player.getInventory())) {
            Logger.feedbackError("Slot locking blocked the item drop.");
            callback.cancel();
        }
    }
}
