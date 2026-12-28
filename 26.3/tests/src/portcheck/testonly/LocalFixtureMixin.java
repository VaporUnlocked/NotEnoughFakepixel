package portcheck.testonly;

import com.nef.notenoughfakepixel.serverdata.SkyblockDataTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Test mod only. Feed a local client's actual sidebar, tab, items and packets to the multiplayer tracker. */
@Mixin(value = SkyblockDataTracker.class, remap = false)
abstract class LocalFixtureMixin {
    @Redirect(method = {"onClientTick", "onGameMessage"}, at = @At(value = "INVOKE",
              target = "Lnet/minecraft/client/Minecraft;isLocalServer()Z"))
    private boolean check$useRecordedInputs(Minecraft client) {
        return !Boolean.getBoolean("nef.integration") && client.isLocalServer();
    }
}
