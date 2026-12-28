package port263;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;

public final class LegacyGeometry {
    private static final int[] FACES = {
            0, 1, 3, 2, 4, 6, 7, 5, 0, 4, 5, 1,
            2, 3, 7, 6, 0, 2, 6, 4, 1, 5, 7, 3
    };

    private LegacyGeometry() { }

    public static void filledBox(PoseStack matrices, VertexConsumer vertices, double x0, double y0, double z0,
                                 double x1, double y1, double z1, float red, float green, float blue, float alpha) {
        PoseStack.Pose pose = matrices.last();
        for (int corner : FACES) {
            vertices.addVertex(pose, (float) ((corner & 1) == 0 ? x0 : x1),
                    (float) ((corner & 2) == 0 ? y0 : y1), (float) ((corner & 4) == 0 ? z0 : z1))
                    .setColor(red, green, blue, alpha);
        }
    }

    public static void lineBox(PoseStack.Pose pose, VertexConsumer vertices, AABB box,
                               float red, float green, float blue, float alpha) {
        lineBox(pose, vertices, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, red, green, blue, alpha);
    }

    public static void lineBox(PoseStack.Pose pose, VertexConsumer vertices, double x0, double y0, double z0,
                               double x1, double y1, double z1, float red, float green, float blue, float alpha) {
        for (int axis = 1; axis <= 4; axis <<= 1) {
            float nx = axis == 1 ? 1 : 0;
            float ny = axis == 2 ? 1 : 0;
            float nz = axis == 4 ? 1 : 0;
            for (int corner = 0; corner < 8; corner++) {
                if ((corner & axis) != 0) continue;
                for (int end = 0; end <= 1; end++) {
                    int vertex = corner | axis * end;
                    vertices.addVertex(pose, (float) ((vertex & 1) == 0 ? x0 : x1),
                            (float) ((vertex & 2) == 0 ? y0 : y1), (float) ((vertex & 4) == 0 ? z0 : z1))
                            .setColor(red, green, blue, alpha).setNormal(pose, nx, ny, nz).setLineWidth(3f);
                }
            }
        }
    }

    public static void lineBox(PoseStack pose, VertexConsumer vertices, AABB box,
                               float red, float green, float blue, float alpha) {
        lineBox(pose.last(), vertices, box, red, green, blue, alpha);
    }
}
