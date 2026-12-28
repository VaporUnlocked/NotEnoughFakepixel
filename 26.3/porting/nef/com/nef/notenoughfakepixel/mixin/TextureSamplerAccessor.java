package com.nef.notenoughfakepixel.mixin;

import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractTexture.class)
public interface TextureSamplerAccessor {
    @Accessor("sampler")
    void nef$setSampler(GpuSampler sampler);
}
