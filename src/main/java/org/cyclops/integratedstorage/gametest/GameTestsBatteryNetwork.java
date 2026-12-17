package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.IngredientObserver;
import org.cyclops.integrateddynamics.core.network.PositionedAddonsNetworkIngredients;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Optional;

/**
 * Tests for batteries in Integrated Dynamics networks.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryNetwork {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();

    private static void cable(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, org.cyclops.integrateddynamics.RegistryEntries.BLOCK_CABLE.value());
    }

    private static BlockEntityIngredientBattery battery(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        if (helper.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery) {
            return battery;
        }
        throw new GameTestAssertException("Expected a battery at " + pos);
    }

    @SuppressWarnings("unchecked")
    private static <T, M> IIngredientStore<T, M> store(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<T, M>) battery.getStore();
    }

    private static PartPos partPos(GameTestHelper helper, BlockPos pos) {
        return PartPos.of(helper.getLevel(), helper.absolutePos(pos), null);
    }

    private static INetwork network(GameTestHelper helper, BlockPos cablePos) {
        return NetworkHelpers.getNetwork(helper.getLevel(), helper.absolutePos(cablePos), null)
                .orElseThrow(() -> new GameTestAssertException("No network at " + cablePos));
    }

    private static <T, M> IPositionedAddonsNetworkIngredients<T, M> ingredientNetwork(GameTestHelper helper, BlockPos cablePos, IngredientComponent<T, M> component) {
        return NetworkHelpers.getIngredientNetwork(Optional.of(network(helper, cablePos)), component)
                .orElseThrow(() -> new GameTestAssertException("No ingredient network for " + component));
    }

    private static boolean hasPosition(GameTestHelper helper, BlockPos cablePos, IngredientComponent<?, ?> component, BlockPos batteryPos) {
        return ingredientNetwork(helper, cablePos, component).getPositions(IPositionedAddonsNetwork.DEFAULT_CHANNEL).contains(partPos(helper, batteryPos));
    }

    private static <T, M> long quantity(IIngredientComponentStorage<T, M> storage, T prototype, M matchCondition) {
        long quantity = 0;
        Iterator<T> it = storage.iterator(prototype, matchCondition);
        while (it.hasNext()) {
            quantity += storage.getComponent().getMatcher().getQuantity(it.next());
        }
        return quantity;
    }

    // Networks only observe on demand, like when a part reads them. The index sums as a long, while iterating saturates.
    private static long itemsInChannel(GameTestHelper helper, BlockPos cablePos, ItemStack prototype) {
        IPositionedAddonsNetworkIngredients<ItemStack, Integer> network = ingredientNetwork(helper, cablePos, IngredientComponent.ITEMSTACK);
        network.scheduleObservation();
        return network.getChannelIndex(IPositionedAddonsNetwork.DEFAULT_CHANNEL).getQuantity(prototype);
    }

    // The observer is internal to ID, but whether a position is pushed is the point of these tests
    private static boolean isPushed(IPositionedAddonsNetworkIngredients<?, ?> network, PartPos pos) {
        try {
            Method method = PositionedAddonsNetworkIngredients.class.getDeclaredMethod("getIngredientObserver");
            method.setAccessible(true);
            return ((IngredientObserver<?, ?>) method.invoke(network)).isPushed(pos);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryJoinsNetwork(GameTestHelper helper) {
        cable(helper, CABLE);
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.succeedWhen(() -> {
            helper.assertTrue(hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery is a position in the item network");
            helper.assertTrue(!hasPosition(helper, CABLE, IngredientComponent.FLUIDSTACK, BATTERY), "battery is no position in the fluid network");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryIsPushed(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isPushed(ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK), partPos(helper, BATTERY)), "battery is pushed"))
                .thenExecute(() -> store(battery).insert(new ItemStack(Items.STONE, 10), false))
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 10L, "stone in the network"))
                .thenExecute(() -> store(battery).extract(new ItemStack(Items.STONE), ItemMatch.ITEM, 4, false))
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 6L, "stone in the network after extraction"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkInsertsAndExtracts(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        store(battery).insert(new ItemStack(Items.STONE, 10), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 10L, "stone in the network"))
                .thenExecute(() -> {
                    IIngredientComponentStorage<ItemStack, Integer> channel = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    ItemStack extracted = channel.extract(new ItemStack(Items.STONE, 4), ItemMatch.ITEM, false);
                    helper.assertTrue(extracted.is(Items.STONE) && extracted.getCount() == 4, "extracted through the network: " + extracted);
                    helper.assertTrue(channel.insert(new ItemStack(Items.DIRT, 3), false).isEmpty(), "inserted through the network");
                    IIngredientStore<ItemStack, Integer> store = store(battery);
                    helper.assertValueEqual(store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM), 6L, "stone in the battery");
                    helper.assertValueEqual(store.getQuantity(new ItemStack(Items.DIRT), ItemMatch.ITEM), 3L, "dirt in the battery");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBrokenBatteryLeavesNetwork(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        store(battery).insert(new ItemStack(Items.STONE, 10), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 10L, "stone in the network"))
                .thenExecute(() -> helper.setBlock(BATTERY, Blocks.AIR))
                .thenWaitUntil(() -> {
                    helper.assertTrue(!hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery left the network");
                    helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 0L, "no stone in the network");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkSplitAndMerge(GameTestHelper helper) {
        BlockPos cableA = new BlockPos(1, 1, 2);
        BlockPos cableMiddle = new BlockPos(2, 1, 2);
        BlockPos cableB = new BlockPos(3, 1, 2);
        BlockPos batteryA = cableA.north();
        BlockPos batteryB = cableB.north();
        cable(helper, cableA);
        cable(helper, cableMiddle);
        cable(helper, cableB);
        store(battery(helper, batteryA, RegistryEntries.BLOCK_ITEM_BATTERY.get())).insert(new ItemStack(Items.STONE, 10), false);
        store(battery(helper, batteryB, RegistryEntries.BLOCK_ITEM_BATTERY.get())).insert(new ItemStack(Items.STONE, 5), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, cableA, new ItemStack(Items.STONE)), 15L, "stone in the joined network"))
                .thenExecute(() -> helper.setBlock(cableMiddle, Blocks.AIR))
                .thenWaitUntil(() -> {
                    helper.assertTrue(network(helper, cableA) != network(helper, cableB), "network was split");
                    helper.assertTrue(hasPosition(helper, cableA, IngredientComponent.ITEMSTACK, batteryA), "battery A in network A");
                    helper.assertTrue(!hasPosition(helper, cableA, IngredientComponent.ITEMSTACK, batteryB), "battery B not in network A");
                    helper.assertTrue(hasPosition(helper, cableB, IngredientComponent.ITEMSTACK, batteryB), "battery B in network B");
                    helper.assertValueEqual(itemsInChannel(helper, cableA, new ItemStack(Items.STONE)), 10L, "stone in network A");
                    helper.assertValueEqual(itemsInChannel(helper, cableB, new ItemStack(Items.STONE)), 5L, "stone in network B");
                })
                .thenExecute(() -> cable(helper, cableMiddle))
                .thenWaitUntil(() -> {
                    helper.assertTrue(network(helper, cableA) == network(helper, cableB), "networks were merged");
                    helper.assertValueEqual(itemsInChannel(helper, cableB, new ItemStack(Items.STONE)), 15L, "stone in the merged network");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBatteryInNetwork(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        store(battery).insert(new FluidStack(Fluids.WATER, 3000), false);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(hasPosition(helper, CABLE, IngredientComponent.FLUIDSTACK, BATTERY), "battery is a position in the fluid network");
                    helper.assertTrue(!hasPosition(helper, CABLE, IngredientComponent.ITEMSTACK, BATTERY), "battery is no position in the item network");
                    IIngredientComponentStorage<FluidStack, Integer> channel = ingredientNetwork(helper, CABLE, IngredientComponent.FLUIDSTACK).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertValueEqual(quantity(channel, new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID), 3000L, "water in the network");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeBatteryInNetwork(GameTestHelper helper) {
        cable(helper, CABLE);
        store(battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).insert(new ItemStack(Items.STONE), false);
        store(battery(helper, CABLE.west(), RegistryEntries.BLOCK_ITEM_BATTERY.get())).insert(new ItemStack(Items.STONE, 10), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), Integer.MAX_VALUE + 10L, "stone in the network"))
                .thenExecute(() -> {
                    IIngredientComponentStorage<ItemStack, Integer> channel = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    for (int i = 0; i < 3; i++) {
                        ItemStack extracted = channel.extract(new ItemStack(Items.STONE, 64), ItemMatch.ITEM, false);
                        helper.assertTrue(extracted.is(Items.STONE) && extracted.getCount() == 64, "extracted from the network: " + extracted);
                    }
                    helper.assertTrue(channel.getMaxQuantity() > 0, "max quantity does not overflow");
                })
                .thenSucceed();
    }

}
