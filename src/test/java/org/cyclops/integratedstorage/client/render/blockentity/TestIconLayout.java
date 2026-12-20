package org.cyclops.integratedstorage.client.render.blockentity;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author rubensworks
 */
public class TestIconLayout {

    private static final float DELTA = 0.0001F;

    private static void assertIcon(IconLayout.Icon icon, int index, float x, float y, float size) {
        assertEquals(index, icon.index());
        assertEquals(x, icon.x(), DELTA);
        assertEquals(y, icon.y(), DELTA);
        assertEquals(size, icon.size(), DELTA);
    }

    @Test
    public void testEmpty() {
        assertEquals(List.of(), IconLayout.layout(new long[0], 0, 0, 0, 8, 10, 2));
        assertEquals(List.of(), IconLayout.layout(new long[]{0, 0}, 2, 0, 0, 8, 10, 2));
    }

    @Test
    public void testSingle() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{5}, 1, 4, 3, 8, 10, 2);
        assertEquals(1, icons.size());
        assertIcon(icons.getFirst(), 0, 4, 4, 8);
    }

    @Test
    public void testCount() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{5, 5}, 1, 0, 0, 8, 8, 2);
        assertEquals(1, icons.size());
        assertIcon(icons.getFirst(), 0, 0, 0, 8);
    }

    @Test
    public void testTwoEqualStacked() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{3, 3}, 2, 0, 0, 8, 10, 2);
        assertEquals(2, icons.size());
        assertIcon(icons.get(0), 0, 1.5F, 0, 5);
        assertIcon(icons.get(1), 1, 1.5F, 5, 5);
    }

    @Test
    public void testTwoEqualSideBySide() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{3, 3}, 2, 0, 0, 8, 4, 2);
        assertEquals(2, icons.size());
        assertIcon(icons.get(0), 0, 0, 0, 4);
        assertIcon(icons.get(1), 1, 4, 0, 4);
    }

    @Test
    public void testFourEqualInGrid() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{7, 7, 7, 7}, 4, 0, 0, 8, 8, 2);
        assertEquals(4, icons.size());
        for (IconLayout.Icon icon : icons) {
            assertEquals(4, icon.size(), DELTA);
        }
        // The first entries are at the bottom left
        assertIcon(icons.get(0), 0, 0, 0, 4);
    }

    @Test
    public void testLargestFirst() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{75, 25}, 2, 0, 0, 8, 8, 1);
        assertEquals(2, icons.size());
        assertTrue(icons.get(0).size() > icons.get(1).size());
        assertEquals(0, icons.get(0).y(), 1);
    }

    @Test
    public void testSmallIconsLeftOut() {
        List<IconLayout.Icon> icons = IconLayout.layout(new long[]{1000, 1}, 2, 0, 0, 8, 8, 2);
        assertEquals(1, icons.size());
        assertEquals(0, icons.getFirst().index());
    }

    @Test
    public void testIconsInBoundsWithoutOverlap() {
        Random random = new Random(93);
        for (int run = 0; run < 1000; run++) {
            int count = 1 + random.nextInt(4);
            long[] quantities = random.longs(count, 1, 10000).boxed().sorted((a, b) -> Long.compare(b, a)).mapToLong(Long::longValue).toArray();
            float width = 1 + random.nextFloat() * 10;
            float height = 1 + random.nextFloat() * 10;
            List<IconLayout.Icon> icons = IconLayout.layout(quantities, count, 2, 3, width, height, 0.5F);
            for (int i = 0; i < icons.size(); i++) {
                IconLayout.Icon a = icons.get(i);
                assertTrue(a.size() >= 0.5F - DELTA);
                assertTrue(a.x() >= 2 - DELTA && a.x() + a.size() <= 2 + width + DELTA);
                assertTrue(a.y() >= 3 - DELTA && a.y() + a.size() <= 3 + height + DELTA);
                if (i > 0) {
                    assertTrue(icons.get(i - 1).index() < a.index());
                }
                for (int j = i + 1; j < icons.size(); j++) {
                    IconLayout.Icon b = icons.get(j);
                    boolean apart = a.x() + a.size() <= b.x() + DELTA || b.x() + b.size() <= a.x() + DELTA
                            || a.y() + a.size() <= b.y() + DELTA || b.y() + b.size() <= a.y() + DELTA;
                    assertTrue(apart, "Icons overlap: " + a + " " + b);
                }
            }
        }
    }

}
