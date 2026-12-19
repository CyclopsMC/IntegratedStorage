package org.cyclops.integratedstorage.client.gui.container;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.RegistryEntries;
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

    private final DisplayErrorsComponent displayErrors = new DisplayErrorsComponent();

    public ContainerScreenIngredientBattery(ContainerIngredientBattery container, Inventory inventory, Component title) {
        super(container, inventory, title);
        this.inventoryLabelX = ContainerIngredientBattery.INVENTORY_X;
        this.inventoryLabelY = ContainerIngredientBattery.INVENTORY_Y - 11;
    }

    @Override
    protected ResourceLocation constructGuiTexture() {
        return ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/gui/battery.png");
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
                    getMenu().getLockedValueId(), "gui.integratedstorage.battery.locked", ICON_LOCK_U));
            addRenderableWidget(new ToggleButton(leftPos + 168 - TOGGLE_SIZE, y,
                    getMenu().getVoidOverflowValueId(), "gui.integratedstorage.battery.void_overflow", ICON_VOID_U));
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, partialTicks, mouseX, mouseY);
        renderEntries(guiGraphics, mouseX, mouseY);
        renderFilterSlot(guiGraphics);
    }

    protected void renderFilterSlot(GuiGraphics guiGraphics) {
        Slot slot = getMenu().getFilterSlot();
        if (slot.isActive()) {
            renderSlotFrame(guiGraphics, slot);
            // The slot has no label, so a faded variable shows what it is for
            if (!slot.hasItem()) {
                guiGraphics.renderFakeItem(new ItemStack(RegistryEntries.ITEM_VARIABLE.get()), leftPos + slot.x, topPos + slot.y);
                guiGraphics.fill(RenderType.guiGhostRecipeOverlay(), leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, COLOR_GHOST);
            }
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
    protected void renderStrip(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.blit(getGuiTexture(), x, y, SLOT_SPRITE_U, SLOT_SPRITE_V, 1, 18);
        for (int dx = 1; dx < STRIP_WIDTH - 1; dx += 16) {
            guiGraphics.blit(getGuiTexture(), x + dx, y, SLOT_SPRITE_U + 1, SLOT_SPRITE_V, Math.min(16, STRIP_WIDTH - 1 - dx), 18);
        }
        guiGraphics.blit(getGuiTexture(), x + STRIP_WIDTH - 1, y, SLOT_SPRITE_U + 17, SLOT_SPRITE_V, 1, 18);
    }

    // The largest entries of the contents, which can not be interacted with
    protected void renderEntries(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        renderStrip(guiGraphics, leftPos + STRIP_X, topPos + getStripY());
        ContentSummary summary = getMenu().getContentSummary();
        List<? extends ContentSummary.Entry<?>> entries = summary.top().entries();
        int shown = summary.getShownEntries(STRIP_CELLS);
        IBatteryTypeClient<?> client = getBatteryTypeClient();
        int y = topPos + getStripY() + 1;
        for (int i = 0; i < shown; i++) {
            int x = leftPos + getCellX(i);
            if (client != null) {
                renderEntry(guiGraphics, client, entries.get(i), x, y);
            }
            if (isHoveringCell(i, mouseX, mouseY)) {
                AbstractContainerScreen.renderSlotHighlight(guiGraphics, x, y, 0);
            }
        }
        // Like bundles, the last cell counts the types that are not shown
        if (summary.typeCount() > shown && shown < STRIP_CELLS) {
            int hidden = summary.typeCount() - shown;
            String text = BatteryTooltip.getHiddenTypesText(hidden);
            int x = leftPos + getCellX(STRIP_CELLS - 1);
            guiGraphics.drawString(font, text, x + 8 - font.width(text) / 2, y + 4, 0xFFFFFF, true);
            if (isHoveringCell(STRIP_CELLS - 1, mouseX, mouseY)) {
                AbstractContainerScreen.renderSlotHighlight(guiGraphics, x, y, 0);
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
    protected <T> void renderEntry(GuiGraphics guiGraphics, IBatteryTypeClient<T> client, ContentSummary.Entry<?> entry, int x, int y) {
        String quantity = isInfinite() ? null : IModHelpersNeoForge.get().getGuiHelpers().quantityToScaledString(entry.quantity());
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
            return List.of(Component.translatable("gui.integratedstorage.battery.more_types",
                    String.format("%,d", summary.typeCount() - shown)));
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
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        List<Component> cellTooltip = getHoveredCellTooltip(mouseX, mouseY);
        if (cellTooltip != null && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderComponentTooltip(font, cellTooltip, mouseX, mouseY);
            return;
        }
        super.renderTooltip(guiGraphics, mouseX, mouseY);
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
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        super.renderLabels(guiGraphics, mouseX, mouseY);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.types", getMenu().getTypeCount()), 8, getTypesY(), COLOR_TEXT, false);
        Slot filterSlot = getMenu().getFilterSlot();
        if (filterSlot.isActive()) {
            displayErrors.drawForeground(guiGraphics.pose(), getMenu().getFilterErrors(), STATUS_ERROR_X, filterSlot.y + 1, mouseX, mouseY, this, leftPos, topPos);
        }
    }

    /**
     * Toggles a boolean setting of the battery right away, it is raised when off and pressed when on.
     */
    protected class ToggleButton extends AbstractButton {

        private final int valueId;
        private final String translationKey;
        private final int iconU;
        @Nullable
        private Boolean tooltipState;

        public ToggleButton(int x, int y, int valueId, String translationKey, int iconU) {
            super(x, y, TOGGLE_SIZE, TOGGLE_SIZE, Component.translatable(translationKey));
            this.valueId = valueId;
            this.translationKey = translationKey;
            this.iconU = iconU;
        }

        public boolean isOn() {
            return ValueNotifierHelpers.getValueBoolean(getMenu(), valueId);
        }

        @Override
        public void onPress() {
            ValueNotifierHelpers.setValue(getMenu(), valueId, !isOn());
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            boolean on = isOn();
            if (!Boolean.valueOf(on).equals(tooltipState)) {
                tooltipState = on;
                setTooltip(Tooltip.create(Component.translatable(translationKey).append(": ")
                        .append(Component.translatable(on ? "options.on" : "options.off"))
                        .append("\n").append(Component.translatable(translationKey + ".info").withStyle(ChatFormatting.GRAY))));
            }
            guiGraphics.blit(getGuiTexture(), getX(), getY(), TOGGLE_U + (on ? TOGGLE_SIZE : 0), TOGGLE_V, TOGGLE_SIZE, TOGGLE_SIZE);
            guiGraphics.blit(getGuiTexture(), getX() + 2, getY() + 2, iconU + (on ? ICON_SIZE : 0), TOGGLE_V, ICON_SIZE, ICON_SIZE);
            // Focus stays after clicking, so only hovering is shown
            if (isHovered()) {
                guiGraphics.renderOutline(getX(), getY(), TOGGLE_SIZE, TOGGLE_SIZE, 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }

}
