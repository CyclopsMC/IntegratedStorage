package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Direction;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.INetworkElementProvider;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonNetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.api.part.IPartType;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.IngredientObserver;
import org.cyclops.integrateddynamics.core.network.PositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.core.network.diagnostics.NetworkDiagnostics;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tests for batteries in Integrated Dynamics networks.
 * @author rubensworks
 */
public class GameTestsBatteryNetwork {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();

    static void cable(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, org.cyclops.integrateddynamics.RegistryEntries.BLOCK_CABLE.value());
    }

    static BlockEntityIngredientBattery battery(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof BlockEntityIngredientBattery battery) {
            return battery;
        }
        throw new GameTestAssertException(Component.literal("Expected a battery at " + pos), (int) helper.getTick());
    }

    @SuppressWarnings("unchecked")
    static <T, M> IIngredientStore<T, M> store(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<T, M>) battery.getStore();
    }

    static PartPos partPos(GameTestHelper helper, BlockPos pos) {
        return PartPos.of(helper.getLevel(), helper.absolutePos(pos), null);
    }

    static INetwork network(GameTestHelper helper, BlockPos cablePos) {
        return NetworkHelpers.getNetwork(helper.getLevel(), helper.absolutePos(cablePos), null)
                .orElseThrow(() -> new GameTestAssertException(Component.literal("No network at " + cablePos), (int) helper.getTick()));
    }

    static <T, M> IPositionedAddonsNetworkIngredients<T, M> ingredientNetwork(GameTestHelper helper, BlockPos cablePos, IngredientComponent<T, M> component) {
        return NetworkHelpers.getIngredientNetwork(Optional.of(network(helper, cablePos)), component)
                .orElseThrow(() -> new GameTestAssertException(Component.literal("No ingredient network for " + component), (int) helper.getTick()));
    }

    static boolean hasPosition(GameTestHelper helper, BlockPos cablePos, IngredientComponent<?, ?> component, BlockPos batteryPos) {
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
    static long itemsInChannel(GameTestHelper helper, BlockPos cablePos, ItemStack prototype) {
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
    public void testBatteryHasDiagnosticsObserverTiming(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        UUID measurement = NetworkDiagnostics.getInstance().startMeasurementWithoutPlayer("integratedstorage_battery_" + UUID.randomUUID(), 1);
        helper.onEachTick(() -> {
            GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE), false);
            NetworkHelpers.getIngredientNetwork(NetworkHelpers.getNetwork(helper.getLevel(), helper.absolutePos(CABLE), null), IngredientComponent.ITEMSTACK)
                    .ifPresent(IPositionedAddonsNetworkIngredients::scheduleObservation);
        });
        helper.succeedWhen(() -> {
            // This is what network diagnostics show per observed position
            Long duration = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK).getLastSecondDurationIndex().get(partPos(helper, BATTERY));
            helper.assertTrue(duration != null && duration > 0, "battery has an observer timing at its position");
            NetworkDiagnostics.getInstance().clearMeasurement(measurement);
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryIsPushed(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isPushed(ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK), partPos(helper, BATTERY)), "battery is pushed"))
                .thenExecute(() -> GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false))
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 10L, "stone in the network"))
                .thenExecute(() -> GameTestsBattery.extract(store(battery), new ItemStack(Items.STONE), ItemMatch.ITEM, 4, false))
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 6L, "stone in the network after extraction"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkInsertsAndExtracts(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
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
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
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
        GameTestsBattery.insert(store(battery(helper, batteryA, RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store(battery(helper, batteryB, RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 5), false);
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

    private static List<Integer> storesOwnedBy(GameTestHelper helper, BlockPos pos) {
        StoreOwner owner = GameTestsBattery.owner(helper, pos);
        return GameTestsBattery.manager().getRegistry().getStores().int2ObjectEntrySet().stream()
                .filter(entry -> entry.getValue().owner().equals(owner))
                .map(Int2ObjectMap.Entry::getIntKey)
                .toList();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlacingItemsInNetworkCreatesNoExtraStores(GameTestHelper helper) {
        BlockPos cableB = new BlockPos(6, 1, 6);
        BlockPos batteryB = cableB.east();
        cable(helper, CABLE);
        cable(helper, cableB);
        BlockEntityIngredientBattery source = GameTestsBattery.place(helper, batteryB, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(source), new ItemStack(Items.STONE, 10), false);
        int id = source.getStoreId();
        GameTestsBattery.breakBlock(helper, batteryB, GameType.SURVIVAL);
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, BATTERY, GameTestsBattery.singleDrop(helper, batteryB));
        helper.assertValueEqual(placed.getStoreId(), id, "store of the item");
        helper.assertValueEqual(storesOwnedBy(helper, BATTERY), List.of(id), "stores owned by the placed battery");
        helper.assertValueEqual(storesOwnedBy(helper, batteryB), List.of(), "stores owned by the broken battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlacedFilledItemIsInNetwork(GameTestHelper helper) {
        BlockPos sourcePos = new BlockPos(6, 1, 6);
        BlockEntityIngredientBattery source = GameTestsBattery.place(helper, sourcePos, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(source), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.breakBlock(helper, sourcePos, GameType.SURVIVAL);
        cable(helper, CABLE);
        GameTestsBattery.place(helper, BATTERY, GameTestsBattery.singleDrop(helper, sourcePos));
        helper.succeedWhen(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), 10L, "stone in the network"));
    }

    // Interfaces are how Integrated Tunnels adds storage blocks to a network, placed here like a player does
    private static void placeItemInterface(GameTestHelper helper, BlockPos clickedPos, Direction clickedFace) {
        IPartType<?, ?> partType = PartTypes.REGISTRY.getPartType(Identifier.parse("integratedtunnels:interface_item"));
        ItemStack itemStack = new ItemStack(partType.getItem());
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, itemStack);
        BlockPos absolutePos = helper.absolutePos(clickedPos);
        Vec3 hit = Vec3.atCenterOf(absolutePos).relative(clickedFace, 0.5);
        itemStack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, clickedFace, absolutePos, false)));
    }

    private static void assertCountedOnce(GameTestHelper helper, BlockPos cablePos) {
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(itemsInChannel(helper, cablePos, new ItemStack(Items.STONE)) >= 10L, "stone in the network"))
                .thenIdle(40)
                .thenExecute(() -> helper.assertValueEqual(itemsInChannel(helper, cablePos, new ItemStack(Items.STONE)), 10L, "stone in the network"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInterfacePlacedOnCableCountsOnce(GameTestHelper helper) {
        cable(helper, CABLE);
        GameTestsBattery.insert(store(battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 10), false);
        placeItemInterface(helper, CABLE, Direction.EAST);
        assertCountedOnce(helper, CABLE);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInterfaceToConnectedBatteryCountsOnce(GameTestHelper helper) {
        BlockPos cableWithInterface = BATTERY.south();
        cable(helper, CABLE);
        cable(helper, CABLE.south());
        cable(helper, cableWithInterface);
        GameTestsBattery.insert(store(battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 10), false);
        placeItemInterface(helper, cableWithInterface, Direction.NORTH);
        assertCountedOnce(helper, CABLE);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInterfacePlacedOnBatteryCountsOnce(GameTestHelper helper) {
        cable(helper, CABLE);
        GameTestsBattery.insert(store(battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 10), false);
        placeItemInterface(helper, BATTERY, Direction.WEST);
        assertCountedOnce(helper, CABLE);
    }

    private static IPositionedAddonNetworkElement positionedAddonElement(GameTestHelper helper, BlockPos pos) {
        BlockPos absolutePos = helper.absolutePos(pos);
        INetworkElementProvider provider = helper.getLevel().getCapability(org.cyclops.integrateddynamics.Capabilities.NetworkElementProvider.BLOCK, absolutePos, null);
        if (provider == null) {
            throw new GameTestAssertException(Component.literal("No network element provider at " + pos), (int) helper.getTick());
        }
        return provider.createNetworkElements(helper.getLevel(), absolutePos).stream()
                .filter(element -> element instanceof IPositionedAddonNetworkElement)
                .map(element -> (IPositionedAddonNetworkElement) element)
                .findFirst()
                .orElseThrow(() -> new GameTestAssertException(Component.literal("No positioned addon element at " + pos), (int) helper.getTick()));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryPositionedInOwnNetworkOnly(GameTestHelper helper) {
        cable(helper, CABLE);
        cable(helper, CABLE.west(2));
        battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> {
                    IPositionedAddonNetworkElement element = positionedAddonElement(helper, BATTERY);
                    helper.assertTrue(element.isPositionedIn(ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK)), "battery is positioned in its item network");
                    helper.assertFalse(element.isPositionedIn(ingredientNetwork(helper, CABLE, IngredientComponent.FLUIDSTACK)), "battery is not positioned in the fluid network");
                    helper.assertFalse(element.isPositionedIn(ingredientNetwork(helper, CABLE.west(2), IngredientComponent.ITEMSTACK)), "battery is not positioned in another network");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBatteryInNetwork(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY.get());
        GameTestsBattery.insert(store(battery), new FluidStack(Fluids.WATER, 3000), false);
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
        GameTestsBattery.<ItemStack, Integer>creativeStore(battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get())).add(new ItemStack(Items.STONE));
        GameTestsBattery.insert(store(battery(helper, CABLE.west(), RegistryEntries.BLOCK_ITEM_BATTERY.get())), new ItemStack(Items.STONE, 10), false);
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
