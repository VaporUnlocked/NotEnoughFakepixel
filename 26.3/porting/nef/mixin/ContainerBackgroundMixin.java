package com.nef.notenoughfakepixel.mixin;

import com.nef.notenoughfakepixel.features.skyblock.qol.slothighlight.HightlightSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ContainerScreen.class)
abstract class ContainerBackgroundMixin extends AbstractContainerScreen<ChestMenu> {
    protected ContainerBackgroundMixin(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 114 + menu.getRowCount() * 18);
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void nef$drawSlotHighlights(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta,
            CallbackInfo callback) {
        HightlightSlot.renderChestHighlights(context, menu, getTitle(), leftPos, topPos);
    }
}
