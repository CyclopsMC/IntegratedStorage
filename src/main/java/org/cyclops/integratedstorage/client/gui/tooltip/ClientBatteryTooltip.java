package org.cyclops.integratedstorage.client.gui.tooltip;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.item.BatteryTooltip;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Renders the largest entries of a battery item in a grid of bundle slots, with their quantities.
 * @author rubensworks
 */
public class ClientBatteryTooltip implements ClientTooltipComponent {

    private static final Identifier BACKGROUND_SPRITE = Identifier.withDefaultNamespace("container/bundle/background");
    private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/bundle/slot");
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_SPRITE_HEIGHT = 20;
    private static final int MARGIN_Y = 4;

    private final BatteryTooltip tooltip;

    public ClientBatteryTooltip(BatteryTooltip tooltip) {
        this.tooltip = tooltip;
    }

    @Override
    public int getHeight(Font font) {
        return getBackgroundHeight() + MARGIN_Y;
    }

    @Override
    public int getWidth(Font font) {
        return getBackgroundWidth();
    }

    protected int getBackgroundWidth() {
        return tooltip.getColumns() * SLOT_SIZE + 2;
    }

    protected int getBackgroundHeight() {
        return tooltip.getRows() * SLOT_SIZE + 2;
    }

    @Override
    public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor guiGraphics) {
        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND_SPRITE, x, y, getBackgroundWidth(), getBackgroundHeight());
        IBatteryTypeClient<?> client = getBatteryTypeClient();
        List<? extends ContentSummary.Entry<?>> entries = tooltip.summary().top().entries();
        int shown = tooltip.getShownEntries();
        int columns = tooltip.getColumns();
        for (int cell = 0; cell < columns * tooltip.getRows(); cell++) {
            int slotX = x + 1 + (cell % columns) * SLOT_SIZE;
            int slotY = y + 1 + (cell / columns) * SLOT_SIZE;
            // Without the transparent rows below the slot sprite, so that rows are spaced like columns
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, SLOT_SIZE, SLOT_SPRITE_HEIGHT, 0, 0, slotX, slotY, SLOT_SIZE, SLOT_SIZE);
            if (cell < shown) {
                if (client != null) {
                    renderEntry(guiGraphics, client, entries.get(cell), slotX + 1, slotY + 1);
                }
            } else if (cell == shown && tooltip.getHiddenTypes() > 0) {
                // Like the battery screen, the last cell counts the types that are not shown
                String text = BatteryTooltip.getHiddenTypesText(tooltip.getHiddenTypes());
                guiGraphics.text(font, text, slotX + 9 - font.width(text) / 2, slotY + 5, 0xFFFFFFFF, true);
            }
        }
    }

    @Nullable
    protected IBatteryTypeClient<?> getBatteryTypeClient() {
        return IntegratedStorage._instance.getRegistryManager().getRegistry(IBatteryTypeClientRegistry.class)
                .getClient(tooltip.batteryType());
    }

    // Entries of a summary belong to the battery type of the tooltip
    @SuppressWarnings("unchecked")
    protected <T> void renderEntry(GuiGraphicsExtractor guiGraphics, IBatteryTypeClient<T> client, ContentSummary.Entry<?> entry, int x, int y) {
        String quantity = tooltip.infinite() ? null : IModHelpers.get().getGuiHelpers().quantityToScaledString(entry.quantity());
        client.renderPrototype(guiGraphics, (T) entry.prototype(), x, y, quantity);
    }

}
