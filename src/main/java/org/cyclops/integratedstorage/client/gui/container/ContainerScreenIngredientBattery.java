package org.cyclops.integratedstorage.client.gui.container;

import net.minecraft.Util;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.cyclopscore.client.gui.component.input.WidgetNumberField;
import org.cyclops.cyclopscore.client.gui.container.ContainerScreenExtended;
import org.cyclops.cyclopscore.helper.IModHelpersNeoForge;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Gui for the network settings and a summary of the contents of a battery.
 * @author rubensworks
 */
public class ContainerScreenIngredientBattery extends ContainerScreenExtended<ContainerIngredientBattery> {

    private static final int COLOR_TEXT = 0x404040;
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
    private static final int ENTRIES_X = 8;
    private static final int ENTRIES_Y = 57;
    private static final int ENTRY_SPACING = 18;
    private static final int FIELD_X = 98;
    private static final int FIELD_PRIORITY_Y = 100;
    private static final int FIELD_CHANNEL_Y = 120;
    private static final int SLOT_SPRITE_U = 176;
    private static final int SLOT_SPRITE_V = 0;

    private final AbsorbAnimation absorbAnimation = new AbsorbAnimation();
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
        return 236;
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
    protected void containerTick() {
        super.containerTick();
        absorbAnimation.update(getMenu().getCapacity(), getMenu().getUsed(), Util.getMillis());
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTicks, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, partialTicks, mouseX, mouseY);
        double fill = AbsorbAnimation.getFill(getMenu().getUsed(), getMenu().getCapacity());
        fill = absorbAnimation.getShownFill(fill, absorbAnimation.getProgress(Util.getMillis()));
        int fillWidth = (int) Math.ceil(FILL_WIDTH * fill);
        guiGraphics.blit(getGuiTexture(), leftPos + FILL_X, topPos + FILL_Y, 0, getBaseYSize(), fillWidth, FILL_HEIGHT);
        renderEntries(guiGraphics, mouseX, mouseY);

        Slot slot = getMenu().getAbsorbSlot();
        if (slot.isActive()) {
            guiGraphics.blit(getGuiTexture(), leftPos + slot.x - 1, topPos + slot.y - 1, SLOT_SPRITE_U, SLOT_SPRITE_V, 18, 18);
            float progress = absorbAnimation.getProgress(Util.getMillis());
            boolean dissolving = progress >= 0 && progress < AbsorbDust.END;
            if (!slot.hasItem() && !dissolving) {
                // A faded battery shows what the slot is for
                guiGraphics.renderFakeItem(new ItemStack(getMenu().getBlock()), leftPos + slot.x, topPos + slot.y);
                guiGraphics.fill(RenderType.guiGhostRecipeOverlay(), leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, COLOR_GHOST);
            }
        }
    }

    // The largest entries of the contents, which can not be interacted with
    protected void renderEntries(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        List<? extends ContentSummary.Entry<?>> entries = getMenu().getContentSummary().top().entries();
        for (int i = 0; i < entries.size(); i++) {
            int x = leftPos + ENTRIES_X + i * ENTRY_SPACING;
            int y = topPos + ENTRIES_Y;
            ContentSummary.Entry<?> entry = entries.get(i);
            renderPrototype(guiGraphics, entry.prototype(), x, y);
            if (!isInfinite()) {
                renderQuantity(guiGraphics, IModHelpersNeoForge.get().getGuiHelpers().quantityToScaledString(entry.quantity()), x, y);
            }
            if (isHovering(ENTRIES_X + i * ENTRY_SPACING, ENTRIES_Y, 16, 16, mouseX, mouseY)) {
                AbstractContainerScreen.renderSlotHighlight(guiGraphics, x, y, 0);
            }
        }
    }

    protected void renderPrototype(GuiGraphics guiGraphics, Object prototype, int x, int y) {
        if (prototype instanceof ItemStack itemStack) {
            guiGraphics.renderFakeItem(itemStack, x, y);
        } else if (prototype instanceof FluidStack fluidStack) {
            IModHelpersNeoForge.get().getGuiHelpers().renderFluidSlot(guiGraphics, fluidStack, x, y);
        }
    }

    // Half-size, so that compact quantities such as 2.70K fit in the bottom right corner
    protected void renderQuantity(GuiGraphics guiGraphics, String text, int x, int y) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x + 16 - font.width(text) / 2F, y + 12, 200);
        guiGraphics.pose().scale(0.5F, 0.5F, 1);
        guiGraphics.drawString(font, text, 0, 0, 0xFFFFFF, true);
        guiGraphics.pose().popPose();
    }

    @Nullable
    protected ContentSummary.Entry<?> getHoveredEntry(int mouseX, int mouseY) {
        List<? extends ContentSummary.Entry<?>> entries = getMenu().getContentSummary().top().entries();
        for (int i = 0; i < entries.size(); i++) {
            if (isHovering(ENTRIES_X + i * ENTRY_SPACING, ENTRIES_Y, 16, 16, mouseX, mouseY)) {
                return entries.get(i);
            }
        }
        return null;
    }

    protected List<Component> getEntryTooltip(ContentSummary.Entry<?> entry) {
        Component name = entry.prototype() instanceof ItemStack itemStack ? Screen.getTooltipFromItem(minecraft, itemStack).getFirst()
                : entry.prototype() instanceof FluidStack fluidStack ? fluidStack.getHoverName()
                : Component.literal(String.valueOf(entry.prototype()));
        Component quantity = isInfinite() ? Component.translatable("gui.integratedstorage.battery.infinite")
                : getMenu().getBatteryType().formatQuantity(entry.quantity());
        return List.of(name, quantity.copy().withStyle(ChatFormatting.GRAY));
    }

    protected boolean isInfinite() {
        return getMenu().getCapacity() == Long.MAX_VALUE;
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        ContentSummary.Entry<?> entry = getHoveredEntry(mouseX, mouseY);
        if (entry != null && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderComponentTooltip(font, getEntryTooltip(entry), mouseX, mouseY);
            return;
        }
        Slot slot = getMenu().getAbsorbSlot();
        if (hoveredSlot == slot && !slot.hasItem() && getMenu().getCarried().isEmpty()) {
            guiGraphics.renderTooltip(font, font.split(Component.translatable("gui.integratedstorage.battery.absorb.info"), 200), mouseX, mouseY);
            return;
        }
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, 8, 6, COLOR_TEXT, false);

        guiGraphics.drawString(font, getQuantityText(), 8, 34, COLOR_TEXT, false);
        guiGraphics.drawString(font, Component.translatable("gui.integratedstorage.battery.types", getMenu().getTypeCount()), 8, 45, COLOR_TEXT, false);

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

}
