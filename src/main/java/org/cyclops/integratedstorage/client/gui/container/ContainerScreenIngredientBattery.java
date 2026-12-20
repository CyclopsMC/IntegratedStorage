package org.cyclops.integratedstorage.client.gui.container;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.core.client.gui.container.ContainerScreenBatteryBase;
import org.cyclops.integrateddynamics.core.client.gui.container.DisplayErrorsComponent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.item.BatteryTooltip;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Gui for the network settings and a summary of the contents of a battery.
 * @author rubensworks
 */
public class ContainerScreenIngredientBattery extends ContainerScreenBatteryBase<ContainerIngredientBattery> {

    private static final int STRIP_X = 7;
    private static final int STRIP_Y = 80;
    private static final int STRIP_Y_NO_ABSORB = 57;
    private static final int STRIP_CELLS = 9;
    private static final int STRIP_WIDTH = STRIP_CELLS * 18;
    private static final int FIELD_PRIORITY_Y = 103;
    private static final int FIELD_CHANNEL_Y = 122;
    private static final int STATUS_ERROR_X = 136;
    private static final int STATUS_OK_X = 135;
    private static final int TOGGLE_SIZE = 12;
    private static final int TOGGLE_U = 176;
    private static final int TOGGLE_V = 18;
    private static final int ICON_LOCK_U = 200;
    private static final int ICON_VOID_U = 216;
    private static final int ICON_SIZE = 8;
    private static final Identifier SLOT_HIGHLIGHT_BACK_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier SLOT_HIGHLIGHT_FRONT_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private final DisplayErrorsComponent displayErrors = new DisplayErrorsComponent();

    public ContainerScreenIngredientBattery(ContainerIngredientBattery container, Inventory inventory, Component title) {
        super(container, inventory, title);
        this.inventoryLabelX = ContainerIngredientBattery.INVENTORY_X;
        this.inventoryLabelY = ContainerIngredientBattery.INVENTORY_Y - 11;
    }

    @Override
    protected Identifier constructGuiTexture() {
        return Identifier.fromNamespaceAndPath(Reference.MOD_ID, "textures/gui/battery.png");
    }

    @Override
    protected int getBaseXSize() {
        return 176;
    }

    @Override
    protected int getBaseYSize() {
        return 234;
    }

    @Override
    protected int getFieldPriorityY() {
        return FIELD_PRIORITY_Y;
    }

    @Override
    protected int getFieldChannelY() {
        return FIELD_CHANNEL_Y;
    }

    @Override
    protected Component formatQuantity(long quantity) {
        return getMenu().getBatteryType().formatQuantity(quantity);
    }

    @Override
    public void init() {
        super.init();
        // Creative batteries only accept the types they provide, and nothing overflows
        if (!getMenu().isCreative()) {
            // Right aligned on the row of the type count
            int y = topPos + getTypesY() - 3;
            addRenderableWidget(new ToggleButton(leftPos + 166 - 2 * TOGGLE_SIZE, y,
                    getMenu().getLockedValueId(), getMenu().getBatteryType().getTranslationKey("gui.integratedstorage.battery.locked"),
                    "gui.integratedstorage.battery.locked.info", ICON_LOCK_U));
            addRenderableWidget(new ToggleButton(leftPos + 168 - TOGGLE_SIZE, y,
                    getMenu().getVoidOverflowValueId(), "gui.integratedstorage.battery.void_overflow",
                    "gui.integratedstorage.battery.void_overflow.info", ICON_VOID_U));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(guiGraphics, mouseX, mouseY, partialTicks);
        renderEntries(guiGraphics, mouseX, mouseY);
        renderFilterSlot(guiGraphics);
    }

    protected void renderFilterSlot(GuiGraphicsExtractor guiGraphics) {
        Slot slot = getMenu().getFilterSlot();
        if (slot.isActive()) {
            renderSlotFrame(guiGraphics, slot);
            displayErrors.drawBackground(guiGraphics, getMenu().getFilterErrors(), STATUS_ERROR_X, slot.y + 1, STATUS_OK_X, slot.y + 2, this, leftPos, topPos, slot.hasItem());
        }
    }

    protected int getStripY() {
        return getMenu().getAbsorbSlot().isActive() ? STRIP_Y : STRIP_Y_NO_ABSORB;
    }

    // The type count is the heading of the strip
    protected int getTypesY() {
        return getStripY() - 12;
    }

    protected int getCellX(int cell) {
        return STRIP_X + 1 + cell * 18;
    }

    protected boolean isHoveringCell(int cell, int mouseX, int mouseY) {
        return isHovering(getCellX(cell), getStripY() + 1, 16, 16, mouseX, mouseY);
    }

    // The slot sprite is stretched into one panel, so that the entries are not mistaken for slots
    protected void renderStrip(GuiGraphicsExtractor guiGraphics, int x, int y) {
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, getGuiTexture(), x, y, SLOT_SPRITE_U, SLOT_SPRITE_V, 1, 18, 256, 256);
        for (int dx = 1; dx < STRIP_WIDTH - 1; dx += 16) {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, getGuiTexture(), x + dx, y, SLOT_SPRITE_U + 1, SLOT_SPRITE_V,
                    Math.min(16, STRIP_WIDTH - 1 - dx), 18, 256, 256);
        }
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, getGuiTexture(), x + STRIP_WIDTH - 1, y, SLOT_SPRITE_U + 17, SLOT_SPRITE_V, 1, 18, 256, 256);
    }

    // Like hovered slots, the back is drawn behind the contents of the cell, and the front in front of them
    protected void renderCellHighlight(GuiGraphicsExtractor guiGraphics, int x, int y, boolean front) {
        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, front ? SLOT_HIGHLIGHT_FRONT_SPRITE : SLOT_HIGHLIGHT_BACK_SPRITE, x - 4, y - 4, 24, 24);
    }

    // The largest entries of the contents, which can not be interacted with
    protected void renderEntries(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        renderStrip(guiGraphics, leftPos + STRIP_X, topPos + getStripY());
        ContentSummary summary = getMenu().getContentSummary();
        List<? extends ContentSummary.Entry<?>> entries = summary.top().entries();
        int shown = summary.getShownEntries(STRIP_CELLS);
        IBatteryTypeClient<?> client = getBatteryTypeClient();
        int y = topPos + getStripY() + 1;
        for (int i = 0; i < shown; i++) {
            int x = leftPos + getCellX(i);
            boolean hovering = isHoveringCell(i, mouseX, mouseY);
            if (hovering) {
                renderCellHighlight(guiGraphics, x, y, false);
            }
            if (client != null) {
                renderEntry(guiGraphics, client, entries.get(i), x, y);
            }
            if (hovering) {
                renderCellHighlight(guiGraphics, x, y, true);
            }
        }
        // Like bundles, the last cell counts the types that are not shown
        if (summary.typeCount() > shown && shown < STRIP_CELLS) {
            int hidden = summary.typeCount() - shown;
            String text = BatteryTooltip.getHiddenTypesText(hidden);
            int x = leftPos + getCellX(STRIP_CELLS - 1);
            boolean hovering = isHoveringCell(STRIP_CELLS - 1, mouseX, mouseY);
            if (hovering) {
                renderCellHighlight(guiGraphics, x, y, false);
            }
            guiGraphics.text(font, text, x + 8 - font.width(text) / 2, y + 4, 0xFFFFFFFF, true);
            if (hovering) {
                renderCellHighlight(guiGraphics, x, y, true);
            }
        }
    }

    @Nullable
    protected IBatteryTypeClient<?> getBatteryTypeClient() {
        return IntegratedStorage._instance.getRegistryManager().getRegistry(IBatteryTypeClientRegistry.class)
                .getClient(getMenu().getBatteryType());
    }

    // Entries of a summary belong to the battery type of the menu
    @SuppressWarnings("unchecked")
    protected <T> void renderEntry(GuiGraphicsExtractor guiGraphics, IBatteryTypeClient<T> client, ContentSummary.Entry<?> entry, int x, int y) {
        String quantity = isInfinite() ? null : IModHelpers.get().getGuiHelpers().quantityToScaledString(entry.quantity());
        client.renderPrototype(guiGraphics, (T) entry.prototype(), x, y, quantity);
    }

    @Nullable
    protected List<Component> getHoveredCellTooltip(int mouseX, int mouseY) {
        ContentSummary summary = getMenu().getContentSummary();
        int shown = summary.getShownEntries(STRIP_CELLS);
        for (int i = 0; i < shown; i++) {
            if (isHoveringCell(i, mouseX, mouseY)) {
                return getEntryTooltip(summary.top().entries().get(i));
            }
        }
        if (summary.typeCount() > shown && shown < STRIP_CELLS && isHoveringCell(STRIP_CELLS - 1, mouseX, mouseY)) {
            return List.of(Component.translatable(getMenu().getBatteryType().getTranslationKey("gui.integratedstorage.battery.more_types"),
                    String.format(Locale.ROOT, "%,d", summary.typeCount() - shown)));
        }
        return null;
    }

    protected List<Component> getEntryTooltip(ContentSummary.Entry<?> entry) {
        IBatteryTypeClient<?> client = getBatteryTypeClient();
        Component name = client != null ? getName(client, entry) : Component.literal(String.valueOf(entry.prototype()));
        Component quantity = isInfinite() ? Component.translatable("gui.integrateddynamics.battery.infinite")
                : getMenu().getBatteryType().formatQuantity(entry.quantity());
        return List.of(name, quantity.copy().withStyle(ChatFormatting.GRAY));
    }

    @SuppressWarnings("unchecked")
    protected <T> Component getName(IBatteryTypeClient<T> client, ContentSummary.Entry<?> entry) {
        return client.getName((T) entry.prototype());
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        List<Component> cellTooltip = getHoveredCellTooltip(mouseX, mouseY);
        if (cellTooltip != null && getMenu().getCarried().isEmpty()) {
            guiGraphics.setComponentTooltipForNextFrame(font, cellTooltip, mouseX, mouseY);
            return;
        }
        super.extractTooltip(guiGraphics, mouseX, mouseY);
    }

    @Nullable
    @Override
    protected Component getEmptySlotInfo() {
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot == getMenu().getFilterSlot()) {
            return Component.translatable("gui.integratedstorage.battery.filter.info");
        }
        return super.getEmptySlotInfo();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
        super.extractLabels(guiGraphics, mouseX, mouseY);
        guiGraphics.text(font, Component.translatable(getMenu().getBatteryType().getTranslationKey("gui.integratedstorage.battery.types"),
                String.format(Locale.ROOT, "%,d", getMenu().getTypeCount())), 8, getTypesY(), COLOR_TEXT, false);
        Slot filterSlot = getMenu().getFilterSlot();
        if (filterSlot.isActive()) {
            displayErrors.drawForeground(guiGraphics, getMenu().getFilterErrors(), STATUS_ERROR_X, filterSlot.y + 1, mouseX, mouseY, this, leftPos, topPos);
        }
    }

    /**
     * Toggles a boolean setting of the battery right away, it is raised when off and pressed when on.
     */
    protected class ToggleButton extends AbstractButton {

        private final int valueId;
        private final String translationKey;
        private final String infoTranslationKey;
        private final int iconU;
        @Nullable
        private Boolean tooltipState;

        public ToggleButton(int x, int y, int valueId, String translationKey, String infoTranslationKey, int iconU) {
            super(x, y, TOGGLE_SIZE, TOGGLE_SIZE, Component.translatable(translationKey));
            this.valueId = valueId;
            this.translationKey = translationKey;
            this.infoTranslationKey = infoTranslationKey;
            this.iconU = iconU;
        }

        public boolean isOn() {
            return ValueNotifierHelpers.getValueBoolean(getMenu(), valueId);
        }

        @Override
        public void onPress(InputWithModifiers input) {
            ValueNotifierHelpers.setValue(getMenu(), valueId, !isOn());
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
            boolean on = isOn();
            if (!Boolean.valueOf(on).equals(tooltipState)) {
                tooltipState = on;
                setTooltip(Tooltip.create(Component.translatable(translationKey).append(": ")
                        .append(Component.translatable(on ? "options.on" : "options.off"))
                        .append("\n").append(Component.translatable(infoTranslationKey).withStyle(ChatFormatting.GRAY))));
            }
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, getGuiTexture(), getX(), getY(), TOGGLE_U + (on ? TOGGLE_SIZE : 0), TOGGLE_V,
                    TOGGLE_SIZE, TOGGLE_SIZE, 256, 256);
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, getGuiTexture(), getX() + 2, getY() + 2, iconU + (on ? ICON_SIZE : 0), TOGGLE_V,
                    ICON_SIZE, ICON_SIZE, 256, 256);
            // Focus stays after clicking, so only hovering is shown
            if (isHovered()) {
                guiGraphics.outline(getX(), getY(), TOGGLE_SIZE, TOGGLE_SIZE, 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }

}
