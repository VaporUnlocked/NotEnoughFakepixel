package com.nef.notenoughfakepixel.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.nef.notenoughfakepixel.config.ClientConfig;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Lightmap.class)
abstract class LightmapTextureManagerMixin {
    @Shadow @Final private GpuTexture texture;
    @Unique private static final Vector4fc NEF_WHITE = new Vector4f(1f);
    @Unique private boolean nef$fullbright;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nef$applyFullbright(LightmapRenderState state, CallbackInfo callback) {
        boolean enabled = ClientConfig.configuration().qol.visualTweaks.qolFullbright;
        if (enabled) {
            if (!nef$fullbright) {
                RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture, NEF_WHITE);
            }
            callback.cancel();
        } else if (nef$fullbright) {
            state.needsUpdate = true;
        }
        nef$fullbright = enabled;
    }
}
