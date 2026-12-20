package org.cyclops.integratedstorage.item;

import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author rubensworks
 */
public class TestBatteryTooltip {

    private static BatteryTooltip tooltip(int typeCount) {
        List<ContentSummary.Entry<String>> entries = IntStream.range(0, Math.min(typeCount, ContentSummary.MAX_TOP_ENTRIES))
                .mapToObj(i -> new ContentSummary.Entry<>("type" + i, 100 - i))
                .toList();
        return new BatteryTooltip(null, new ContentSummary(1000, typeCount, new ContentSummary.Top<>(null, entries)), false);
    }

    private static String grid(int typeCount) {
        BatteryTooltip tooltip = tooltip(typeCount);
        return tooltip.getShownEntries() + "+" + tooltip.getHiddenTypes() + " in " + tooltip.getColumns() + "x" + tooltip.getRows();
    }

    @Test
    public void testGrid() {
        assertEquals("1+0 in 1x1", grid(1));
        assertEquals("2+0 in 2x1", grid(2));
        assertEquals("3+0 in 2x2", grid(3));
        assertEquals("4+0 in 2x2", grid(4));
        assertEquals("5+0 in 3x2", grid(5));
        assertEquals("6+0 in 3x2", grid(6));
        assertEquals("7+0 in 3x3", grid(7));
        assertEquals("9+0 in 3x3", grid(9));
    }

    @Test
    public void testGridWithHiddenTypes() {
        // The last cell counts the hidden types
        assertEquals("8+2 in 3x3", grid(10));
        assertEquals("8+992 in 3x3", grid(1000));
        assertEquals(9, tooltip(10).getCells());
    }

    @Test
    public void testHiddenTypesText() {
        assertEquals("+1", BatteryTooltip.getHiddenTypesText(1));
        assertEquals("+9", BatteryTooltip.getHiddenTypesText(9));
        assertEquals("9+", BatteryTooltip.getHiddenTypesText(10));
        assertEquals("9+", BatteryTooltip.getHiddenTypesText(Integer.MAX_VALUE));
        // Two characters of the default font fit in a cell
        for (int hidden = 1; hidden <= 1000; hidden++) {
            assertTrue(BatteryTooltip.getHiddenTypesText(hidden).length() <= 2);
        }
    }

}
