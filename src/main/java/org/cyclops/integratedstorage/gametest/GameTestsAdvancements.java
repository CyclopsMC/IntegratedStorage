package org.cyclops.integratedstorage.gametest;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.api.part.aspect.IAspect;
import org.cyclops.integrateddynamics.core.evaluate.operator.Operators;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeInteger;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeOperator;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.helper.PartHelpers;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integrateddynamics.gametest.GameTestHelpersIntegratedDynamics;
import org.cyclops.integrateddynamics.inventory.container.ContainerPartReader;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.part.aspect.BatteryAspects;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryAbsorb.openContainer;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.hasPosition;

/**
 * Tests the advancements of the tutorials, by doing what they ask for.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsAdvancements {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    // ID's reader parts are placed on the west side of the cable
    private static final BlockPos BATTERY = CABLE.west();

    private static ServerPlayer player(GameTestHelper helper) {
        //noinspection removal
        return helper.makeMockServerPlayerInLevel();
    }

    private static boolean isDone(GameTestHelper helper, ServerPlayer player, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, path);
        AdvancementHolder advancement = helper.getLevel().getServer().getAdvancements().get(id);
        helper.assertTrue(advancement != null, "Advancement exists: " + id);
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static void assertDone(GameTestHelper helper, ServerPlayer player, String path) {
        helper.assertTrue(isDone(helper, player, path), "Advancement is done: " + path);
    }

    private static void assertNotDone(GameTestHelper helper, ServerPlayer player, String path) {
        helper.assertFalse(isDone(helper, player, path), "Advancement is not done: " + path);
    }

    /**
     * Craft in a crafting table, by taking the result of the grid.
     * @param grid The 9 items of the grid, row by row.
     * @return The crafted item.
     */
    private static ItemStack craft(GameTestHelper helper, ServerPlayer player, ItemStack... grid) {
        CraftingMenu menu = new CraftingMenu(0, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(CABLE)));
        for (int i = 0; i < grid.length; i++) {
            menu.getSlot(1 + i).set(grid[i]);
        }
        ItemStack result = menu.getSlot(0).getItem().copy();
        helper.assertFalse(result.isEmpty(), "the grid has a result");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.isSameItem(menu.getCarried(), result), "the result is taken");
        return result;
    }

    private static ItemStack[] baseRecipe(ItemLike center) {
        ItemStack chunk = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.ITEM_CRYSTALIZED_MENRIL_CHUNK.value());
        ItemStack block = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK.value());
        return new ItemStack[]{
                chunk.copy(), block.copy(), chunk.copy(),
                chunk.copy(), new ItemStack(center), chunk.copy(),
                chunk.copy(), block.copy(), chunk.copy()
        };
    }

    private static ItemStack[] combination(ItemLike battery) {
        ItemStack[] grid = new ItemStack[9];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = i < 2 ? new ItemStack(battery) : ItemStack.EMPTY;
        }
        return grid;
    }

    private static ContainerPartReader<?, ?> openReader(GameTestHelper helper, ServerPlayer player, PartPos pos) {
        return (ContainerPartReader<?, ?>) PartHelpers.getPart(pos).getPart().getContainerProvider(pos).orElseThrow()
                .createMenu(0, player.getInventory(), player);
    }

    private static PartPos addPart(GameTestHelper helper, Direction side, org.cyclops.integrateddynamics.api.part.IPartType<?, ?> partType) {
        PartHelpers.addPart(helper.getLevel(), helper.absolutePos(CABLE), side, partType, new ItemStack(partType.getItem()));
        return PartPos.of(helper.getLevel(), helper.absolutePos(CABLE), side);
    }

    private static ItemStack readerVariable(GameTestHelper helper, ServerPlayer player, PartPos reader, IAspect<?, ?> aspect) {
        return openReader(helper, player, reader).writeAspectInfo(true,
                new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.ITEM_VARIABLE.value()), helper.getLevel(), aspect);
    }

    private static ItemStack operatorVariable(GameTestHelper helper) {
        return GameTestHelpersIntegratedDynamics.createVariableForValue(helper.getLevel(), ValueTypes.OPERATOR,
                ValueTypeOperator.ValueOperator.of(Operators.OBJECT_ITEMSTACK_CANBURN));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRoot(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack itemStack = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK.value());
        player.getInventory().setItem(0, itemStack);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), itemStack);
        assertDone(helper, player, "root");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRootNegative(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack itemStack = new ItemStack(Items.DIRT);
        player.getInventory().setItem(0, itemStack);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), itemStack);
        assertNotDone(helper, player, "root");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBattery(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        craft(helper, player, baseRecipe(Items.BARREL));
        assertDone(helper, player, "batteries/item_battery");
        assertNotDone(helper, player, "batteries/fluid_battery");
        assertNotDone(helper, player, "upgrading/combining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBattery(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        craft(helper, player, baseRecipe(Items.BUCKET));
        assertDone(helper, player, "batteries/fluid_battery");
        assertNotDone(helper, player, "batteries/item_battery");
        assertNotDone(helper, player, "upgrading/combining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCombining(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        craft(helper, player, combination(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
        assertDone(helper, player, "upgrading/combining");
        assertNotDone(helper, player, "upgrading/absorbing");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbing(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ContainerIngredientBattery container = openContainer(player, battery);
        container.getAbsorbSlot().set(new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        helper.assertTrue(container.getAbsorbSlot().getItem().isEmpty(), "the battery is absorbed");
        assertDone(helper, player, "upgrading/absorbing");
        assertNotDone(helper, player, "upgrading/combining");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testAbsorbingNegative(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ContainerIngredientBattery container = openContainer(player, battery);
        container.getAbsorbSlot().set(new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
        helper.assertFalse(container.getAbsorbSlot().getItem().isEmpty(), "a fluid battery is not absorbed");
        assertNotDone(helper, player, "upgrading/absorbing");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFillRatio(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        PartPos reader = addPart(helper, Direction.WEST, PartTypes.INVENTORY_READER);
        readerVariable(helper, player, reader, BatteryAspects.Item.DOUBLE_FILLRATIO);
        assertDone(helper, player, "reading/fill_ratio");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFillRatioNegative(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        PartPos reader = addPart(helper, Direction.WEST, PartTypes.INVENTORY_READER);
        readerVariable(helper, player, reader, BatteryAspects.Item.LONG_CAPACITY);
        assertNotDone(helper, player, "reading/fill_ratio");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContentsDisplaying(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        PartPos reader = addPart(helper, Direction.WEST, PartTypes.INVENTORY_READER);
        PartPos panel = addPart(helper, Direction.UP, PartTypes.DISPLAY_PANEL);
        ItemStack variable = readerVariable(helper, player, reader, BatteryAspects.Item.LIST_ITEMS);
        PartHelpers.getPart(panel).getPart().getContainerProvider(panel).orElseThrow()
                .createMenu(0, player.getInventory(), player).getSlot(0).set(variable);
        assertDone(helper, player, "reading/contents_displaying");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContentsDisplayingNegative(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        PartPos reader = addPart(helper, Direction.WEST, PartTypes.INVENTORY_READER);
        PartPos panel = addPart(helper, Direction.UP, PartTypes.DISPLAY_PANEL);
        ItemStack variable = readerVariable(helper, player, reader, BatteryAspects.Item.DOUBLE_FILLRATIO);
        PartHelpers.getPart(panel).getPart().getContainerProvider(panel).orElseThrow()
                .createMenu(0, player.getInventory(), player).getSlot(0).set(variable);
        assertNotDone(helper, player, "reading/contents_displaying");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilter(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery in the network"))
                .thenExecute(() -> {
                    openContainer(player, battery).getFilterSlot().set(operatorVariable(helper));
                    assertDone(helper, player, "filtering/filter");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterWithoutCable(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        openContainer(player, battery).getFilterSlot().set(operatorVariable(helper));
        assertDone(helper, player, "filtering/filter");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterInvalidVariable(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery in the network"))
                .thenExecute(() -> {
                    openContainer(player, battery).getFilterSlot().set(GameTestHelpersIntegratedDynamics.createVariableForValue(
                            helper.getLevel(), ValueTypes.INTEGER, ValueTypeInteger.ValueInteger.of(1)));
                    assertNotDone(helper, player, "filtering/filter");
                })
                .thenSucceed();
    }

}
