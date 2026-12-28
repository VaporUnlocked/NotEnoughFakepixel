package com.nef.notenoughfakepixel.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
    @Accessor("DEBUG_FILLED_SNIPPET")
    static RenderPipeline.Snippet nef$filledSnippet() {
        throw new AssertionError();
    }

    @Accessor("LINES_SNIPPET")
    static RenderPipeline.Snippet nef$linesSnippet() {
        throw new AssertionError();
    }

    @Accessor("BEACON_BEAM_SNIPPET")
    static RenderPipeline.Snippet nef$beaconSnippet() {
        throw new AssertionError();
    }

    @Invoker("register")
    static RenderPipeline nef$register(RenderPipeline pipeline) {
        throw new AssertionError();
    }
}
