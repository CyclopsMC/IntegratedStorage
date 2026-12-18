package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.junit.Test;

import java.util.Arrays;

import static org.cyclops.integratedstorage.client.render.blockentity.IconMesh.FLOATS;
import static org.cyclops.integratedstorage.client.render.blockentity.IconMesh.INTS;
import static org.junit.Assert.assertEquals;

/**
 * @author rubensworks
 */
public class TestIconMesh {

    private static final float EPSILON = 1e-5F;

    private static void addQuad(IconMesh.Part part, float[][] corners, int color) {
        for (float[] corner : corners) {
            part.addVertex(corner[0], corner[1], corner[2]);
            part.setColor(color);
        }
    }

    private static IconMesh.Part getPart(int vertices) {
        IconMesh.Part part = new IconMesh.Part();
        for (int i = 0; i < vertices; i++) {
            part.addVertex(i, 0, 0);
        }
        return part;
    }

    @Test
    public void testMaxLight() {
        assertEquals(LightTexture.pack(12, 10), IconMesh.maxLight(LightTexture.pack(5, 10), LightTexture.pack(12, 3)));
        assertEquals(LightTexture.FULL_BRIGHT, IconMesh.maxLight(LightTexture.FULL_BRIGHT, 0));
        assertEquals(0, IconMesh.maxLight(0, 0));
    }

    @Test
    public void testRecordVertex() {
        IconMesh.Part part = new IconMesh.Part();
        part.addVertex(1, 2, 3, 0x80FF0000, 0.25F, 0.75F, OverlayTexture.NO_OVERLAY, LightTexture.pack(4, 9), 0, 1, 0);
        float[] f = part.getFloats();
        int[] in = part.getInts();
        assertEquals(1, part.getVertices());
        assertEquals(1, f[0], EPSILON);
        assertEquals(2, f[1], EPSILON);
        assertEquals(3, f[2], EPSILON);
        assertEquals(0.25F, f[3], EPSILON);
        assertEquals(0.75F, f[4], EPSILON);
        assertEquals(0, f[5], EPSILON);
        assertEquals(1, f[6], EPSILON);
        assertEquals(0, f[7], EPSILON);
        assertEquals(0x80FF0000, in[0]);
        assertEquals(OverlayTexture.NO_OVERLAY, in[1]);
        assertEquals(LightTexture.pack(4, 9), in[2]);
    }

    @Test
    public void testRecordManyVertices() {
        IconMesh.Part part = getPart(100);
        assertEquals(100, part.getVertices());
        assertEquals(99, part.getFloats()[99 * FLOATS], EPSILON);
    }

    @Test
    public void testRemoveEdgeOnQuads() {
        IconMesh.Part part = new IconMesh.Part();
        // Facing the icon, counter-clockwise
        addQuad(part, new float[][]{{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}}, 1);
        // The side of a generated item model
        addQuad(part, new float[][]{{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}}, 2);
        // Facing away from the icon
        addQuad(part, new float[][]{{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}}, 3);
        // Slightly tilted
        addQuad(part, new float[][]{{0, 0, 0}, {0.01F, 0, 1}, {0.01F, 1, 1}, {0, 1, 0}}, 4);

        int kept = IconMesh.removeEdgeOnQuads(part.getFloats(), part.getInts(), part.getVertices());

        assertEquals(12, kept);
        int[] colors = new int[kept / 4];
        for (int quad = 0; quad < colors.length; quad++) {
            colors[quad] = part.getInts()[quad * 4 * INTS];
        }
        assertEquals("[1, 3, 4]", Arrays.toString(colors));
        assertEquals(0.01F, part.getFloats()[8 * FLOATS + FLOATS], EPSILON);
    }

    @Test
    public void testRender() {
        IconMesh.Part recorded = new IconMesh.Part();
        recorded.addVertex(0.5F, -0.5F, 0.25F, 0xFF00FF00, 0.1F, 0.2F, OverlayTexture.NO_OVERLAY, LightTexture.pack(15, 0), 0, 0, 1);
        IconMesh mesh = new IconMesh(null, new RenderType[]{null},
                new float[][]{Arrays.copyOf(recorded.getFloats(), FLOATS)}, new int[][]{Arrays.copyOf(recorded.getInts(), INTS)});
        IconMesh.Part rendered = new IconMesh.Part();

        mesh.render(renderType -> rendered, new Matrix4f().translate(1, 2, 3).scale(2), new Matrix3f().rotateY((float) Math.PI / 2),
                LightTexture.pack(3, 12));

        float[] f = rendered.getFloats();
        int[] in = rendered.getInts();
        assertEquals(1, rendered.getVertices());
        assertEquals(2, f[0], EPSILON);
        assertEquals(1, f[1], EPSILON);
        assertEquals(3.5F, f[2], EPSILON);
        assertEquals(0.1F, f[3], EPSILON);
        assertEquals(0.2F, f[4], EPSILON);
        // The normal is rotated, but not scaled
        assertEquals(1, f[5], EPSILON);
        assertEquals(0, f[6], EPSILON);
        assertEquals(0, f[7], EPSILON);
        assertEquals(0xFF00FF00, in[0]);
        assertEquals(OverlayTexture.NO_OVERLAY, in[1]);
        // Baked light is kept where it is brighter
        assertEquals(LightTexture.pack(15, 12), in[2]);
    }

}
