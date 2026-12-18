package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integrateddynamics.api.evaluate.operator.IOperator;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.api.part.PrioritizedPartPos;
import org.cyclops.integrateddynamics.core.evaluate.operator.CurriedOperator;
import org.cyclops.integrateddynamics.core.evaluate.operator.Operators;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeFluidStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeItemStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeInteger;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeOperator;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.evaluate.variable.Variable;
import org.cyclops.integrateddynamics.gametest.GameTestHelpersIntegratedDynamics;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BatteryVariables;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;

import java.util.List;
import java.util.Optional;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.ingredientNetwork;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.partPos;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.store;

/**
 * Tests for the filter and priority variables of batteries.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryVariables {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();
    private static final BlockPos BATTERY_OTHER = CABLE.west();

    private static BlockEntityIngredientBattery itemBattery(GameTestHelper helper, BlockPos pos) {
        return battery(helper, pos, RegistryEntries.BLOCK_ITEM_BATTERY.get());
    }

    @SuppressWarnings("unchecked")
    private static IngredientComponentStorageBattery<ItemStack, Integer> storage(BlockEntityIngredientBattery battery) {
        return (IngredientComponentStorageBattery<ItemStack, Integer>) battery.getIngredientStorage();
    }

    private static long count(BlockEntityIngredientBattery battery, Item item) {
        IIngredientStore<ItemStack, Integer> store = store(battery);
        return store.getQuantity(new ItemStack(item), ItemMatch.ITEM);
    }

    private static ItemStack operatorVariable(GameTestHelper helper, IOperator operator) {
        return GameTestHelpersIntegratedDynamics.createVariableForValue(helper.getLevel(), ValueTypes.OPERATOR, ValueTypeOperator.ValueOperator.of(operator));
    }

    private static ItemStack integerVariable(GameTestHelper helper, int value) {
        return GameTestHelpersIntegratedDynamics.createVariableForValue(helper.getLevel(), ValueTypes.INTEGER, ValueTypeInteger.ValueInteger.of(value));
    }

    private static ItemStack itemFilter(GameTestHelper helper, Item item) {
        return operatorVariable(helper, new CurriedOperator(Operators.OBJECT_ITEMSTACK_ISRAWITEMEQUAL,
                new Variable<>(ValueTypes.OBJECT_ITEMSTACK, ValueObjectTypeItemStack.ValueItemStack.of(new ItemStack(item)))));
    }

    private static ItemStack fluidFilter(GameTestHelper helper, FluidStack fluidStack) {
        return operatorVariable(helper, new CurriedOperator(Operators.OBJECT_FLUIDSTACK_ISRAWFLUIDEQUAL,
                new Variable<>(ValueTypes.OBJECT_FLUIDSTACK, ValueObjectTypeFluidStack.ValueFluidStack.of(fluidStack))));
    }

    private static void setFilter(BlockEntityIngredientBattery battery, ItemStack variable) {
        battery.getVariables().getInventory().setItem(BatteryVariables.SLOT_FILTER, variable);
    }

    private static void setPriority(BlockEntityIngredientBattery battery, ItemStack variable) {
        battery.getVariables().getInventory().setItem(BatteryVariables.SLOT_PRIORITY, variable);
    }

    private static ItemStack networkInsert(GameTestHelper helper, ItemStack itemStack) {
        return ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK)
                .getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL).insert(itemStack, false);
    }

    private static Optional<Integer> networkPriority(GameTestHelper helper, BlockPos batteryPos) {
        PartPos pos = partPos(helper, batteryPos);
        return ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getPrioritizedPositions(IPositionedAddonsNetwork.DEFAULT_CHANNEL).stream()
                .filter(prioritizedPos -> prioritizedPos.getPartPos().equals(pos))
                .findFirst()
                .map(PrioritizedPartPos::getPriority);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNoFilterAcceptsAll(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).isEmpty(), "dirt is accepted");
        helper.assertTrue(battery.getVariables().getFilterErrors().isEmpty(), "no filter errors");
        helper.assertTrue(battery.getVariables().getPriorityErrors().isEmpty(), "no priority errors");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterAcceptsOnlyMatches(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        setFilter(battery, itemFilter(helper, Items.STONE));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(GameTestsBatteryNetwork.hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery in the network"))
                .thenExecute(() -> {
                    helper.assertTrue(networkInsert(helper, new ItemStack(Items.STONE, 10)).isEmpty(), "stone is accepted by the network");
                    helper.assertValueEqual(networkInsert(helper, new ItemStack(Items.DIRT, 10)).getCount(), 10, "dirt is refused by the network");
                    helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.DIRT, 3), true).getCount(), 3, "dirt is refused when simulating");
                    helper.assertValueEqual(battery.getItemHandler().insertItem(0, new ItemStack(Items.DIRT, 3), false).getCount(), 3, "dirt is refused by the item handler");
                    helper.assertFalse(battery.getItemHandler().isItemValid(0, new ItemStack(Items.DIRT)), "dirt is not valid for the item handler");
                    helper.assertValueEqual(battery.getSlotlessItemHandler().insertItem(new ItemStack(Items.DIRT, 3), false).getCount(), 3, "dirt is refused by the slotless item handler");
                    helper.assertTrue(battery.getItemHandler().isItemValid(0, new ItemStack(Items.STONE)), "stone is valid for the item handler");
                    helper.assertValueEqual(count(battery, Items.STONE), 10L, "stone in the battery");
                    helper.assertValueEqual(count(battery, Items.DIRT), 0L, "dirt in the battery");
                    helper.assertTrue(battery.getVariables().getFilterErrors().isEmpty(), "no filter errors");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterIgnoresQuantity(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        // Equality with a single stone only holds for any amount because the filter sees a quantity of one
        setFilter(battery, operatorVariable(helper, new CurriedOperator(Operators.RELATIONAL_EQUALS,
                new Variable<>(ValueTypes.OBJECT_ITEMSTACK, ValueObjectTypeItemStack.ValueItemStack.of(new ItemStack(Items.STONE))))));
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.STONE, 64), false).isEmpty(), "a stack of stone is accepted");
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.DIRT, 1), false).getCount(), 1, "dirt is refused");
        helper.assertValueEqual(count(battery, Items.STONE), 64L, "stone in the battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterFluids(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        setFilter(battery, fluidFilter(helper, new FluidStack(Fluids.WATER, 1)));
        IFluidHandler fluidHandler = battery.getFluidHandler();
        helper.assertValueEqual(fluidHandler.fill(new FluidStack(Fluids.WATER, 2000), IFluidHandler.FluidAction.EXECUTE), 2000, "water is accepted");
        helper.assertValueEqual(fluidHandler.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE), 0, "lava is refused");
        IIngredientStore<FluidStack, Integer> store = store(battery);
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 2000L, "water in the battery");
        helper.assertValueEqual(store.getQuantity(new FluidStack(Fluids.LAVA, 1), FluidMatch.FLUID), 0L, "lava in the battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterRemovedAcceptsAll(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        setFilter(battery, itemFilter(helper, Items.STONE));
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).getCount(), 5, "dirt is refused");
        setFilter(battery, ItemStack.EMPTY);
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).isEmpty(), "dirt is accepted without filter");
        setFilter(battery, itemFilter(helper, Items.DIRT));
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.STONE, 5), false).getCount(), 5, "stone is refused by the new filter");
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).isEmpty(), "dirt is accepted by the new filter");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterOfWrongValueTypeAcceptsNothing(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        setFilter(battery, integerVariable(helper, 1));
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.STONE, 5), false).getCount(), 5, "stone is refused");
        helper.assertFalse(battery.getVariables().getFilterErrors().isEmpty(), "filter errors");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterThatIsNoPredicateAcceptsNothing(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        setFilter(battery, operatorVariable(helper, Operators.OBJECT_ITEMSTACK_SIZE));
        helper.assertTrue(battery.getVariables().getFilterErrors().isEmpty(), "no errors before evaluating");
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.STONE, 5), false).getCount(), 5, "stone is refused");
        helper.assertFalse(battery.getVariables().getFilterErrors().isEmpty(), "evaluation error");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterForOtherTypeAcceptsNothing(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        setFilter(battery, fluidFilter(helper, new FluidStack(Fluids.WATER, 1)));
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.STONE, 5), false).getCount(), 5, "stone is refused");
        helper.assertFalse(battery.getVariables().getFilterErrors().isEmpty(), "evaluation error");
        // The error is cleared when the filter is fixed
        setFilter(battery, itemFilter(helper, Items.STONE));
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "stone is accepted");
        helper.assertTrue(battery.getVariables().getFilterErrors().isEmpty(), "no filter errors");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterWithoutNetworkAcceptsNothing(GameTestHelper helper) {
        BatteryVariables variables = new BatteryVariables(helper::getLevel, () -> null);
        variables.getInventory().setItem(BatteryVariables.SLOT_FILTER, itemFilter(helper, Items.STONE));
        helper.assertFalse(variables.accepts(IngredientComponent.ITEMSTACK, new ItemStack(Items.STONE), 0), "stone is refused");
        helper.assertFalse(variables.getFilterErrors().isEmpty(), "no network error");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilterIsCombinedWithLock(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        store(battery).insert(new ItemStack(Items.STONE, 1), false);
        store(battery).insert(new ItemStack(Items.DIRT, 1), false);
        battery.setLocked(true);
        setFilter(battery, itemFilter(helper, Items.STONE));
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "locked stone that passes the filter is accepted");
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).getCount(), 5, "locked dirt that the filter refuses is refused");
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.GLASS, 5), false).getCount(), 5, "glass that is not locked is refused");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFilteredIsNotVoided(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        battery.setVoidOverflow(true);
        setFilter(battery, itemFilter(helper, Items.STONE));
        helper.assertValueEqual(storage(battery).insert(new ItemStack(Items.DIRT, 5), false).getCount(), 5, "dirt is refused instead of voided");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeIgnoresFilter(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery).add(new ItemStack(Items.STONE));
        // Creative batteries have no filter slot, so a filter can only come from older data
        setFilter(battery, itemFilter(helper, Items.DIRT));
        helper.assertTrue(storage(battery).insert(new ItemStack(Items.STONE, 5), false).isEmpty(), "provided stone is accepted");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPriorityVariableOverridesField(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        BlockEntityIngredientBattery batteryOther = itemBattery(helper, BATTERY_OTHER);
        batteryOther.setPriorityAndChannel(5, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(networkPriority(helper, BATTERY_OTHER), Optional.of(5), "other battery in the network"))
                .thenExecute(() -> setPriority(battery, integerVariable(helper, 10)))
                .thenWaitUntil(() -> helper.assertValueEqual(networkPriority(helper, BATTERY), Optional.of(10), "priority from the variable"))
                .thenExecute(() -> {
                    helper.assertValueEqual(battery.getPriority(), 0, "priority field is unchanged");
                    helper.assertValueEqual(battery.getNetworkPriority(), 10, "network priority");
                    networkInsert(helper, new ItemStack(Items.STONE, 10));
                    helper.assertValueEqual(count(battery, Items.STONE), 10L, "stone in the battery with the variable priority");
                    helper.assertValueEqual(count(batteryOther, Items.STONE), 0L, "stone in the other battery");
                    setPriority(battery, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(networkPriority(helper, BATTERY), Optional.of(0), "priority from the field after removing the variable"))
                .thenExecute(() -> {
                    networkInsert(helper, new ItemStack(Items.DIRT, 10));
                    helper.assertValueEqual(count(batteryOther, Items.DIRT), 10L, "dirt in the other battery");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPriorityVariableWithErrorsUsesField(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        battery.setPriorityAndChannel(3, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
        setPriority(battery, itemFilter(helper, Items.STONE));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(networkPriority(helper, BATTERY), Optional.of(3), "priority from the field"))
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(networkPriority(helper, BATTERY), Optional.of(3), "priority from the field");
                    helper.assertFalse(battery.getVariables().getPriorityErrors().isEmpty(), "priority errors");
                    setPriority(battery, integerVariable(helper, -2));
                })
                .thenWaitUntil(() -> helper.assertValueEqual(networkPriority(helper, BATTERY), Optional.of(-2), "priority from the fixed variable"))
                .thenExecute(() -> helper.assertTrue(battery.getVariables().getPriorityErrors().isEmpty(), "no priority errors"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVariablesDropWhenBroken(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        setFilter(battery, itemFilter(helper, Items.STONE));
        setPriority(battery, integerVariable(helper, 4));
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        List<ItemStack> drops = GameTestsBattery.drops(helper, BATTERY);
        helper.assertValueEqual(drops.size(), 3, "dropped items");
        helper.assertValueEqual(drops.stream().filter(drop -> drop.is(RegistryEntries.BLOCK_ITEM_BATTERY.get().asItem())).count(), 1L, "dropped battery");
        helper.assertValueEqual(drops.stream().filter(drop -> drop.is(org.cyclops.integrateddynamics.RegistryEntries.ITEM_VARIABLE.get())).count(), 2L, "dropped variables");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testVariablesSaveAndLoad(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        CompoundTag emptyTag = battery.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.assertFalse(emptyTag.contains(BatteryVariables.NBT_INVENTORY), "no variables are saved");

        ItemStack filter = itemFilter(helper, Items.STONE);
        ItemStack priority = integerVariable(helper, 4);
        setFilter(battery, filter.copy());
        setPriority(battery, priority.copy());
        CompoundTag tag = battery.saveWithFullMetadata(helper.getLevel().registryAccess());
        BlockEntity loaded = BlockEntity.loadStatic(battery.getBlockPos(), battery.getBlockState(), tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded instanceof BlockEntityIngredientBattery, "loaded a battery");
        BatteryVariables variables = ((BlockEntityIngredientBattery) loaded).getVariables();
        helper.assertTrue(ItemStack.matches(variables.getInventory().getItem(BatteryVariables.SLOT_FILTER), filter), "loaded filter");
        helper.assertTrue(ItemStack.matches(variables.getInventory().getItem(BatteryVariables.SLOT_PRIORITY), priority), "loaded priority");
        helper.assertFalse(battery.getUpdateTag(helper.getLevel().registryAccess()).contains(BatteryVariables.NBT_INVENTORY), "variables are not sent to clients");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerVariableSlots(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = itemBattery(helper, BATTERY);
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        ContainerIngredientBattery container = GameTestsBatteryAbsorb.openContainer(player, battery);
        Slot filterSlot = container.getFilterSlot();
        Slot prioritySlot = container.getPrioritySlot();
        helper.assertTrue(filterSlot.isActive(), "filter slot is active");
        helper.assertFalse(filterSlot.mayPlace(new ItemStack(Items.STONE)), "stone can not be a filter");
        helper.assertFalse(prioritySlot.mayPlace(new ItemStack(Items.STONE)), "stone can not be a priority");

        // Shift-clicking fills the filter slot first
        int playerSlot = GameTestsBatteryAbsorb.playerSlotIndex(container, player, 0);
        player.getInventory().setItem(0, integerVariable(helper, 1));
        container.quickMoveStack(player, playerSlot);
        helper.assertTrue(filterSlot.hasItem(), "variable in the filter slot");
        player.getInventory().setItem(0, integerVariable(helper, 7));
        container.quickMoveStack(player, playerSlot);
        helper.assertTrue(prioritySlot.hasItem(), "variable in the priority slot");

        container.broadcastChanges();
        helper.assertFalse(container.getFilterErrors().isEmpty(), "filter errors are synced");
        helper.assertTrue(container.getPriorityErrors().isEmpty(), "no priority errors");
        battery.updateNetworkPosition();
        container.broadcastChanges();
        helper.assertValueEqual(container.getNetworkPriority(), 7, "network priority is synced");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerCreativeHasNoFilterSlot(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        ContainerIngredientBattery container = GameTestsBatteryAbsorb.openContainer(GameTestsBattery.player(helper, GameType.SURVIVAL), battery);
        helper.assertFalse(container.getFilterSlot().isActive(), "filter slot is inactive");
        helper.assertFalse(container.getFilterSlot().mayPlace(itemFilter(helper, Items.STONE)), "filter can not be placed");
        helper.assertTrue(container.getPrioritySlot().isActive(), "priority slot is active");
        helper.assertTrue(container.getPrioritySlot().mayPlace(integerVariable(helper, 1)), "priority can be placed");
        helper.succeed();
    }

}
