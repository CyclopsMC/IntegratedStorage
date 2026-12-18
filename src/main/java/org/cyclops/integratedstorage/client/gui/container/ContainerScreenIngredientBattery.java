package org.cyclops.integratedstorage.client.gui.container;

import net.minecraft.Util;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.client.gui.component.input.WidgetNumberField;
import org.cyclops.cyclopscore.client.gui.container.ContainerScreenExtended;
import org.cyclops.cyclopscore.client.gui.image.Images;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.IntegratedDynamics;
import org.cyclops.integrateddynamics.api.ingredient.IIngredientComponentHandler;
import org.cyclops.integrateddynamics.api.ingredient.IIngredientComponentHandlerRegistry;
import org.cyclops.integrateddynamics.core.client.gui.container.DisplayErrorsComponent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.item.BatteryTooltip;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Gui for the network settings and a summary of the contents of a battery.
 * @author rubensworks
 */
public class ContainerScreenIngredientBattery extends ContainerScreenExtended<ContainerIngredientBattery> {

    private static final int COLOR_TEXT = 0x404040;
    private static final int COLOR_FIELD = 0xFFFFFF;
    private static final int COLOR_FIELD_OVERRIDDEN = 0x808080;
    private static final int COLOR_ERROR = 0xAA0000;
    private static final int COLOR_GHOST = 0xA08B8B8B;
    private static final int COLOR_GAIN = 0x1F8F1F;
    private static final int COLOR_GLOW = 0x33D6F0;
    private static final int COLOR_DUST = 0x7FEFFF;
    private static final int COLOR_FLASH_EDGE = 0xBFF6FF;
    // Fonts draw colors with almost no alpha as opaque
    private static final float MIN_ALPHA = 0.02F;
    private static final int FILL_X = 8;
    private static final int FILL_Y = 19;
    private static final int FILL_WIDTH = 160;
    private static final int FILL_HEIGHT = 10;
    private static final int STRIP_X = 7;
    private static final int STRIP_Y = 81;
    private static final int STRIP_Y_NO_ABSORB = 57;
    private static final int STRIP_CELLS = 9;
    private static final int STRIP_WIDTH = STRIP_CELLS * 18;
    private static final int FILL_TILE_U = 176;
    private static final int FILL_TILE_V = 40;
    private static final int FILL_TILE_WIDTH = 16;
    private static final int FIELD_X = 58;
    private static final int FIELD_WIDTH = 74;
    private static final int FIELD_PRIORITY_Y = 105;
    private static final int FIELD_CHANNEL_Y = 124;
    private static final int FILTER_LABEL_Y = 146;
    private static final int STATUS_ERROR_X = 136;
    private static final int STATUS_OK_X = 135;
    private static final int SLOT_SPRITE_U = 176;
    private static final int SLOT_SPRITE_V = 0;
    private static final int TOGGLE_SIZE = 12;
    private static final int TOGGLE_U = 176;
    private static final int TOGGLE_V = 18;
    private static final int ICON_LOCK_U = 200;
    private static final int ICON_VOID_U = 216;
    private static final int ICON_SIZE = 8;

    private final AbsorbAnimation absorbAnimation = new AbsorbAnimation();
    private final DisplayErrorsComponent displayErrors = new DisplayErrorsComponent();
    private final AbsorbDust absorbDust;
    private WidgetNumberField numberFieldPriority = null;
    private WidgetNumberField numberFieldChannel = null;

    public ContainerScreenIngredientBattery(ContainerIngredientBattery container, Inventory inventory, Component title) {
        super(container, inventory, title);
        Slot slot = container.getAbsorbSlot();
        this.absorbDust = new AbsorbDust(slot.x, slot.y, FILL_X, FILL_Y, FILL_WIDTH, FILL_HEIGHT);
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
        return 256;
    }

    @Override
    public void init() {
        super.init();
        numberFieldPriority = createNumberField(FIELD_PRIORITY_Y, "gui.integratedstorage.battery.priority");
        numberFieldChannel = createNumberField(FIELD_CHANNEL_Y, "gui.integratedstorage.battery.channel");
        // Creative batteries only accept the types they provide, and nothing overflows
        if (!getMenu().isCreative()) {
            // Right aligned on the row of the type count
            int y = topPos + getTypesY() - 3;
            addRenderableWidget(new ToggleButton(leftPos + 166 - 2 * TOGGLE_SIZE, y,
                    getMenu().getLockedValueId(), "gui.integratedstorage.battery.locked", ICON_LOCK_U));
            addRenderableWidget(new ToggleButton(leftPos + 168 - TOGGLE_SIZE, y,
                    getMenu().getVoidOverflowValueId(), "gui.integratedstorage.battery.void_overflow", ICON_VOID_U));
        }
        refreshValues();
    }

    protected WidgetNumberField createNumberField(int y, String translationKey) {
        WidgetNumberField field = new WidgetNumberField(font, leftPos + FIELD_X, topPos + y, FIELD_WIDTH, 14, true, Component.translatable(translationKey), true);
        field.setTooltip(Tooltip.create(Component.translatable(translationKey + ".info")));
        field.setPositiveOnly(false);
        field.setMaxLength(15);
        field.setVisible(true);
        field.setTextColor(COLOR_FIELD);
        field.setCanLoseFocus(true);
        return addRenderableWidget(field);
    }

    protected void onSave() {
        try {
            ValueNotifierHelpers.setValue(getMenu(), getMenu().getPriorityValueId(), numberFieldPriority.getInt());
            ValueNotifierHelpers.setValue(getMenu(), getMenu().getChannelValueId(), numberFieldChannel.getInt());
        } catch (NumberFormatException e) {
        }
    }

    @Override
    public void onClose() {
        // Like part settings, changes are saved when the gui is closed
        onSave();
        super.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (numberFieldPriority.keyPressed(keyCode, scanCode, modifiers) || numberFieldChannel.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        // Keys such as the inventory key would close this gui without saving while typing
        return true;
    }

    @Override
    public boolean charTyped(char typedChar, int keyCode) {
        return numberFieldPriority.charTyped(typedChar, keyCode) || numberFieldChannel.charTyped(typedChar, keyCode)
                || super.charTyped(typedChar, keyCode);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        absorbAnimation.update(getMenu().getCapacity(), getMenu().getUsed(), Util.getMillis());
        // The priority field is only a fallback while the priority variable has a value
        numberFieldPriority.setTextColor(isPriorityFromVariable() ? COLOR_FIELD_OVERRIDDEN : COLOR_FIELD);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, partialTicks, mouseX, mouseY);
        double fill = AbsorbAnimation.getFill(getMenu().getUsed(), getMenu().getCapacity());
        fill = absorbAnimation.getShownFill(fill, absorbAnimation.getProgress(Util.getMillis()));
        int fillWidth = (int) Math.ceil(FILL_WIDTH * fill);
        for (int dx = 0; dx < fillWidth; dx += FILL_TILE_WIDTH) {
            guiGraphics.blit(getGuiTexture(), leftPos + FILL_X + dx, topPos + FILL_Y, FILL_TILE_U, FILL_TILE_V, Math.min(FILL_TILE_WIDTH, fillWidth - dx), FILL_HEIGHT);
        }
        renderEntries(guiGraphics, mouseX, mouseY);
        renderVariableSlot(guiGraphics, getMenu().getPrioritySlot(), getMenu().getPriorityErrors());
        renderVariableSlot(guiGraphics, getMenu().getFilterSlot(), getMenu().getFilterErrors());

        Slot slot = getMenu().getAbsorbSlot();
        if (slot.isActive()) {
            renderSlotFrame(guiGraphics, slot);
            float progress = absorbAnimation.getProgress(Util.getMillis());
            boolean dissolving = progress >= 0 && progress < AbsorbDust.END;
            if (!slot.hasItem() && !dissolving) {
                // A faded battery shows what the slot is for
                guiGraphics.renderFakeItem(new ItemStack(getMenu().getBlock()), leftPos + slot.x, topPos + slot.y);
                guiGraphics.fill(RenderType.guiGhostRecipeOverlay(), leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, COLOR_GHOST);
            }
        }
    }

    protected void renderSlotFrame(GuiGraphics guiGraphics, Slot slot) {
        guiGraphics.blit(getGuiTexture(), leftPos + slot.x - 1, topPos + slot.y - 1, SLOT_SPRITE_U, SLOT_SPRITE_V, 18, 18);
    }

    protected void renderVariableSlot(GuiGraphics guiGraphics, Slot slot, List<MutableComponent> errors) {
        if (slot.isActive()) {
            renderSlotFrame(guiGraphics, slot);
            displayErrors.drawBackground(guiGraphics, errors, STATUS_ERROR_X, slot.y + 1, STATUS_OK_X, slot.y + 2, this, leftPos, topPos, slot.hasItem());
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
        Component quantity = isInfinite() ? Component.translatable("gui.integratedstorage.battery.infinite")
                : getMenu().getBatteryType().formatQuantity(entry.quantity());
        return List.of(name, quantity.copy().withStyle(ChatFormatting.GRAY));
    }

    @SuppressWarnings("unchecked")
    protected <T> Component getName(IBatteryTypeClient<T> client, ContentSummary.Entry<?> entry) {
        return client.getName((T) entry.prototype());
    }

    protected boolean isInfinite() {
        return getMenu().getCapacity() == Long.MAX_VALUE;
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        List<Component> cellTooltip = getHoveredCellTooltip(mouseX, mouseY);
        if (cellTooltip != null && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderComponentTooltip(font, cellTooltip, mouseX, mouseY);
            return;
        }
        Component slotInfo = getEmptySlotInfo();
        if (slotInfo != null && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderTooltip(font, font.split(slotInfo, 200), mouseX, mouseY);
            return;
        }
        Slot prioritySlot = getMenu().getPrioritySlot();
        if (isPriorityFromVariable()
                && isHovering(STATUS_OK_X, prioritySlot.y + 2, Images.OK.getSheetWidth(), Images.OK.getSheetHeight(), mouseX, mouseY)) {
            guiGraphics.renderTooltip(font, Component.translatable("gui.integratedstorage.battery.priority_variable.value",
                    getMenu().getNetworkPriority()), mouseX, mouseY);
            return;
        }
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    protected boolean isPriorityFromVariable() {
        return getMenu().getPrioritySlot().hasItem() && getMenu().getPriorityErrors().isEmpty();
    }

    // Empty slots explain what they are for
    @Nullable
    protected Component getEmptySlotInfo() {
        if (hoveredSlot == null || hoveredSlot.hasItem()) {
            return null;
        }
        if (hoveredSlot == getMenu().getAbsorbSlot()) {
            return Component.translatable("gui.integratedstorage.battery.absorb.info");
        }
        if (hoveredSlot == getMenu().getPrioritySlot()) {
            return Component.translatable("gui.integratedstorage.battery.priority_variable.info");
        }
        if (hoveredSlot == getMenu().getFilterSlot()) {
            return Component.translatable("gui.integratedstorage.battery.filter.info", getValueTypeName());
        }
        return null;
    }

    protected Component getValueTypeName() {
        IIngredientComponentHandler<?, ?, ?, ?> handler = IntegratedDynamics._instance.getRegistryManager()
                .getRegistry(IIngredientComponentHandlerRegistry.class)
                .getComponentHandler(getMenu().getBatteryType().getIngredientComponent());
        return handler == null ? Component.literal("?") : Component.translatable(handler.getValueType().getTranslationKey());
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, 8, 6, COLOR_TEXT, false);

        guiGraphics.drawString(font, getQuantityText(), 8, 34, COLOR_TEXT, false);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.types", getMenu().getTypeCount()), 8, getTypesY(), COLOR_TEXT, false);

        Slot slot = getMenu().getAbsorbSlot();
        if (slot.isActive()) {
            BlockEntityIngredientBattery.AbsorbResult result = getMenu().getAbsorbResult();
            if (result != null && slot.hasItem()) {
                guiGraphics.drawString(font, Component.translatable(result.getTranslationKey()), 8, slot.y + 4, COLOR_ERROR, false);
            } else {
                // After absorbing, the gain is shown in place of the label
                float progress = absorbAnimation.getProgress(Util.getMillis());
                float gainAlpha = AbsorbAnimation.getGainAlpha(progress);
                if (gainAlpha > MIN_ALPHA) {
                    guiGraphics.drawString(font, getGainText(), 8, slot.y + 4, argb(COLOR_GAIN, gainAlpha), false);
                }
                float labelAlpha = AbsorbAnimation.getLabelAlpha(progress);
                if (labelAlpha > MIN_ALPHA) {
                    guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.absorb"), 8, slot.y + 4, argb(COLOR_TEXT, labelAlpha), false);
                }
            }
        }

        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.priority"), 8, FIELD_PRIORITY_Y + 3, COLOR_TEXT, false);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.channel"), 8, FIELD_CHANNEL_Y + 3, COLOR_TEXT, false);
        Slot filterSlot = getMenu().getFilterSlot();
        if (filterSlot.isActive()) {
            guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.filter"), 8, FILTER_LABEL_Y, COLOR_TEXT, false);
            displayErrors.drawForeground(guiGraphics.pose(), getMenu().getFilterErrors(), STATUS_ERROR_X, filterSlot.y + 1, mouseX, mouseY, this, leftPos, topPos);
        }
        Slot prioritySlot = getMenu().getPrioritySlot();
        displayErrors.drawForeground(guiGraphics.pose(), getMenu().getPriorityErrors(), STATUS_ERROR_X, prioritySlot.y + 1, mouseX, mouseY, this, leftPos, topPos);

        guiGraphics.drawString(font, playerInventoryTitle, ContainerIngredientBattery.INVENTORY_X, ContainerIngredientBattery.INVENTORY_Y - 11, COLOR_TEXT, false);

        float progress = absorbAnimation.getProgress(Util.getMillis());
        if (progress >= 0 && progress < AbsorbDust.END + AbsorbDust.FLASH_DURATION) {
            renderDust(guiGraphics, progress);
        }
        float barProgress = AbsorbAnimation.getBarProgress(progress);
        if (barProgress >= 0) {
            renderBarAbsorbing(guiGraphics, barProgress);
        }
    }

    // The absorbed battery dissolves into bits that fly into the bar
    protected void renderDust(GuiGraphics guiGraphics, float progress) {
        ItemStack itemStack = new ItemStack(getMenu().getBlock());
        int shake = AbsorbDust.getShake(progress);
        for (int bit = 0; bit < AbsorbDust.COUNT; bit++) {
            float flight = AbsorbDust.getFlight(bit, progress);
            if (flight <= 0) {
                renderBit(guiGraphics, itemStack, bit, absorbDust.getX(bit, 0) + shake, absorbDust.getY(bit, 0), 1, 0);
            } else if (flight < 1) {
                float scale = AbsorbDust.getScale(flight);
                for (int step = AbsorbDust.TRAIL_LENGTH; step >= 1; step--) {
                    float trailFlight = flight - step * AbsorbDust.TRAIL_STEP;
                    if (trailFlight > 0) {
                        float offset = AbsorbDust.BIT_SIZE * scale / 2 - 0.5F;
                        int x = Math.round(absorbDust.getX(bit, trailFlight) + offset);
                        int y = Math.round(absorbDust.getY(bit, trailFlight) + offset);
                        fillAt(guiGraphics, 250, x, y, x + 1, y + 1, argb(COLOR_GLOW, 0.7F * (1 - step / (AbsorbDust.TRAIL_LENGTH + 1F))));
                    }
                }
                renderBit(guiGraphics, itemStack, bit, absorbDust.getX(bit, flight), absorbDust.getY(bit, flight), scale, AbsorbDust.getTint(flight));
            } else {
                float flash = AbsorbDust.getFlash(bit, progress);
                if (flash > MIN_ALPHA) {
                    int x = Math.round(absorbDust.getX(bit, 1));
                    fillAt(guiGraphics, 300, x, FILL_Y, x + 1, FILL_Y + FILL_HEIGHT, argb(0xFFFFFF, 0.95F * flash));
                    fillAt(guiGraphics, 300, x - 1, FILL_Y, x, FILL_Y + FILL_HEIGHT, argb(COLOR_FLASH_EDGE, 0.5F * flash));
                    fillAt(guiGraphics, 300, x + 1, FILL_Y, x + 2, FILL_Y + FILL_HEIGHT, argb(COLOR_FLASH_EDGE, 0.5F * flash));
                }
            }
        }
    }

    protected void renderBit(GuiGraphics guiGraphics, ItemStack itemStack, int bit, float x, float y, float scale, float tint) {
        int x0 = Math.round(x);
        int y0 = Math.round(y);
        int size = Math.max(1, Math.round(AbsorbDust.BIT_SIZE * scale));
        // The scissor shows only this bit of the item, and is not moved by the pose
        guiGraphics.enableScissor(leftPos + x0, topPos + y0, leftPos + x0 + size, topPos + y0 + size);
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x0, y0, 100);
        guiGraphics.pose().scale(scale, scale, scale);
        guiGraphics.renderItem(itemStack, -AbsorbDust.getU(bit), -AbsorbDust.getV(bit));
        guiGraphics.pose().popPose();
        guiGraphics.disableScissor();
        if (tint > MIN_ALPHA) {
            fillAt(guiGraphics, 400, x0, y0, x0 + size, y0 + size, argb(COLOR_DUST, tint));
        }
    }

    protected static void fillAt(GuiGraphics guiGraphics, int z, int x0, int y0, int x1, int y1, int color) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0, 0, z);
        guiGraphics.fill(x0, y0, x1, y1, color);
        guiGraphics.pose().popPose();
    }

    // The bar glows while a light band sweeps over it
    protected void renderBarAbsorbing(GuiGraphics guiGraphics, float progress) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0, 0, 300);
        float[] ringAlphas = {0.8F, 0.45F, 0.2F};
        for (int i = 0; i < ringAlphas.length; i++) {
            int offset = i + 2;
            outline(guiGraphics, FILL_X - offset, FILL_Y - offset, FILL_X + FILL_WIDTH + offset, FILL_Y + FILL_HEIGHT + offset,
                    argb(COLOR_GLOW, (1 - progress) * ringAlphas[i]));
        }
        int center = -12 + (int) ((FILL_WIDTH + 24) * AbsorbAnimation.easeOut(progress));
        for (int dx = -10; dx <= 10; dx++) {
            int x = center + dx;
            if (x >= 0 && x < FILL_WIDTH) {
                guiGraphics.fill(FILL_X + x, FILL_Y, FILL_X + x + 1, FILL_Y + FILL_HEIGHT, argb(0xFFFFFF, 0.75F * (1 - Math.abs(dx) / 10F)));
            }
        }
        guiGraphics.pose().popPose();
    }

    protected static void outline(GuiGraphics guiGraphics, int x0, int y0, int x1, int y1, int color) {
        guiGraphics.fill(x0, y0, x1, y0 + 1, color);
        guiGraphics.fill(x0, y1 - 1, x1, y1, color);
        guiGraphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        guiGraphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    protected static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    protected Component getGainText() {
        Component capacity = Component.literal("+").append(getMenu().getBatteryType().formatQuantity(absorbAnimation.getGainedCapacity()));
        if (absorbAnimation.getGainedUsed() <= 0) {
            return capacity;
        }
        Component used = Component.literal("+").append(getMenu().getBatteryType().formatQuantity(absorbAnimation.getGainedUsed()));
        return Component.translatable("gui.integratedstorage.battery.used", used, capacity);
    }

    protected Component getQuantityText() {
        if (isInfinite()) {
            return Component.translatable("gui.integratedstorage.battery.infinite");
        }
        return Component.translatable("gui.integratedstorage.battery.used",
                getMenu().getBatteryType().formatQuantity(getMenu().getUsed()),
                getMenu().getBatteryType().formatQuantity(getMenu().getCapacity()));
    }

    @Override
    public void onUpdate(int valueId, CompoundTag value) {
        if (numberFieldPriority == null) {
            return;
        }
        if (valueId == getMenu().getPriorityValueId()) {
            numberFieldPriority.setValue(Integer.toString(getMenu().getPriority()));
        }
        if (valueId == getMenu().getChannelValueId()) {
            numberFieldChannel.setValue(Integer.toString(getMenu().getChannel()));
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
