package com.nef.notenoughfakepixel.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiGraphicsExtractor.class)
public interface DrawContextTextureAccessor {
    @Invoker("innerBlit")
    void nef$submitTintedTexture(RenderPipeline pipeline, Identifier texture, int left, int right, int top, int bottom,
                                 float u1, float u2, float v1, float v2, int color);

    @Invoker("innerFill")
    void nef$submitColoredRectangle(RenderPipeline pipeline, TextureSetup texture, int left, int top, int right,
                                    int bottom, int color, Integer alternateColor);
}
