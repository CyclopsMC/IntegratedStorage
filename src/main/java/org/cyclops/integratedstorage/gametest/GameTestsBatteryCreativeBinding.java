package org.cyclops.integratedstorage.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.battery;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.cable;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.ingredientNetwork;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.itemsInChannel;
import static org.cyclops.integratedstorage.gametest.GameTestsBatteryNetwork.store;

/**
 * Tests for binding creative batteries to the ingredient of a held item.
 * @author rubensworks
 */
@GameTestHolder(Reference.MOD_ID)
@PrefixGameTestTemplate(false)
public class GameTestsBatteryCreativeBinding {

    public static final String TEMPLATE_EMPTY = "empty10";
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos BATTERY = CABLE.east();

    private static class RecordingPlayer extends FakePlayer {
        private final List<Component> messages = new ArrayList<>();

        public RecordingPlayer(ServerLevel level, GameType gameType) {
            super(level, new GameProfile(UUID.randomUUID(), "integratedstorage_test"));
            setGameMode(gameType);
        }

        @Override
        public void displayClientMessage(Component message, boolean actionBar) {
            messages.add(message);
        }
    }

    // Like a player that right-clicks with the given item in the main hand
    private static InteractionResult rightClick(GameTestHelper helper, RecordingPlayer player, BlockPos pos, ItemStack heldItem) {
        BlockPos absolutePos = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, heldItem);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
        return player.gameMode.useItemOn(player, helper.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND), InteractionHand.MAIN_HAND, hit);
    }

    private static RecordingPlayer player(GameTestHelper helper, GameType gameType) {
        return new RecordingPlayer(helper.getLevel(), gameType);
    }

    private static Component provided(String key, Component name) {
        return Component.translatable("general.integratedstorage.battery." + key, name);
    }

    private static IIngredientStore<ItemStack, Integer> itemStore(GameTestHelper helper, Block block) {
        return store(battery(helper, BATTERY, block));
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickTogglesHeldItem(GameTestHelper helper) {
        cable(helper, CABLE);
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        ItemStack named = new ItemStack(Items.STONE, 5);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Special"));
        RecordingPlayer player = player(helper, GameType.CREATIVE);

        helper.assertTrue(rightClick(helper, player, BATTERY, named.copy()).consumesAction(), "binding consumes the click");
        helper.assertTrue(ItemStack.isSameItemSameComponents(player.getMainHandItem(), named)
                && player.getMainHandItem().getCount() == 5, "held item is unchanged");
        helper.assertValueEqual(player.messages, List.of(provided("provided", Component.literal("Special"))), "messages");
        helper.assertValueEqual(store.getTypeCount(), 1, "types");
        helper.assertTrue(store.contains(named.copyWithCount(1), ItemMatch.ITEM | ItemMatch.DATA), "named stone is provided");
        helper.assertFalse(store.contains(new ItemStack(Items.STONE), ItemMatch.ITEM | ItemMatch.DATA), "plain stone is not provided");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, named.copyWithCount(1)), (long) Integer.MAX_VALUE, "named stone in the network"))
                .thenExecute(() -> {
                    player.messages.clear();
                    helper.assertTrue(rightClick(helper, player, BATTERY, named.copy()).consumesAction(), "unbinding consumes the click");
                    helper.assertValueEqual(player.messages, List.of(provided("not_provided", Component.literal("Special"))), "messages");
                    helper.assertValueEqual(store.getTypeCount(), 0, "types");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, named.copyWithCount(1)), 0L, "named stone left the network"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickBindsFluidOfContainer(GameTestHelper helper) {
        IIngredientStore<FluidStack, Integer> store = store(battery(helper, BATTERY, RegistryEntries.BLOCK_FLUID_BATTERY_CREATIVE.get()));
        RecordingPlayer player = player(helper, GameType.CREATIVE);

        helper.assertTrue(rightClick(helper, player, BATTERY, new ItemStack(Items.WATER_BUCKET)).consumesAction(), "binding consumes the click");
        helper.assertValueEqual(player.getMainHandItem().getItem(), Items.WATER_BUCKET, "bucket is not emptied");
        helper.assertValueEqual(player.messages, List.of(provided("provided", new FluidStack(Fluids.WATER, 1).getHoverName())), "messages");
        helper.assertValueEqual(store.extract(new FluidStack(Fluids.WATER, 1), FluidMatch.FLUID, 5000, true).getAmount(), 5000, "water is provided");

        player.messages.clear();
        rightClick(helper, player, BATTERY, new ItemStack(Items.BUCKET));
        helper.assertValueEqual(player.messages, List.of(), "an empty bucket does not bind");
        helper.assertValueEqual(store.getTypeCount(), 1, "types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickInSurvivalDoesNotBind(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        RecordingPlayer player = player(helper, GameType.SURVIVAL);
        helper.assertValueEqual(rightClick(helper, player, BATTERY, new ItemStack(Items.STONE, 5)), InteractionResult.SUCCESS, "opens the gui");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 5, "held item is unchanged");
        helper.assertValueEqual(store.getTypeCount(), 0, "types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickOnNormalBatteryDoesNotBind(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY.get());
        RecordingPlayer player = player(helper, GameType.CREATIVE);
        helper.assertValueEqual(rightClick(helper, player, BATTERY, new ItemStack(Items.STONE, 5)), InteractionResult.SUCCESS, "opens the gui");
        helper.assertValueEqual(store.getTypeCount(), 0, "types");
        helper.assertValueEqual(player.messages, List.of(), "messages");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickWithEmptyHandOpensGui(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        RecordingPlayer player = player(helper, GameType.CREATIVE);
        helper.assertValueEqual(rightClick(helper, player, BATTERY, ItemStack.EMPTY), InteractionResult.SUCCESS, "opens the gui");
        helper.assertValueEqual(store.getTypeCount(), 0, "types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testRightClickWithBatteryHoldingStoreDoesNotBind(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        ItemStack battery = new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get());
        battery.set(RegistryEntries.COMPONENT_STORE_ID, 12345);
        RecordingPlayer player = player(helper, GameType.CREATIVE);
        rightClick(helper, player, BATTERY, battery);
        helper.assertValueEqual(store.getTypeCount(), 0, "types");
        helper.assertValueEqual(player.messages, List.of(), "messages");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testInsertsDoNotBind(GameTestHelper helper) {
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        helper.assertValueEqual(store.insert(new ItemStack(Items.DIRT, 3), false).getCount(), 3, "unknown type is refused");
        helper.assertValueEqual(store.getTypeCount(), 0, "types");

        RecordingPlayer player = player(helper, GameType.CREATIVE);
        rightClick(helper, player, BATTERY, new ItemStack(Items.STONE));
        helper.assertTrue(store.insert(new ItemStack(Items.STONE, 3), false).isEmpty(), "provided type is voided");
        helper.assertValueEqual(store.insert(new ItemStack(Items.DIRT, 3), false).getCount(), 3, "unknown type is still refused");
        helper.assertValueEqual(store.getTypeCount(), 1, "types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNetworkInsertsOnlyVoidProvidedTypes(GameTestHelper helper) {
        cable(helper, CABLE);
        IIngredientStore<ItemStack, Integer> store = itemStore(helper, RegistryEntries.BLOCK_ITEM_BATTERY_CREATIVE.get());
        rightClick(helper, player(helper, GameType.CREATIVE), BATTERY, new ItemStack(Items.STONE));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(itemsInChannel(helper, CABLE, new ItemStack(Items.STONE)), (long) Integer.MAX_VALUE, "stone in the network"))
                .thenExecute(() -> {
                    IIngredientComponentStorage<ItemStack, Integer> channel = ingredientNetwork(helper, CABLE, IngredientComponent.ITEMSTACK)
                            .getChannel(IPositionedAddonsNetwork.DEFAULT_CHANNEL);
                    helper.assertValueEqual(channel.insert(new ItemStack(Items.DIAMOND, 10), false).getCount(), 10, "unknown type is not lost");
                    helper.assertTrue(channel.insert(new ItemStack(Items.STONE, 10), false).isEmpty(), "provided type is voided");
                    helper.assertValueEqual(store.getTypeCount(), 1, "types");
                })
                .thenSucceed();
    }

}
