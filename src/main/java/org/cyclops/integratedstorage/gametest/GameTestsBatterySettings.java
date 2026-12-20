package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.api.part.PrioritizedPartPos;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;
import org.cyclops.integratedstorage.network.IngredientBatteryNetworkElement;

import java.util.Optional;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.ingredientNetwork;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.network;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.partPos;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.store;

/**
 * Tests for the priority and channel of batteries, and their gui.
 * @author rubensworks
 */
public class GameTestsBatterySettings {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();
    private static final BlockPos BATTERY_OTHER = CABLE.west();
    private static final int CHANNEL = 3;

    private static IPositionedAddonsNetworkIngredients<ItemStack, Integer> itemNetwork(GameTestHelper helper) {
        return ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK);
    }

    private static long itemsInChannel(GameTestHelper helper, int channel, ItemStack prototype) {
        IPositionedAddonsNetworkIngredients<ItemStack, Integer> network = itemNetwork(helper);
        network.scheduleObservation();
        return network.getChannelIndex(channel).getQuantity(prototype);
    }

    private static Optional<PrioritizedPartPos> position(GameTestHelper helper, int channel, BlockPos batteryPos) {
        PartPos pos = partPos(helper, batteryPos);
        return itemNetwork(helper).getPrioritizedPositions(channel).stream()
                .filter(prioritizedPos -> prioritizedPos.getPartPos().equals(pos))
                .findFirst();
    }

    private static long batteryElements(GameTestHelper helper) {
        return network(helper, CABLE).getElements().stream().filter(e -> e instanceof IngredientBatteryNetworkElement).count();
    }

    private static long stone(BlockEntityIngredientBattery battery) {
        IIngredientStore<ItemStack, Integer> store = store(battery);
        return store.getQuantity(new ItemStack(Items.STONE), ItemMatch.ITEM);
    }

    // Like a server player opening the container, which initializes its values
    private static ContainerIngredientBattery openContainer(GameTestHelper helper, BlockEntityIngredientBattery battery) {
        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        ContainerIngredientBattery container = new ContainerIngredientBattery(0, player.getInventory(), battery);
        container.addSlotListener(new ContainerListener() {
            @Override
            public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack itemStack) {
            }

            @Override
            public void dataChanged(AbstractContainerMenu menu, int id, int value) {
            }
        });
        return container;
    }

    private static ItemStack itemWithSettings(int priority, int channel) {
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        itemStack.set(RegistryEntries.COMPONENT_PRIORITY, priority);
        itemStack.set(RegistryEntries.COMPONENT_CHANNEL, channel);
        return itemStack;
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDefaultSettings(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.assertValueEqual(battery.getPriority(), 0, "priority");
        helper.assertValueEqual(battery.getChannel(), IPositionedAddonsNetwork.DEFAULT_CHANNEL, "channel");
        helper.succeedWhen(() -> helper.assertValueEqual(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).map(PrioritizedPartPos::getPriority), Optional.of(0), "position on the default channel"));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testChannelChangeMovesContents(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, new ItemStack(Items.STONE)), 10L, "stone on the default channel"))
                .thenExecute(() -> battery.setPriorityAndChannel(0, CHANNEL))
                .thenWaitUntil(() -> {
                    helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).isEmpty(), "no position on the default channel");
                    helper.assertTrue(position(helper, CHANNEL, BATTERY).isPresent(), "position on the new channel");
                    helper.assertValueEqual(itemsInChannel(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, new ItemStack(Items.STONE)), 0L, "stone on the default channel");
                    helper.assertValueEqual(itemsInChannel(helper, CHANNEL, new ItemStack(Items.STONE)), 10L, "stone on the new channel");
                    helper.assertValueEqual(batteryElements(helper), 1L, "battery elements in the network");
                })
                .thenExecute(() -> battery.setPriorityAndChannel(0, IPositionedAddonsNetwork.DEFAULT_CHANNEL))
                .thenWaitUntil(() -> {
                    helper.assertValueEqual(itemsInChannel(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, new ItemStack(Items.STONE)), 10L, "stone back on the default channel");
                    helper.assertValueEqual(itemsInChannel(helper, CHANNEL, new ItemStack(Items.STONE)), 0L, "stone on the old channel");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPriorityChangeOrdersInsertion(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        BlockEntityIngredientBattery batteryOther = battery(helper, BATTERY_OTHER, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY_OTHER).isPresent(), "both batteries in the network"))
                .thenExecute(() -> {
                    battery.setPriorityAndChannel(5, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertValueEqual(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).map(PrioritizedPartPos::getPriority), Optional.of(5), "new priority in the network");
                    itemNetwork(helper).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL).insert(new ItemStack(Items.STONE, 10), false);
                    helper.assertValueEqual(stone(battery), 10L, "stone in the prioritized battery");
                    helper.assertValueEqual(stone(batteryOther), 0L, "stone in the other battery");

                    batteryOther.setPriorityAndChannel(10, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    itemNetwork(helper).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL).insert(new ItemStack(Items.STONE, 4), false);
                    helper.assertValueEqual(stone(battery), 10L, "stone in the battery after reprioritizing");
                    helper.assertValueEqual(stone(batteryOther), 4L, "stone in the reprioritized battery");
                    helper.assertValueEqual(batteryElements(helper), 2L, "battery elements in the network");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPriorityOrdersExtraction(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        BlockEntityIngredientBattery batteryOther = battery(helper, BATTERY_OTHER, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store(batteryOther), new ItemStack(Items.STONE, 10), false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY_OTHER).isPresent(), "both batteries in the network"))
                .thenExecute(() -> batteryOther.setPriorityAndChannel(5, IPositionedAddonsNetwork.DEFAULT_CHANNEL))
                // The network finds what to extract through its index
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, new ItemStack(Items.STONE)), 20L, "stone in the network"))
                .thenExecute(() -> {
                    ItemStack extracted = itemNetwork(helper).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL)
                            .extract(new ItemStack(Items.STONE, 4), ItemMatch.EXACT, false);
                    helper.assertValueEqual(extracted.getCount(), 4, "extracted stone");
                    helper.assertValueEqual(stone(batteryOther), 6L, "stone taken from the prioritized battery");
                    helper.assertValueEqual(stone(battery), 10L, "stone in the other battery");

                    extracted = itemNetwork(helper).getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL)
                            .extract(new ItemStack(Items.STONE, 8), ItemMatch.EXACT, false);
                    helper.assertValueEqual(extracted.getCount(), 8, "extracted stone from both");
                    helper.assertValueEqual(stone(batteryOther), 0L, "prioritized battery emptied first");
                    helper.assertValueEqual(stone(battery), 8L, "rest taken from the other battery");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testUnchangedSettingsKeepPosition(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).isPresent(), "battery in the network"))
                .thenExecute(() -> {
                    PrioritizedPartPos before = position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).orElseThrow();
                    battery.setPriorityAndChannel(0, IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).orElseThrow() == before, "position is not re-added");
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsWithoutNetwork(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.setPriorityAndChannel(2, CHANNEL);
        helper.assertValueEqual(battery.getPriority(), 2, "priority");
        helper.assertValueEqual(battery.getChannel(), CHANNEL, "channel");
        // Connecting a cable afterwards uses the settings
        cable(helper, CABLE);
        helper.succeedWhen(() -> helper.assertValueEqual(position(helper, CHANNEL, BATTERY).map(PrioritizedPartPos::getPriority), Optional.of(2), "position on the channel"));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSaveAndLoad(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.setPriorityAndChannel(-4, CHANNEL);
        CompoundTag tag = battery.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.assertValueEqual(tag.getInt(BlockEntityIngredientBattery.NBT_PRIORITY).orElseThrow(), -4, "saved priority");
        helper.assertValueEqual(tag.getInt(BlockEntityIngredientBattery.NBT_CHANNEL).orElseThrow(), CHANNEL, "saved channel");
        BlockEntity loaded = BlockEntity.loadStatic(battery.getBlockPos(), battery.getBlockState(), tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded instanceof BlockEntityIngredientBattery, "loaded a battery");
        helper.assertValueEqual(((BlockEntityIngredientBattery) loaded).getPriority(), -4, "loaded priority");
        helper.assertValueEqual(((BlockEntityIngredientBattery) loaded).getChannel(), CHANNEL, "loaded channel");

        BlockEntityIngredientBattery defaultBattery = battery(helper, BATTERY_OTHER, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        CompoundTag defaultTag = defaultBattery.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(!defaultTag.contains(BlockEntityIngredientBattery.NBT_PRIORITY) && !defaultTag.contains(BlockEntityIngredientBattery.NBT_CHANNEL), "default settings are not saved");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSurviveBreaking(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setPriorityAndChannel(7, CHANNEL);
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        ItemStack drop = GameTestsBattery.singleDrop(helper, BATTERY);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_PRIORITY), 7, "priority of the item");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CHANNEL), CHANNEL, "channel of the item");

        cable(helper, CABLE);
        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, BATTERY_OTHER, drop);
        helper.assertValueEqual(placed.getPriority(), 7, "priority of the placed battery");
        helper.assertValueEqual(placed.getChannel(), CHANNEL, "channel of the placed battery");
        helper.succeedWhen(() -> {
            helper.assertValueEqual(position(helper, CHANNEL, BATTERY_OTHER).map(PrioritizedPartPos::getPriority), Optional.of(7), "position of the placed battery");
            helper.assertValueEqual(itemsInChannel(helper, CHANNEL, new ItemStack(Items.STONE)), 10L, "stone on the channel");
        });
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSurviveBreakingEmpty(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, itemWithSettings(1, CHANNEL));
        helper.assertValueEqual(battery.getPriority(), 1, "priority of the placed battery");
        helper.assertValueEqual(battery.getChannel(), CHANNEL, "channel of the placed battery");
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        ItemStack drop = GameTestsBattery.singleDrop(helper, BATTERY);
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_PRIORITY), 1, "priority of the item");
        helper.assertValueEqual(drop.get(RegistryEntries.COMPONENT_CHANNEL), CHANNEL, "channel of the item");
        helper.assertTrue(!drop.has(RegistryEntries.COMPONENT_STORE_ID), "empty item has no store");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSettingsSurviveCopying(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        battery.setPriorityAndChannel(7, CHANNEL);

        // Like a battery that is copied with pick block in creative mode
        ItemStack copy = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.saveToItem(battery, copy);
        helper.assertValueEqual(copy.get(RegistryEntries.COMPONENT_PRIORITY), 7, "priority of the item");
        helper.assertValueEqual(copy.get(RegistryEntries.COMPONENT_CHANNEL), CHANNEL, "channel of the item");
        TypedEntityData<?> typedData = copy.get(DataComponents.BLOCK_ENTITY_DATA);
        CompoundTag blockEntityData = typedData == null ? new CompoundTag() : typedData.copyTagWithoutId();
        for (String key : new String[]{BlockEntityIngredientBattery.NBT_PRIORITY, BlockEntityIngredientBattery.NBT_CHANNEL, BlockEntityIngredientBattery.NBT_STORE_ID, BlockEntityIngredientBattery.NBT_CAPACITY}) {
            helper.assertFalse(blockEntityData.contains(key), "no " + key + " in the block entity data");
        }

        BlockEntityIngredientBattery placed = GameTestsBattery.place(helper, BATTERY_OTHER, copy);
        helper.assertValueEqual(placed.getPriority(), 7, "priority of the placed battery");
        helper.assertValueEqual(placed.getChannel(), CHANNEL, "channel of the placed battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testDefaultSettingsAreNotWrittenToItems(GameTestHelper helper) {
        GameTestsBattery.place(helper, BATTERY, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.breakBlock(helper, BATTERY, GameType.SURVIVAL);
        ItemStack drop = GameTestsBattery.singleDrop(helper, BATTERY);
        helper.assertTrue(!drop.has(RegistryEntries.COMPONENT_PRIORITY), "no priority on the item");
        helper.assertTrue(!drop.has(RegistryEntries.COMPONENT_CHANNEL), "no channel on the item");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickOpensGui(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        BlockPos absolutePos = helper.absolutePos(BATTERY);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);

        FakePlayer player = GameTestsBattery.player(helper, GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        helper.assertValueEqual(battery.getBlockState().useWithoutItem(helper.getLevel(), player, hit), InteractionResult.PASS, "sneaking passes");
        player.setShiftKeyDown(false);
        helper.assertValueEqual(battery.getBlockState().useWithoutItem(helper.getLevel(), player, hit), InteractionResult.SUCCESS, "using succeeds");

        // Fake players do not open menus, and mock players can not receive the packet, so the parts are tested instead
        MenuProvider menuProvider = battery.getBlockState().getMenuProvider(helper.getLevel(), absolutePos);
        helper.assertTrue(menuProvider == battery, "battery is the menu provider");
        helper.assertValueEqual(menuProvider.getDisplayName(), battery.getBlockState().getBlock().getName(), "menu title");
        helper.assertTrue(menuProvider.createMenu(0, player.getInventory(), player) instanceof ContainerIngredientBattery, "battery menu");
        RegistryFriendlyByteBuf packetBuffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        ((BlockIngredientBattery) battery.getBlockState().getBlock()).writeExtraGuiData(packetBuffer, helper.getLevel(), player, absolutePos, hit);
        ContainerIngredientBattery clientContainer = new ContainerIngredientBattery(0, player.getInventory(), packetBuffer);
        helper.assertTrue(clientContainer.getBatteryType() == BatteryTypes.ITEM, "battery type of the client menu");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        GameTestsBattery.insert(store(battery), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store(battery), new ItemStack(Items.DIRT, 5), false);
        ContainerIngredientBattery container = openContainer(helper, battery);
        container.broadcastChanges();
        helper.assertValueEqual(container.getUsed(), store(battery).getUsed(), "used");
        helper.assertValueEqual(container.getCapacity(), (long) GeneralConfig.itemBatteryCapacity, "capacity");
        helper.assertValueEqual(container.getTypeCount(), 2, "type count");

        GameTestsBattery.insert(store(battery), new ItemStack(Items.GLASS, 1), false);
        container.broadcastChanges();
        helper.assertValueEqual(container.getUsed(), store(battery).getUsed(), "used after inserting");
        helper.assertValueEqual(container.getTypeCount(), 3, "type count after inserting");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerCreativeSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        ContainerIngredientBattery container = openContainer(helper, battery);
        container.broadcastChanges();
        helper.assertValueEqual(container.getCapacity(), Long.MAX_VALUE, "capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerChangesSettings(GameTestHelper helper) {
        cable(helper, CABLE);
        BlockEntityIngredientBattery battery = battery(helper, BATTERY, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        ContainerIngredientBattery container = openContainer(helper, battery);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(position(helper, IPositionedAddonsNetwork.DEFAULT_CHANNEL, BATTERY).isPresent(), "battery in the network"))
                .thenExecute(() -> {
                    helper.assertValueEqual(container.getPriority(), 0, "initial priority");
                    helper.assertValueEqual(container.getChannel(), IPositionedAddonsNetwork.DEFAULT_CHANNEL, "initial channel");
                    // Like the value packets that the gui sends on closing
                    ValueNotifierHelpers.setValue(container, container.getPriorityValueId(), 6);
                    container.onUpdate(container.getPriorityValueId(), container.getValue(container.getPriorityValueId()));
                    ValueNotifierHelpers.setValue(container, container.getChannelValueId(), CHANNEL);
                    container.onUpdate(container.getChannelValueId(), container.getValue(container.getChannelValueId()));
                    helper.assertValueEqual(battery.getPriority(), 6, "priority");
                    helper.assertValueEqual(battery.getChannel(), CHANNEL, "channel");
                    helper.assertValueEqual(position(helper, CHANNEL, BATTERY).map(PrioritizedPartPos::getPriority), Optional.of(6), "position on the new channel");
                })
                .thenSucceed();
    }

}
