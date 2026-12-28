package com.nef.notenoughfakepixel.platform;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.nef.notenoughfakepixel.mixin.RenderPipelinesAccessor;
import com.nef.notenoughfakepixel.mixin.RenderTypeInvoker;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class WorldLayers {
    private WorldLayers() {
    }

    public static RenderType overlay(String name, boolean filled, boolean throughWalls, double width) {
        CompareOp depthTest = throughWalls ? CompareOp.ALWAYS_PASS : DepthStencilState.DEFAULT.depthTest();
        var pipeline = RenderPipeline.builder(filled ? RenderPipelinesAccessor.nef$filledSnippet()
                        : RenderPipelinesAccessor.nef$linesSnippet())
                .withLocation(Identifier.fromNamespaceAndPath("notenoughfakepixel", name))
                .withVertexBinding(0, filled ? DefaultVertexFormat.POSITION_COLOR
                        : DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
                .withPrimitiveTopology(filled ? PrimitiveTopology.QUADS : PrimitiveTopology.LINES)
                .withDepthStencilState(new DepthStencilState(depthTest, false))
                .withCull(false)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .build();
        return RenderTypeInvoker.nef$create(name,
                RenderSetup.builder(RenderPipelinesAccessor.nef$register(pipeline)).createRenderSetup());
    }

    public static RenderType beacon(String name, Identifier texture, boolean translucent) {
        var pipeline = RenderPipeline.builder(RenderPipelinesAccessor.nef$beaconSnippet())
                .withLocation(Identifier.fromNamespaceAndPath("notenoughfakepixel", name))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withColorTargetState(translucent ? new ColorTargetState(BlendFunction.TRANSLUCENT)
                        : ColorTargetState.DEFAULT)
                .build();
        return RenderTypeInvoker.nef$create(name, RenderSetup.builder(RenderPipelinesAccessor.nef$register(pipeline))
                .withTexture("Sampler0", texture).createRenderSetup());
    }
}
