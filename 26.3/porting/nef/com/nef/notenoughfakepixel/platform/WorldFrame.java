package com.nef.notenoughfakepixel.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import port263.LegacyBuffers;

public record WorldFrame(ClientLevel world, Camera camera, PoseStack matrixStack, float tickDelta,
                         List<Geometry> geometry) {
    private static final RenderStateDataKey<List<Geometry>> GEOMETRY = RenderStateDataKey.create();
    private static final List<Consumer<WorldFrame>> LISTENERS = new CopyOnWriteArrayList<>();

    static {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var geometry = new ArrayList<Geometry>();
            var frame = new WorldFrame(context.level(), context.camera(), new PoseStack(),
                    context.deltaTracker().getGameTimeDeltaPartialTick(false), geometry);
            try (var ignored = new LegacyBuffers.Scope(frame.legacySubmitter())) {
                for (Consumer<WorldFrame> listener : LISTENERS) {
                    listener.accept(frame);
                }
            }
            ((FabricRenderState) context.levelState()).setData(GEOMETRY, List.copyOf(geometry));
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            List<Geometry> geometry = ((FabricRenderState) context.levelState()).getDataOrDefault(GEOMETRY, List.of());
            PoseStack pose = context.poseStack();
            for (Geometry submit : geometry) {
                pose.pushPose();
                try {
                    pose.mulPose(submit.transform().pose());
                    submit.draw().submit(pose, context.submitNodeCollector());
                } finally {
                    pose.popPose();
                }
            }
        });
    }

    public WorldFrame(ClientLevel world, Camera camera, PoseStack matrixStack, float tickDelta) {
        this(world, camera, matrixStack, tickDelta, new ArrayList<>());
    }

    public static void register(Consumer<WorldFrame> listener) {
        LISTENERS.add(listener);
    }

    public Vec3 cameraPosition() {
        return camera.position();
    }

    public void submit(RenderType layer, CustomGeometryRenderer draw) {
        geometry.add(new Geometry(matrixStack.last().copy(), (pose, collector) ->
                collector.submitCustomGeometry(pose, layer, draw)));
    }

    private LegacyBuffers.Submitter legacySubmitter() {
        return new LegacyBuffers.Submitter() {
            @Override
            public void submit(RenderType layer, CustomGeometryRenderer draw) {
                geometry.add(new Geometry(new PoseStack.Pose(), (pose, collector) ->
                        collector.submitCustomGeometry(pose, layer, draw)));
            }

            @Override
            public void text(Matrix4f transform, FormattedCharSequence text, float x, float y, boolean shadow,
                             Font.DisplayMode mode, int color, int background, int light) {
                var copiedPose = new PoseStack.Pose();
                copiedPose.mulPose(transform);
                geometry.add(new Geometry(copiedPose, (pose, collector) ->
                        collector.submitText(pose, x, y, text, shadow, mode, light, color, background, 0)));
            }
        };
    }

    @FunctionalInterface
    public interface Submission {
        void submit(PoseStack poseStack, OrderedSubmitNodeCollector collector);
    }

    public record Geometry(PoseStack.Pose transform, Submission draw) { }
}
