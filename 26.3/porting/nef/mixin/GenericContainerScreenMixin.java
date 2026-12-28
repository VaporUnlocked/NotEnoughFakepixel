package com.nef.notenoughfakepixel.mixin;

import com.nef.notenoughfakepixel.features.skyblock.dungeons.TerminalSolver;
import com.nef.notenoughfakepixel.features.skyblock.enchanting.ExperimentationSolver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class GenericContainerScreenMixin {
    @Shadow protected Slot hoveredSlot;
    @Shadow protected int leftPos;
    @Shadow protected int topPos;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void nef$renderCustomTerminal(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta,
            CallbackInfo callback) {
        if ((Object) this instanceof ContainerScreen screen
                && TerminalSolver.INSTANCE.renderCustom(Minecraft.getInstance(), screen, context, mouseX, mouseY)) {
            hoveredSlot = null;
            callback.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void nef$drawPuzzleClues(GuiGraphicsExtractor context, int x, int y, float delta, CallbackInfo callback) {
        if ((Object) this instanceof ContainerScreen screen) {
            var client = Minecraft.getInstance();
            ExperimentationSolver.INSTANCE.render(client, screen, context, leftPos, topPos);
            TerminalSolver.INSTANCE.renderHints(client, screen, context, leftPos, topPos);
        }
    }
}
