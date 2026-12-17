package org.cyclops.integratedstorage.client.gui.container;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.client.gui.component.input.WidgetNumberField;
import org.cyclops.cyclopscore.client.gui.container.ContainerScreenExtended;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.lwjgl.glfw.GLFW;

/**
 * Gui for the network settings and a summary of the contents of a battery.
 * @author rubensworks
 */
public class ContainerScreenIngredientBattery extends ContainerScreenExtended<ContainerIngredientBattery> {

    private static final int COLOR_TEXT = 0x404040;
    private static final int COLOR_ERROR = 0xAA0000;
    private static final int COLOR_GHOST = 0xA08B8B8B;
    private static final int FILL_X = 8;
    private static final int FILL_Y = 19;
    private static final int FILL_WIDTH = 160;
    private static final int FILL_HEIGHT = 10;
    private static final int FIELD_X = 98;
    private static final int FIELD_PRIORITY_Y = 80;
    private static final int FIELD_CHANNEL_Y = 100;
    private static final int SLOT_SPRITE_U = 176;
    private static final int SLOT_SPRITE_V = 0;

    private WidgetNumberField numberFieldPriority = null;
    private WidgetNumberField numberFieldChannel = null;

    public ContainerScreenIngredientBattery(ContainerIngredientBattery container, Inventory inventory, Component title) {
        super(container, inventory, title);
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
        return 216;
    }

    @Override
    public void init() {
        super.init();
        numberFieldPriority = createNumberField(FIELD_PRIORITY_Y, "gui.integratedstorage.battery.priority");
        numberFieldChannel = createNumberField(FIELD_CHANNEL_Y, "gui.integratedstorage.battery.channel");
        refreshValues();
    }

    protected WidgetNumberField createNumberField(int y, String translationKey) {
        WidgetNumberField field = new WidgetNumberField(font, leftPos + FIELD_X, topPos + y, 70, 14, true, Component.translatable(translationKey), true);
        field.setTooltip(Tooltip.create(Component.translatable(translationKey + ".info")));
        field.setPositiveOnly(false);
        field.setMaxLength(15);
        field.setVisible(true);
        field.setTextColor(16777215);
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
    protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, partialTicks, mouseX, mouseY);
        long capacity = getMenu().getCapacity();
        long used = getMenu().getUsed();
        int fillWidth = capacity <= 0 ? 0 : (int) Math.ceil(FILL_WIDTH * Math.min(1D, (double) used / capacity));
        guiGraphics.blit(getGuiTexture(), leftPos + FILL_X, topPos + FILL_Y, 0, getBaseYSize(), fillWidth, FILL_HEIGHT);

        Slot slot = getMenu().getUpgradeSlot();
        if (slot.isActive()) {
            guiGraphics.blit(getGuiTexture(), leftPos + slot.x - 1, topPos + slot.y - 1, SLOT_SPRITE_U, SLOT_SPRITE_V, 18, 18);
            if (!slot.hasItem()) {
                // A faded battery shows what the slot is for
                guiGraphics.renderFakeItem(new ItemStack(getMenu().getBlock()), leftPos + slot.x, topPos + slot.y);
                guiGraphics.fill(RenderType.guiGhostRecipeOverlay(), leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, COLOR_GHOST);
            }
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Slot slot = getMenu().getUpgradeSlot();
        if (hoveredSlot == slot && !slot.hasItem() && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderTooltip(font, font.split(Component.translatable("gui.integratedstorage.battery.upgrade.info"), 200), mouseX, mouseY);
            return;
        }
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, 8, 6, COLOR_TEXT, false);

        guiGraphics.drawString(font, getQuantityText(), 8, 34, COLOR_TEXT, false);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.types", getMenu().getTypeCount()), 8, 45, COLOR_TEXT, false);

        Slot slot = getMenu().getUpgradeSlot();
        if (slot.isActive()) {
            BlockEntityIngredientBattery.AbsorbResult result = getMenu().getUpgradeResult();
            if (result != null && slot.hasItem()) {
                guiGraphics.drawString(font, Component.translatable(result.getTranslationKey()), 8, slot.y + 4, COLOR_ERROR, false);
            } else {
                guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.upgrade"), 8, slot.y + 4, COLOR_TEXT, false);
            }
        }

        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.priority"), 8, FIELD_PRIORITY_Y + 3, COLOR_TEXT, false);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.channel"), 8, FIELD_CHANNEL_Y + 3, COLOR_TEXT, false);

        guiGraphics.drawString(font, playerInventoryTitle, ContainerIngredientBattery.INVENTORY_X, ContainerIngredientBattery.INVENTORY_Y - 11, COLOR_TEXT, false);
    }

    protected Component getQuantityText() {
        if (getMenu().getCapacity() == Long.MAX_VALUE) {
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

}
