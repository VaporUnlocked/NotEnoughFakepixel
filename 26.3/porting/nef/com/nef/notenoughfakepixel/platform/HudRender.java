package com.nef.notenoughfakepixel.platform;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public final class HudRender {
    private static final List<HudElement> CALLBACKS = new ArrayList<>();

    static {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("notenoughfakepixel", "overlays"), (context, ticks) -> {
            for (HudElement callback : CALLBACKS) {
                callback.extractRenderState(context, ticks);
            }
        });
    }

    private HudRender() {
    }

    public static void register(HudElement callback) {
        CALLBACKS.add(callback);
    }
}
