package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The vertices of an item as it is rendered in a GUI, so that it can be rendered again without going through its model.
 * Quads that are seen edge-on are left out, as they are invisible on a flattened icon.
 * @author rubensworks
 */
public final class IconMesh {

    // Doubled projected areas below this are edge-on, such as the sides of generated item models
    static final float MIN_AREA = 1e-6F;
    static final int FLOATS = 8;
    static final int INTS = 3;
    // Only used on the render thread
    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();

    private final BakedModel model;
    private final RenderType[] renderTypes;
    // Per vertex: x, y, z, u, v, normal x, y, z
    private final float[][] floats;
    // Per vertex: color, overlay, light
    private final int[][] ints;

    IconMesh(BakedModel model, RenderType[] renderTypes, float[][] floats, int[][] ints) {
        this.model = model;
        this.renderTypes = renderTypes;
        this.floats = floats;
        this.ints = ints;
    }

    /**
     * Items with their own renderer can change from frame to frame,
     * and the glint of compasses and clocks depends on where they are rendered.
     * @param stack An item.
     * @param model The item model of the item, with its overrides resolved.
     * @return If the item looks the same every time it is rendered with this model.
     */
    public static boolean canRecord(ItemStack stack, BakedModel model) {
        return !model.isCustomRenderer() && !stack.is(ItemTags.COMPASSES) && !stack.is(Items.CLOCK);
    }

    /**
     * @param itemRenderer The item renderer.
     * @param stack An item for which {@link #canRecord(ItemStack, BakedModel)} holds.
     * @param model The item model of the item, with its overrides resolved.
     * @return The vertices of the item in a GUI, centered around the origin, with only the light that is baked into its model.
     */
    public static IconMesh record(ItemRenderer itemRenderer, ItemStack stack, BakedModel model) {
        Recorder recorder = new Recorder();
        itemRenderer.render(stack, ItemDisplayContext.GUI, false, new PoseStack(), recorder, 0, OverlayTexture.NO_OVERLAY, model);
        return recorder.build(model);
    }

    /**
     * @param model The current item model of the item, with its overrides resolved.
     * @return If this was recorded from that model, which changes with overrides and when resources are reloaded.
     */
    public boolean isFor(BakedModel model) {
        return this.model == model;
    }

    int getVertexCount() {
        int count = 0;
        for (float[] f : floats) {
            count += f.length / FLOATS;
        }
        return count;
    }

    /**
     * Render the item like {@link ItemRenderer#render} would.
     * @param buffer The buffer source.
     * @param pose The position transformation.
     * @param normal The normal transformation.
     * @param light The packed light value, which is raised to the light that is baked into the model.
     */
    public void render(MultiBufferSource buffer, Matrix4f pose, Matrix3f normal, int light) {
        for (int part = 0; part < renderTypes.length; part++) {
            VertexConsumer vb = buffer.getBuffer(renderTypes[part]);
            float[] f = floats[part];
            int[] in = ints[part];
            for (int fi = 0, ii = 0; fi < f.length; fi += FLOATS, ii += INTS) {
                pose.transformPosition(f[fi], f[fi + 1], f[fi + 2], POSITION);
                normal.transform(f[fi + 5], f[fi + 6], f[fi + 7], NORMAL);
                vb.addVertex(POSITION.x, POSITION.y, POSITION.z, in[ii], f[fi + 3], f[fi + 4], in[ii + 1], maxLight(light, in[ii + 2]),
                        NORMAL.x, NORMAL.y, NORMAL.z);
            }
        }
    }

    /**
     * @return The highest block and sky light of two packed light values, like baked light is applied to items.
     */
    static int maxLight(int a, int b) {
        return Math.max(a & 0xFFFF, b & 0xFFFF) | Math.max(a >>> 16, b >>> 16) << 16;
    }

    /**
     * Move the quads that are not seen edge-on when looking down the z axis to the front of the arrays.
     * @param f The floats of quads.
     * @param in The ints of the same quads.
     * @param vertices The number of vertices.
     * @return The number of vertices that are kept.
     */
    static int removeEdgeOnQuads(float[] f, int[] in, int vertices) {
        int kept = 0;
        for (int quad = 0; quad < vertices / 4; quad++) {
            int a = quad * 4 * FLOATS;
            int b = a + FLOATS;
            int c = b + FLOATS;
            int d = c + FLOATS;
            // The cross product of the diagonals is twice the area, projected onto the icon
            float area = (f[c] - f[a]) * (f[d + 1] - f[b + 1]) - (f[c + 1] - f[a + 1]) * (f[d] - f[b]);
            if (Math.abs(area) > MIN_AREA) {
                System.arraycopy(f, a, f, kept * FLOATS, 4 * FLOATS);
                System.arraycopy(in, quad * 4 * INTS, in, kept * INTS, 4 * INTS);
                kept += 4;
            }
        }
        return kept;
    }

    /**
     * Records the vertices of each render type.
     */
    static final class Recorder implements MultiBufferSource {

        private final Map<RenderType, Part> parts = new LinkedHashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            return parts.computeIfAbsent(renderType, type -> new Part());
        }

        IconMesh build(BakedModel model) {
            List<RenderType> renderTypes = new ArrayList<>();
            List<float[]> floats = new ArrayList<>();
            List<int[]> ints = new ArrayList<>();
            for (Map.Entry<RenderType, Part> entry : parts.entrySet()) {
                Part part = entry.getValue();
                int vertices = part.vertices;
                if (entry.getKey().mode() == VertexFormat.Mode.QUADS && vertices % 4 == 0) {
                    vertices = removeEdgeOnQuads(part.floats, part.ints, vertices);
                }
                if (vertices > 0) {
                    renderTypes.add(entry.getKey());
                    floats.add(Arrays.copyOf(part.floats, vertices * FLOATS));
                    ints.add(Arrays.copyOf(part.ints, vertices * INTS));
                }
            }
            return new IconMesh(model, renderTypes.toArray(RenderType[]::new), floats.toArray(float[][]::new), ints.toArray(int[][]::new));
        }

    }

    static final class Part implements VertexConsumer {

        private float[] floats = new float[FLOATS * 16];
        private int[] ints = new int[INTS * 16];
        private int vertices;
        private int f = -FLOATS;
        private int i = -INTS;

        float[] getFloats() {
            return floats;
        }

        int[] getInts() {
            return ints;
        }

        int getVertices() {
            return vertices;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if ((vertices + 1) * FLOATS > floats.length) {
                floats = Arrays.copyOf(floats, floats.length * 2);
                ints = Arrays.copyOf(ints, ints.length * 2);
            }
            vertices++;
            f += FLOATS;
            i += INTS;
            floats[f] = x;
            floats[f + 1] = y;
            floats[f + 2] = z;
            floats[f + 3] = 0;
            floats[f + 4] = 0;
            floats[f + 5] = 0;
            floats[f + 6] = 0;
            floats[f + 7] = 1;
            ints[i] = -1;
            ints[i + 1] = OverlayTexture.NO_OVERLAY;
            ints[i + 2] = 0;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            ints[i] = FastColor.ARGB32.color(alpha, red, green, blue);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            floats[f + 3] = u;
            floats[f + 4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            ints[i + 1] = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            ints[i + 2] = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            floats[f + 5] = normalX;
            floats[f + 6] = normalY;
            floats[f + 7] = normalZ;
            return this;
        }

    }

}
