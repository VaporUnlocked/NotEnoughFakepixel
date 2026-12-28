package port263;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.joml.Matrix4f;

public interface LegacyBuffers {
    VertexConsumer getBuffer(RenderType layer);

    static BufferSource immediate(ByteBufferBuilder backing) { return new BufferSource(); }
    static BufferSource immediateWithBuffers(SequencedMap<RenderType, ByteBufferBuilder> layers, ByteBufferBuilder backing) {
        return new BufferSource();
    }

    static void submitVertices(RenderType layer, CustomGeometryRenderer draw) {
        Scope.current().submit(layer, draw);
    }

    interface Submitter {
        void submit(RenderType layer, CustomGeometryRenderer draw);
        void text(Matrix4f transform, FormattedCharSequence text, float x, float y, boolean shadow,
                  Font.DisplayMode mode, int color, int background, int light);
    }

    final class Scope implements AutoCloseable {
        private static final ThreadLocal<Submitter> CURRENT = new ThreadLocal<>();
        private final Submitter previous;

        public Scope(Submitter next) {
            previous = CURRENT.get();
            CURRENT.set(next);
        }

        private static Submitter current() {
            Submitter sink = CURRENT.get();
            if (sink == null) {
                throw new IllegalStateException("Legacy world vertices must be collected during world extraction");
            }
            return sink;
        }

        @Override
        public void close() {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    final class BufferSource implements LegacyBuffers {
        private final Map<RenderType, Stream> buffers = new LinkedHashMap<>();
        private RenderType last;

        @Override
        public VertexConsumer getBuffer(RenderType layer) {
            last = layer;
            return buffers.computeIfAbsent(layer, ignored -> new Stream());
        }

        public void endBatch() {
            for (RenderType layer : List.copyOf(buffers.keySet())) {
                endBatch(layer);
            }
        }

        public void endLastBatch() {
            if (last != null) {
                endBatch(last);
            }
        }

        public void endBatch(RenderType layer) {
            Stream vertices = buffers.remove(layer);
            if (vertices != null && !vertices.vertices.isEmpty()) {
                List<Vertex> copy = List.copyOf(vertices.vertices);
                Scope.current().submit(layer, (pose, destination) -> {
                    for (Vertex vertex : copy) {
                        vertex.write(pose, destination);
                    }
                });
            }
        }
    }

    private static int queueText(Font font, String text, float x, float y, int color, boolean shadow,
                                 Matrix4f matrix, LegacyBuffers buffers, Font.DisplayMode mode, int background, int light) {
        if (text != null && !text.isEmpty()) {
            int argb = (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
            FormattedCharSequence visual = sink -> StringDecomposer.iterateFormatted(text, Style.EMPTY, sink);
            Scope.current().text(new Matrix4f(matrix), visual, x, y, shadow, mode, argb, background, light);
        }
        return (int) x + font.width(text == null ? "" : text) + (shadow ? 1 : 0);
    }

    static void drawText(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                         LegacyBuffers buffers, Font.DisplayMode mode, int background, int light) {
        queueText(font, text, x, y, color, shadow, matrix, buffers, mode, background, light);
    }

    static int drawTextAndMeasure(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                                  LegacyBuffers buffers, Font.DisplayMode mode, int background, int light) {
        return queueText(font, text, x, y, color, shadow, matrix, buffers, mode, background, light);
    }

    final class Stream implements VertexConsumer {
        private final List<Vertex> vertices = new ArrayList<>();
        private Vertex current;

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            current = new Vertex(x, y, z);
            vertices.add(current);
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor(a << 24 | r << 16 | g << 8 | b);
        }

        @Override public VertexConsumer setColor(int argb) { current.color = argb; current.flags |= 1; return this; }
        @Override public VertexConsumer setUv(float u, float v) { current.u = u; current.v = v; current.flags |= 2; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { current.u1 = u; current.v1 = v; current.flags |= 4; return this; }
        @Override public VertexConsumer setUv2(int u, int v) { current.u2 = u; current.v2 = v; current.flags |= 8; return this; }
        @Override public VertexConsumer setUv3(float u, float v) { current.u3 = u; current.v3 = v; current.flags |= 16; return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) {
            current.nx = x;
            current.ny = y;
            current.nz = z;
            current.flags |= 32;
            return this;
        }

        @Override public VertexConsumer setLineWidth(float width) { current.width = width; current.flags |= 64; return this; }
    }

    final class Vertex {
        final float x, y, z;
        float nx, ny, nz, u, v, u3, v3, width = 3f;
        int flags, color, u1, v1, u2, v2;

        Vertex(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }

        void write(com.mojang.blaze3d.vertex.PoseStack.Pose pose, VertexConsumer output) {
            output.addVertex(pose, x, y, z);
            if ((flags & 1) != 0) output.setColor(color);
            if ((flags & 2) != 0) output.setUv(u, v);
            if ((flags & 4) != 0) output.setUv1(u1, v1);
            if ((flags & 8) != 0) output.setUv2(u2, v2);
            if ((flags & 16) != 0) output.setUv3(u3, v3);
            if ((flags & 32) != 0) output.setNormal(pose, nx, ny, nz);
            if ((flags & 96) != 0) output.setLineWidth(width);
        }
    }
}
