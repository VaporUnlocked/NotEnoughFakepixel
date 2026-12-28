package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.nef.notenoughfakepixel.features.skyblock.mining.MiningAbilityCooldown;
import com.nef.notenoughfakepixel.features.skyblock.qol.VisualCooldowns;
import com.nef.notenoughfakepixel.features.skyblock.slotlocking.SlotLocking;
import com.nef.notenoughfakepixel.utils.EntityGlow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftClientMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void nef$trackCooldownUse(CallbackInfo callback) {
        var player = ((Minecraft) (Object) this).player;
        VisualCooldowns.INSTANCE.recordUse(player);
        MiningAbilityCooldown.INSTANCE.recordUse(player);
    }

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void nef$trackCooldownAttack(CallbackInfoReturnable<Boolean> callback) {
        VisualCooldowns.INSTANCE.recordUse(((Minecraft) (Object) this).player);
    }

    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private boolean nef$hasEntityGlow(boolean vanilla, Entity entity) {
        return vanilla || EntityGlow.color(entity) != null;
    }

    @WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private boolean nef$protectOffhandSwap(ClientPacketListener handler, Packet<?> packet) {
        if (!(packet instanceof ServerboundPlayerActionPacket action)
                || action.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) return true;
        var player = Minecraft.getInstance().player;
        return player == null || !SlotLocking.INSTANCE.protectsInventoryIndex(player.getInventory().getSelectedSlot());
    }
}
