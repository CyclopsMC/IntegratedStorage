package org.cyclops.integratedstorage.gametest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.battery.ContentSummarySync;
import org.cyclops.integratedstorage.core.store.CreativeIngredientStore;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBattery;

import java.util.Arrays;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.itemStore;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.place;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.player;

/**
 * Tests the content summaries of batteries, and how they are sent to clients.
 * @author rubensworks
 */
public class GameTestsContentSummary {

    private static final BlockPos POS = new BlockPos(2, 1, 2);

    @SafeVarargs
    static <T> ContentSummary summary(long used, int typeCount, IBatteryType<T, ?> type, ContentSummary.Entry<T>... entries) {
        return new ContentSummary(used, typeCount, new ContentSummary.Top<>(type, Arrays.asList(entries)));
    }

    static ContentSummary.Entry<ItemStack> item(ItemStack prototype, long quantity) {
        return new ContentSummary.Entry<>(prototype, quantity);
    }

    static ContentSummary.Entry<FluidStack> fluid(FluidStack prototype, long quantity) {
        return new ContentSummary.Entry<>(prototype, quantity);
    }

    @SuppressWarnings("unchecked")
    static IIngredientStore<FluidStack, Integer> fluidStore(BlockEntityIngredientBattery battery) {
        return (IIngredientStore<FluidStack, Integer>) battery.getStore();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        IIngredientStore<ItemStack, Integer> store = itemStore(battery);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store, new ItemStack(Items.DIRT, 30), false);
        GameTestsBattery.insert(store, new ItemStack(Items.SAND, 20), false);
        helper.assertValueEqual(battery.getContentSummary(), summary(60, 3, BatteryTypes.ITEM,
                item(new ItemStack(Items.DIRT), 30), item(new ItemStack(Items.SAND), 20), item(new ItemStack(Items.STONE), 10)), "summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_FLUID_BATTERY.get()));
        IIngredientStore<FluidStack, Integer> store = fluidStore(battery);
        GameTestsBattery.insert(store, new FluidStack(Fluids.LAVA, 1000), false);
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 3000), false);
        helper.assertValueEqual(battery.getContentSummary(), summary(4000, 2, BatteryTypes.FLUID,
                fluid(new FluidStack(Fluids.WATER, 1), 3000), fluid(new FluidStack(Fluids.LAVA, 1), 1000)), "summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCreativeSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get()));
        CreativeIngredientStore<ItemStack, Integer> store = GameTestsBattery.creativeStore(battery);
        store.add(new ItemStack(Items.STONE));
        store.add(new ItemStack(Items.DIRT));
        helper.assertValueEqual(battery.getContentSummary(), summary(Long.MAX_VALUE, 2, BatteryTypes.ITEM,
                item(new ItemStack(Items.STONE), Integer.MAX_VALUE), item(new ItemStack(Items.DIRT), Integer.MAX_VALUE)), "summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testSummaryIsCachedUntilModified(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        IIngredientStore<ItemStack, Integer> store = itemStore(battery);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        ContentSummary summary = battery.getContentSummary();
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), true);
        helper.assertTrue(battery.getContentSummary() == summary, "same summary without modifications");
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        helper.assertTrue(battery.getContentSummary() != summary, "new summary after a modification");
        helper.assertValueEqual(battery.getContentSummary().used(), 20L, "used");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testUpdateTag(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(itemStore(battery), new ItemStack(Items.STONE, 10), false);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag tag = battery.getUpdateTag(registries);
        helper.assertTrue(tag.contains(BlockEntityIngredientBattery.NBT_CONTENT_SUMMARY), "update tag has the summary");
        helper.assertFalse(battery.saveWithoutMetadata(registries).contains(BlockEntityIngredientBattery.NBT_CONTENT_SUMMARY), "saved tag has no summary");

        // Like a battery on the client, which has no store
        BlockEntityIngredientBattery received = new BlockEntityIngredientBattery(battery.getType(), battery.getBlockPos(), battery.getBlockState());
        received.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
        helper.assertValueEqual(received.getContentSummary(), battery.getContentSummary(), "received summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testCodecs(GameTestHelper helper) {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 3);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Sword"));
        ContentSummary items = summary(65, 2, BatteryTypes.ITEM, item(new ItemStack(Items.STONE), 64), item(sword, 1));
        ContentSummary fluids = summary(3000, 1, BatteryTypes.FLUID, fluid(new FluidStack(Fluids.WATER, 1), 3000));

        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        for (ContentSummary summary : new ContentSummary[]{items, fluids, ContentSummary.EMPTY}) {
            Tag tag = ContentSummary.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), summary).getOrThrow();
            helper.assertValueEqual(ContentSummary.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).getOrThrow(), summary, "codec");

            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            ContentSummary.STREAM_CODEC.encode(buf, summary);
            helper.assertValueEqual(ContentSummary.STREAM_CODEC.decode(buf), summary, "stream codec");
        }
        helper.assertFalse(items.equals(summary(65, 2, BatteryTypes.ITEM, item(new ItemStack(Items.STONE), 64), item(new ItemStack(Items.DIAMOND_SWORD), 1))),
                "components are compared");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemComponentHasTopEntries(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(itemStore(battery), new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(itemStore(battery), new ItemStack(Items.DIRT, 20), false);
        ItemStack itemStack = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.writeToItem(itemStack);
        helper.assertValueEqual(itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY), summary(30, 2, BatteryTypes.ITEM,
                item(new ItemStack(Items.DIRT), 20), item(new ItemStack(Items.STONE), 10)), "item summary");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testContainerSummary(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        GameTestsBattery.insert(itemStore(battery), new ItemStack(Items.STONE, 10), false);
        ContainerIngredientBattery container = new ContainerIngredientBattery(0, player(helper, GameType.SURVIVAL).getInventory(), battery);
        container.broadcastChanges();
        helper.assertValueEqual(container.getContentSummary(), battery.getContentSummary(), "container summary");
        helper.assertValueEqual(container.getUsed(), 10L, "used");
        helper.assertValueEqual(container.getTypeCount(), 1, "type count");

        GameTestsBattery.insert(itemStore(battery), new ItemStack(Items.DIRT, 1), false);
        container.broadcastChanges();
        helper.assertValueEqual(container.getContentSummary(), battery.getContentSummary(), "exact container summary after a small change");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = 200)
    public void testSyncSendsVisibleChanges(GameTestHelper helper) {
        BlockEntityIngredientBattery battery = place(helper, POS, new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
        IIngredientStore<ItemStack, Integer> store = itemStore(battery);
        long capacity = battery.getCapacity();
        int small = (int) (capacity * ContentSummarySync.MIN_CHANGE / 2);
        int wait = ContentSummarySync.INTERVAL_TICKS + 1;
        helper.startSequence()
                .thenExecute(() -> GameTestsBattery.insert(store, new ItemStack(Items.STONE, 1000), false))
                .thenExecuteAfter(wait, () -> helper.assertValueEqual(battery.getContentSummarySync().getSent(), battery.getContentSummary(), "sent after inserting"))
                .thenExecute(() -> GameTestsBattery.insert(store, new ItemStack(Items.STONE, small), false))
                .thenExecuteAfter(wait, () -> helper.assertValueEqual(battery.getContentSummarySync().getSent().used(), 1000L, "small change is not sent"))
                .thenExecute(() -> GameTestsBattery.insert(store, new ItemStack(Items.DIRT, 1), false))
                .thenExecuteAfter(wait, () -> helper.assertValueEqual(battery.getContentSummarySync().getSent(), battery.getContentSummary(), "sent after a new type"))
                .thenSucceed();
    }

}
