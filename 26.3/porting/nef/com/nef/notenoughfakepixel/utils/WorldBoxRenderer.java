package com.nef.notenoughfakepixel.utils;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nef.notenoughfakepixel.platform.WorldFrame;
import com.nef.notenoughfakepixel.platform.WorldLayers;
import java.util.Collection;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class WorldBoxRenderer implements AutoCloseable {
    private static final float LINE_WIDTH = 3.0F;
    private static final int[] FACES = {
            0, 1, 3, 2, 4, 6, 7, 5, 0, 4, 5, 1,
            2, 3, 7, 6, 0, 2, 6, 4, 1, 5, 7, 3
    };

    public void draw(WorldFrame frame, Collection<Marker> markers, boolean filled, boolean throughWalls) {
        if (markers.isEmpty() || frame.matrixStack() == null) {
            return;
        }
        List<Marker> snapshot = List.copyOf(markers);
        Vec3 camera = frame.cameraPosition();
        frame.submit(Layers.layer(filled, throughWalls), (pose, vertices) -> {
            for (Marker marker : snapshot) {
                AABB box = marker.box().move(-camera.x, -camera.y, -camera.z);
                if (filled) {
                    for (int corner : FACES) {
                        addVertex(vertices, pose, corner(box, corner), marker.color());
                    }
                } else {
                    for (int direction = 1; direction <= 4; direction <<= 1) {
                        for (int corner = 0; corner < 8; corner++) {
                            if ((corner & direction) == 0) {
                                line(vertices, pose, corner(box, corner), corner(box, corner | direction),
                                        marker.color(), marker.color());
                            }
                        }
                    }
                }
            }
        });
    }

    public void drawPath(WorldFrame frame, List<Vec3> path, int color, boolean throughWalls) {
        drawPath(frame, path, ignored -> color, throughWalls);
    }

    public void drawPath(WorldFrame frame, List<Vec3> path, IntUnaryOperator colorAt, boolean throughWalls) {
        if (path.size() < 2 || frame.matrixStack() == null) {
            return;
        }
        List<Vec3> points = List.copyOf(path);
        int[] colors = new int[points.size()];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = colorAt.applyAsInt(i);
        }
        Vec3 camera = frame.cameraPosition();
        frame.submit(Layers.layer(false, throughWalls), (pose, vertices) -> {
            for (int i = 1; i < points.size(); i++) {
                line(vertices, pose, points.get(i - 1).subtract(camera), points.get(i).subtract(camera),
                        colors[i - 1], colors[i]);
            }
        });
    }

    public void drawBillboards(WorldFrame frame, Collection<Vec3> points, float size, int color) {
        if (points.isEmpty() || frame.matrixStack() == null) {
            return;
        }
        List<Vec3> snapshot = List.copyOf(points);
        Vec3 camera = frame.cameraPosition();
        Quaternionf rotation = new Quaternionf(frame.camera().rotation());
        float half = size / 2.0F;
        var corners = new Vector3f[] {
                new Vector3f(-half, -half, 0).rotate(rotation), new Vector3f(-half, half, 0).rotate(rotation),
                new Vector3f(half, half, 0).rotate(rotation), new Vector3f(half, -half, 0).rotate(rotation)
        };
        frame.submit(Layers.layer(true, true), (pose, vertices) -> {
            for (Vec3 point : snapshot) {
                Vec3 center = point.subtract(camera);
                for (Vector3f offset : corners) {
                    addVertex(vertices, pose, center.add(offset.x, offset.y, offset.z), color);
                }
            }
        });
    }

    private static Vec3 corner(AABB box, int corner) {
        return new Vec3((corner & 1) == 0 ? box.minX : box.maxX,
                (corner & 2) == 0 ? box.minY : box.maxY,
                (corner & 4) == 0 ? box.minZ : box.maxZ);
    }

    private static void addVertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 position, int color) {
        vertices.addVertex(pose, (float) position.x, (float) position.y, (float) position.z).setColor(color);
    }

    private static void line(VertexConsumer vertices, PoseStack.Pose pose, Vec3 from, Vec3 to, int fromColor, int toColor) {
        Vec3 direction = to.subtract(from);
        if (direction.lengthSqr() == 0) {
            return;
        }
        Vec3 normal = direction.normalize();
        vertices.addVertex(pose, (float) from.x, (float) from.y, (float) from.z).setColor(fromColor)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(LINE_WIDTH);
        vertices.addVertex(pose, (float) to.x, (float) to.y, (float) to.z).setColor(toColor)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(LINE_WIDTH);
    }

    @Override
    public void close() {
        // The vanilla submission queue owns the vertex buffers.
    }

    public record Marker(AABB box, int color) { }

    private static final class Layers {
        private static final RenderType FILL = WorldLayers.overlay("nef_box_fill", true, false, LINE_WIDTH);
        private static final RenderType THROUGH_FILL = WorldLayers.overlay("nef_box_fill_through_walls", true, true, LINE_WIDTH);
        private static final RenderType LINE = WorldLayers.overlay("nef_box_lines", false, false, LINE_WIDTH);
        private static final RenderType THROUGH_LINE = WorldLayers.overlay("nef_box_lines_through_walls", false, true, LINE_WIDTH);

        private static RenderType layer(boolean filled, boolean throughWalls) {
            return filled ? (throughWalls ? THROUGH_FILL : FILL) : (throughWalls ? THROUGH_LINE : LINE);
        }
    }
}
