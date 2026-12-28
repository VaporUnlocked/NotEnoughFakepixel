package com.nef.notenoughfakepixel.mixin;

import com.nef.notenoughfakepixel.config.ClientConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class WorldRendererMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void nef$skipRain(ClientLevel level, float delta, Vec3 position, WeatherRenderState state,
                              CallbackInfo callback) {
        if (ClientConfig.configuration().qol.visualTweaks.qolDisableRain) {
            state.rainColumns.clear();
            state.snowColumns.clear();
        }
    }
}
