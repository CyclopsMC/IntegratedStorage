package org.cyclops.integratedstorage.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

/**
 * The image tooltip of a battery item, which shows its largest entries in a grid like bundles do.
 * @param batteryType The type of the battery.
 * @param summary The summary of its contents.
 * @param infinite If the quantities are infinite, so that they are not shown.
 * @author rubensworks
 */
public record BatteryTooltip(IBatteryType<?, ?> batteryType, ContentSummary summary, boolean infinite) implements TooltipComponent {

    public static final int MAX_CELLS = ContentSummary.MAX_TOP_ENTRIES;
    // Larger counts do not fit in the 16 pixels of a cell
    public static final int MAX_SHOWN_HIDDEN_TYPES = 9;

    /**
     * @return The number of entries that are shown.
     */
    public int getShownEntries() {
        return summary.getShownEntries(MAX_CELLS);
    }

    /**
     * @return The number of types that are not shown.
     */
    public int getHiddenTypes() {
        return Math.max(0, summary.typeCount() - getShownEntries());
    }

    /**
     * @return The number of cells, where the last one counts the hidden types if there are any.
     */
    public int getCells() {
        return getShownEntries() + (getHiddenTypes() > 0 ? 1 : 0);
    }

    /**
     * @return The number of columns of the grid, which is as square as possible.
     */
    public int getColumns() {
        return Math.max(1, (int) Math.ceil(Math.sqrt(getCells())));
    }

    /**
     * @return The number of rows of the grid.
     */
    public int getRows() {
        return Math.max(1, (getCells() + getColumns() - 1) / getColumns());
    }

    /**
     * @param hiddenTypes A positive number of types that are not shown.
     * @return The text that counts the hidden types, which fits in one cell.
     */
    public static String getHiddenTypesText(int hiddenTypes) {
        return hiddenTypes > MAX_SHOWN_HIDDEN_TYPES ? MAX_SHOWN_HIDDEN_TYPES + "+" : "+" + hiddenTypes;
    }

}
