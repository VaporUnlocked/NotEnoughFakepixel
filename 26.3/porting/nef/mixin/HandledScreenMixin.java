package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nef.notenoughfakepixel.features.skyblock.dungeons.SalvageProtection;
import com.nef.notenoughfakepixel.features.skyblock.dungeons.TerminalSolver;
import com.nef.notenoughfakepixel.features.skyblock.enchanting.ExperimentationSolver;
import com.nef.notenoughfakepixel.features.skyblock.inventory.MiddleClickMenus;
import com.nef.notenoughfakepixel.features.skyblock.slotlocking.SlotLocking;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import port263.Compat;

@Mixin(AbstractContainerScreen.class)
abstract class HandledScreenMixin {
    @Shadow protected Slot hoveredSlot;

    @Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
    private void nef$hideIncorrectTerminalItem(GuiGraphicsExtractor context, Slot slot, int x, int y,
            CallbackInfo callback) {
        if (TerminalSolver.INSTANCE.hidesSlot(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this, slot)) {
            callback.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void nef$handleCustomTerminalClick(MouseButtonEvent click, boolean doubleClick,
            CallbackInfoReturnable<Boolean> callback) {
        if (TerminalSolver.INSTANCE.customClick(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this,
                click.x(), click.y(), Compat.legacyMouse(click))) callback.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void nef$handleCustomTerminalRelease(MouseButtonEvent click, CallbackInfoReturnable<Boolean> callback) {
        if (TerminalSolver.INSTANCE.custom(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this)) {
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void nef$suppressCustomTerminalDragging(MouseButtonEvent click, double deltaX, double deltaY,
            CallbackInfoReturnable<Boolean> callback) {
        if (TerminalSolver.INSTANCE.custom(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this)) {
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void nef$suppressCustomTerminalSlotKeys(KeyEvent input, CallbackInfoReturnable<Boolean> callback) {
        var client = Minecraft.getInstance();
        if (TerminalSolver.INSTANCE.custom(client, (AbstractContainerScreen<?>) (Object) this)
                && !input.isEscape() && !client.options.keyInventory.matches(input)) callback.setReturnValue(true);
    }

    @WrapOperation(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handleContainerInput(IIILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"))
    private void nef$translateMenuClick(MultiPlayerGameMode interaction, int syncId, int slot, int button,
            ContainerInput action, Player player, Operation<Void> original) {
        int translated = MiddleClickMenus.mouseButton(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this,
                syncId, slot, button, action);
        original.call(interaction, syncId, slot, translated, action, player);
    }

    @WrapOperation(method = {"extractSlot", "extractTooltip"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack nef$showRememberedSuperpairsCard(Slot slot, Operation<ItemStack> original) {
        return ExperimentationSolver.INSTANCE.displayStack(Minecraft.getInstance(),
                (AbstractContainerScreen<?>) (Object) this, slot, original.call(slot));
    }

    @ModifyReturnValue(method = "getTooltipFromContainerItem", at = @At("RETURN"))
    private List<Component> nef$markSalvageProtection(List<Component> tooltip, ItemStack stack) {
        return SalvageProtection.tooltip(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this,
                hoveredSlot, stack, tooltip);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void nef$drawSlotLocks(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo callback) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        SlotLocking.INSTANCE.draw(context, screen, mouseX, mouseY);
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void nef$hidePuzzleTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo callback) {
        var client = Minecraft.getInstance();
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (ExperimentationSolver.INSTANCE.hidesTooltip(client, screen, hoveredSlot)
                || TerminalSolver.INSTANCE.hidesTooltip(client, screen, hoveredSlot)
                || (hoveredSlot != null && TerminalSolver.INSTANCE.hidesSlot(client, screen, hoveredSlot))) callback.cancel();
    }
}
