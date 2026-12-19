package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.item.BatteryTooltip;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.batteryItem;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.craft;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.grid;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryCombination.itemBattery;

/**
 * Game tests for the recipes and tooltips of battery items.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryItem {

    private static final long ITEM_CAPACITY = GeneralConfig.itemBatteryCapacity;
    private static final long FLUID_CAPACITY = GeneralConfig.fluidBatteryCapacity;

    static ItemStack[] batteryGrid(ItemStack center) {
        ItemStack chunk = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.ITEM_CRYSTALIZED_MENRIL_CHUNK.get());
        ItemStack block = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK.get());
        return new ItemStack[]{
                chunk, block, chunk,
                chunk, center, chunk,
                chunk, block, chunk
        };
    }

    static List<String> tooltip(ItemStack itemStack) {
        return ((ItemBlockIngredientBattery) itemStack.getItem()).getTooltipLines(itemStack).stream()
                .map(GameTestsBatteryItem::describe)
                .toList();
    }

    // Translation keys and arguments, so that the tests do not depend on the loaded language
    static String describe(Object value) {
        if (value instanceof Component component && component.getContents() instanceof TranslatableContents contents) {
            return contents.getKey() + Arrays.stream(contents.getArgs())
                    .map(GameTestsBatteryItem::describe)
                    .collect(Collectors.joining(", ", "(", ")"));
        }
        return value instanceof Component component ? component.getString() : String.valueOf(value);
    }

    static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    static String fluid(long value) {
        return "general.integratedstorage.fluid_amount(" + number(value) + ")";
    }

    void assertRecipe(GameTestHelper helper, ItemStack center, ItemStack expected) {
        CraftingInput input = grid(batteryGrid(center));
        helper.assertValueEqual(helper.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel()).size(), 1, "one recipe");
        ItemStack output = craft(helper, batteryGrid(center));
        helper.assertTrue(ItemStack.matches(output, expected), "output " + output);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBatteryRecipe(GameTestHelper helper) {
        assertRecipe(helper, new ItemStack(Items.BARREL), batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBatteryRecipe(GameTestHelper helper) {
        assertRecipe(helper, new ItemStack(Items.BUCKET), batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRecipeNeedsCenter(GameTestHelper helper) {
        // A chest makes ID's Variable Store instead
        helper.assertFalse(craft(helper, batteryGrid(new ItemStack(Items.CHEST))).getItem() instanceof ItemBlockIngredientBattery, "chest");
        helper.assertTrue(craft(helper, batteryGrid(new ItemStack(Items.WATER_BUCKET))).isEmpty(), "filled bucket");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipEmpty(GameTestHelper helper) {
        helper.assertValueEqual(tooltip(batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get())), List.of(
                "gui.integrateddynamics.battery.used(0, " + number(ITEM_CAPACITY) + ")",
                "tooltip.integratedstorage.battery.empty()"
        ), "tooltip");
        helper.assertValueEqual(tooltip(batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())), List.of(
                "gui.integrateddynamics.battery.infinite()",
                "tooltip.integratedstorage.battery.empty()"
        ), "creative tooltip");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipContents(GameTestHelper helper) {
        helper.assertValueEqual(tooltip(itemBattery(ITEM_CAPACITY * 2, new ItemStack(Items.STONE, 3000), new ItemStack(Items.DIRT, 5))), List.of(
                "gui.integrateddynamics.battery.used(" + number(3005) + ", " + number(ITEM_CAPACITY * 2) + ")",
                "gui.integratedstorage.battery.types.integratedstorage.item(2)"
        ), "tooltip");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipTypeCountFormatted(GameTestHelper helper) {
        ItemStack[] contents = new ItemStack[1000];
        for (int i = 0; i < contents.length; i++) {
            contents[i] = new ItemStack(Items.STONE);
            contents[i].set(DataComponents.CUSTOM_NAME, Component.literal("stone " + i));
        }
        helper.assertValueEqual(tooltip(itemBattery(ITEM_CAPACITY, contents)).get(1),
                "gui.integratedstorage.battery.types.integratedstorage.item(1,000)", "type count line");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipFluid(GameTestHelper helper) {
        ItemStack itemStack = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY.get(), IngredientComponent.FLUIDSTACK, FLUID_CAPACITY,
                store -> store.insert(new FluidStack(Fluids.WATER, 12000), false));
        helper.assertValueEqual(tooltip(itemStack), List.of(
                "gui.integrateddynamics.battery.used(" + fluid(12000) + ", " + fluid(FLUID_CAPACITY) + ")",
                "gui.integratedstorage.battery.types.integratedstorage.fluid(1)"
        ), "tooltip");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipSettings(GameTestHelper helper) {
        ItemStack itemStack = itemBattery(ITEM_CAPACITY, new ItemStack(Items.STONE, 10));
        itemStack.set(RegistryEntries.COMPONENT_PRIORITY, -3);
        itemStack.set(RegistryEntries.COMPONENT_CHANNEL, 7);
        helper.assertValueEqual(tooltip(itemStack), List.of(
                "gui.integrateddynamics.battery.used(10, " + number(ITEM_CAPACITY) + ")",
                "gui.integratedstorage.battery.types.integratedstorage.item(1)",
                "tooltip.integratedstorage.battery.priority(-3)",
                "tooltip.integratedstorage.battery.channel(7)"
        ), "tooltip");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipPending(GameTestHelper helper) {
        ItemStack output = craft(helper,
                itemBattery(ITEM_CAPACITY, new ItemStack(Items.STONE, 10)),
                itemBattery(ITEM_CAPACITY, new ItemStack(Items.STONE, 5), new ItemStack(Items.DIRT, 2)));
        // The stores share stone, which the estimate counts twice
        helper.assertValueEqual(tooltip(output), List.of(
                "gui.integrateddynamics.battery.used(17, " + number(ITEM_CAPACITY * 2) + ")",
                "tooltip.integratedstorage.battery.types_estimate.integratedstorage.item(3)"
        ), "tooltip before merging");

        ((ItemBlockIngredientBattery) output.getItem()).mergePendingStores(output);
        helper.assertValueEqual(tooltip(output), List.of(
                "gui.integrateddynamics.battery.used(17, " + number(ITEM_CAPACITY * 2) + ")",
                "gui.integratedstorage.battery.types.integratedstorage.item(2)"
        ), "tooltip after merging");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipImageEmpty(GameTestHelper helper) {
        ItemStack itemStack = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.assertTrue(itemStack.getTooltipImage().isEmpty(), "no image without contents");
        helper.assertTrue(itemBattery(ITEM_CAPACITY).getTooltipImage().isEmpty(), "no image for an empty store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipImage(GameTestHelper helper) {
        ItemStack itemStack = itemBattery(ITEM_CAPACITY, new ItemStack(Items.STONE, 3000), new ItemStack(Items.DIRT, 5));
        BatteryTooltip tooltip = (BatteryTooltip) itemStack.getTooltipImage().orElseThrow();
        helper.assertTrue(tooltip.batteryType() == BatteryTypes.ITEM, "battery type");
        helper.assertTrue(tooltip.summary() == itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), "summary");
        helper.assertFalse(tooltip.infinite(), "finite");
        helper.assertValueEqual(tooltip.getShownEntries(), 2, "shown entries");
        helper.assertValueEqual(tooltip.getColumns() + "x" + tooltip.getRows(), "2x1", "grid");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testTooltipImageCreative(GameTestHelper helper) {
        ItemStack itemStack = batteryItem(RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get(), IngredientComponent.FLUIDSTACK, FLUID_CAPACITY,
                store -> store.insert(new FluidStack(Fluids.WATER, 1), false));
        BatteryTooltip tooltip = (BatteryTooltip) itemStack.getTooltipImage().orElseThrow();
        helper.assertTrue(tooltip.batteryType() == BatteryTypes.FLUID, "battery type");
        helper.assertTrue(tooltip.infinite(), "infinite");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFill(GameTestHelper helper) {
        ItemBlockIngredientBattery item = (ItemBlockIngredientBattery) RegistryEntries.BLOCK_ITEM_BATTERY.get().asItem();
        helper.assertValueEqual(item.getFill(batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY.get())), 0D, "empty");
        helper.assertValueEqual(item.getFill(itemBattery(ITEM_CAPACITY * 2, new ItemStack(Items.STONE, 3000), new ItemStack(Items.DIRT, 5))),
                3005D / (ITEM_CAPACITY * 2), "contents in a larger capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFillCreative(GameTestHelper helper) {
        ItemStack itemStack = batteryItem(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        ItemBlockIngredientBattery item = (ItemBlockIngredientBattery) itemStack.getItem();
        helper.assertValueEqual(item.getFill(itemStack), 0D, "unbound");
        // Creative stores use all of their capacity
        itemStack.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, new ContentSummary(Long.MAX_VALUE, 1, ContentSummary.Top.EMPTY));
        helper.assertValueEqual(item.getFill(itemStack), 1D, "bound");
        helper.succeed();
    }

}
