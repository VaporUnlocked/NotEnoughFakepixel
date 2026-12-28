package com.nef.notenoughfakepixel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.nef.notenoughfakepixel.features.skyblock.qol.TeleportCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void nef$smoothTeleport(CallbackInfo callback) {
        Camera camera = (Camera) (Object) this;
        Vec3 position = camera.position();
        Vec3 animated = TeleportCamera.INSTANCE.cameraPosition(camera.entity(), position, camera.isDetached());
        if (animated != position) setPosition(animated);
    }

    @ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
    private float nef$etherwarpFov(float fov, float tickDelta) {
        return (float) TeleportCamera.INSTANCE.zoomFov((Camera) (Object) this, tickDelta, fov);
    }
}
