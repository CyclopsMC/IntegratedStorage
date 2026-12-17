package org.cyclops.integratedstorage.client.render.blockentity;

import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.cyclops.integratedstorage.core.store.TestIngredients.assertThrows;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * @author rubensworks
 */
public class TestBatteryWindow {

    private static final float DELTA = 0.0001F;

    private static BufferedImage texture(String name) throws IOException {
        try (InputStream stream = TestBatteryWindow.class.getResourceAsStream("/assets/integratedstorage/textures/block/" + name + ".png")) {
            assertNotNull(name, stream);
            return ImageIO.read(stream);
        }
    }

    private static boolean contains(BatteryWindow window, int x, int y) {
        return window.spans().stream().anyMatch(span -> y >= span.top() && y < span.bottom() && x >= span.left() && x < span.right());
    }

    @Test
    public void testSpanBounds() {
        BatteryWindow.Span span = new BatteryWindow.Span(2, 14, 4, 12);
        assertEquals(0.25F, span.getMinX(), DELTA);
        assertEquals(0.75F, span.getMaxX(), DELTA);
        assertEquals(0.125F, span.getMinY(), DELTA);
        assertEquals(0.875F, span.getMaxY(), DELTA);
    }

    @Test
    public void testInvalidSpans() {
        assertThrows(IllegalArgumentException.class, () -> new BatteryWindow.Span(3, 3, 4, 12));
        assertThrows(IllegalArgumentException.class, () -> new BatteryWindow.Span(3, 17, 4, 12));
        assertThrows(IllegalArgumentException.class, () -> new BatteryWindow.Span(3, 10, 12, 4));
        assertThrows(IllegalArgumentException.class, () -> new BatteryWindow.Span(-1, 10, 4, 12));
        assertThrows(IllegalArgumentException.class, () -> new BatteryWindow(List.of()));
    }

    @Test
    public void testWindowBounds() {
        BatteryWindow window = new BatteryWindow(List.of(new BatteryWindow.Span(2, 3, 6, 10), new BatteryWindow.Span(3, 14, 4, 12)));
        assertEquals(0.125F, window.getMinY(), DELTA);
        assertEquals(0.875F, window.getMaxY(), DELTA);
        assertEquals(0.25F, window.getMinX(), DELTA);
        assertEquals(0.75F, window.getMaxX(), DELTA);
    }

    @Test
    public void testFluidWindowMatchesTextures() throws IOException {
        BatteryWindow window = RenderBlockEntityFluidBattery.WINDOW;
        BufferedImage normal = texture("fluid_battery_side");
        BufferedImage creative = texture("fluid_battery_side_creative");
        BufferedImage glass = texture("fluid_battery_glass");
        for (int y = 0; y < BatteryWindow.TEXTURE_SIZE; y++) {
            for (int x = 0; x < BatteryWindow.TEXTURE_SIZE; x++) {
                boolean inWindow = contains(window, x, y);
                boolean isGlass = (glass.getRGB(x, y) >>> 24) != 0;
                String pixel = x + "," + y;
                if (!inWindow) {
                    // The textures only differ in their window, and the glass only covers the window
                    assertEquals(pixel, normal.getRGB(x, y), creative.getRGB(x, y));
                    assertTrue(pixel, !isGlass);
                } else if (isGlass) {
                    assertEquals(pixel, normal.getRGB(x, y), glass.getRGB(x, y));
                } else {
                    assertNotEquals(pixel, normal.getRGB(x, y), creative.getRGB(x, y));
                }
            }
        }
    }

    @Test
    public void testItemWindowMatchesTextures() throws IOException {
        BatteryWindow window = RenderBlockEntityItemBattery.WINDOW;
        BufferedImage normal = texture("item_battery_side");
        BufferedImage creative = texture("item_battery_side_creative");
        BufferedImage fill = texture("item_battery_fill");
        BufferedImage shade = texture("item_battery_shade");
        for (int y = 0; y < BatteryWindow.TEXTURE_SIZE; y++) {
            for (int x = 0; x < BatteryWindow.TEXTURE_SIZE; x++) {
                String pixel = x + "," + y;
                // The textures differ exactly in their window
                assertEquals(pixel, contains(window, x, y), normal.getRGB(x, y) != creative.getRGB(x, y));
                if (contains(window, x, y)) {
                    assertEquals(pixel, 0xFF, fill.getRGB(x, y) >>> 24);
                } else {
                    assertEquals(pixel, 0, shade.getRGB(x, y) >>> 24);
                }
            }
        }
    }

}
