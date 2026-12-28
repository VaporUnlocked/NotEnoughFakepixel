package com.nef.notenoughfakepixel.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.nef.notenoughfakepixel.mixin.DrawContextTextureAccessor;
import com.nef.notenoughfakepixel.mixin.GuiStateAccessor;
import com.nef.notenoughfakepixel.mixin.TextureSamplerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;

public final class NefGuiCompat {
    private NefGuiCompat() { }

    public static GuiRenderState guiRenderState(GameRenderer gameRenderer) {
        return ((GuiStateAccessor) (Object) Minecraft.getInstance().gui).nef$getRenderState();
    }

    public static void submitColoredRectangle(GuiGraphicsExtractor graphics, RenderPipeline pipeline, TextureSetup texture,
                                              int left, int top, int right, int bottom, int color, Integer alternate) {
        ((DrawContextTextureAccessor) (Object) graphics).nef$submitColoredRectangle(
                pipeline, texture, left, top, right, bottom, color, alternate);
    }

    public static void setFilter(AbstractTexture texture, boolean blur, boolean mipmaps) {
        FilterMode filter = blur ? FilterMode.LINEAR : FilterMode.NEAREST;
        ((TextureSamplerAccessor) (Object) texture).nef$setSampler(
                RenderSystem.getSamplerCache().getClampToEdge(filter, mipmaps));
    }
}
