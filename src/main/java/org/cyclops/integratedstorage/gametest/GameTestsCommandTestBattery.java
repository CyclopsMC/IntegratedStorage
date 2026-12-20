package org.cyclops.integratedstorage.gametest;

import com.google.common.collect.Lists;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.commoncapabilities.api.capability.fluidhandler.FluidMatch;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.storage.IIngredientComponentStorage;
import org.cyclops.integrateddynamics.block.BlockEnergyBatteryConfig;
import org.cyclops.integrateddynamics.blockentity.BlockEntityEnergyBattery;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.command.CommandTestBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreOwner;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.cyclops.integratedstorage.gametest.GameTestsBattery.TEMPLATE_EMPTY;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.manager;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.place;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.placeItem;
import static org.cyclops.integratedstorage.gametest.GameTestsBattery.player;

/**
 * Game tests for the command that gives test batteries.
 * @author rubensworks
 */
public class GameTestsCommandTestBattery {

    private static final BlockPos POS = new BlockPos(2, 1, 2);

    static CommandSourceStack source(FakePlayer player, int permission) {
        return player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.forLevel(PermissionLevel.byId(permission))).withSuppressedOutput();
    }

    static int execute(GameTestHelper helper, CommandSourceStack source, String command) throws CommandSyntaxException {
        return helper.getLevel().getServer().getCommands().parseBox().parse(command, ParseContext.of(source)).unpack()
                .executeAll(source, (context, success, result) -> {});
    }

    static int run(GameTestHelper helper, CommandSourceStack source, String command) {
        try {
            return execute(helper, source, command);
        } catch (CommandSyntaxException e) {
            throw new GameTestAssertException(Component.literal("Command failed: " + e.getMessage()), (int) helper.getTick());
        }
    }

    static ItemStack given(GameTestHelper helper, FakePlayer player) {
        List<ItemStack> items = player.getInventory().getNonEquipmentItems().stream()
                .filter(itemStack -> !itemStack.isEmpty())
                .toList();
        helper.assertValueEqual(items.size(), 1, "given items");
        return items.get(0);
    }

    static <T, M> IIngredientStore<T, M> store(ItemStack itemStack, IngredientComponent<T, M> component) {
        return manager().get(itemStack.get(RegistryEntries.COMPONENT_STORE_ID), component);
    }

    static <T, M> IIngredientComponentStorage<T, M> storage(GameTestHelper helper, BlockPos pos, IngredientComponent<T, M> component) {
        BlockPos absolutePos = helper.absolutePos(pos);
        return component.getBlockStorage(helper.getLevel(), absolutePos, helper.getLevel().getBlockState(absolutePos),
                helper.getLevel().getBlockEntity(absolutePos), Direction.UP);
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBattery(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        helper.assertValueEqual(run(helper, source(player, 2), "integratedstorage testbattery integratedstorage:item 20"), 20, "result");

        ItemStack battery = given(helper, player);
        helper.assertTrue(battery.is(RegistryEntries.BLOCK_ITEM_BATTERY.get().asItem()), "item battery");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CAPACITY), 20_000L, "capacity");
        ContentSummary summary = battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        helper.assertValueEqual(summary.typeCount(), 20, "summary types");
        helper.assertValueEqual(summary.used(), 20_000L, "summary used");
        helper.assertValueEqual(manager().getMeta(battery.get(RegistryEntries.COMPONENT_STORE_ID)).owner(), StoreOwner.ITEM, "owner");

        place(helper, POS, battery);
        IIngredientComponentStorage<ItemStack, Integer> storage = storage(helper, POS, IngredientComponent.ITEMSTACK);
        List<ItemStack> contents = Lists.newArrayList(storage.iterator());
        helper.assertValueEqual(contents.size(), 20, "types in the storage");
        List<ItemStack> expected = BatteryTypes.ITEM.getKnownPrototypes(helper.getLevel()).subList(0, 20);
        for (ItemStack prototype : expected) {
            helper.assertTrue(contents.stream().anyMatch(content -> ItemStack.isSameItemSameComponents(content, prototype)
                    && content.getCount() == 1000), "1000 of " + prototype);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBatteryAllTypes(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        int types = BatteryTypes.ITEM.getKnownPrototypes(helper.getLevel()).size();
        helper.assertValueEqual(run(helper, source(player, 2), "integratedstorage testbattery integratedstorage:item"), types, "result");

        ItemStack battery = given(helper, player);
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CAPACITY), types * 1000L, "capacity");
        IIngredientStore<ItemStack, Integer> store = store(battery, IngredientComponent.ITEMSTACK);
        helper.assertValueEqual(store.getTypeCount(), types, "distinct types");

        ItemStack damaged = new ItemStack(Items.DIAMOND_SWORD);
        damaged.setDamageValue(Items.DIAMOND_SWORD.getDefaultInstance().getMaxDamage() / 2);
        ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Test"));
        ItemStack book = EnchantmentHelper.createBook(new EnchantmentInstance(
                helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5));
        for (ItemStack prototype : List.of(new ItemStack(Items.STONE), new ItemStack(Items.DIAMOND_SWORD), damaged, named, book,
                PotionContents.createItemStack(Items.POTION, Potions.STRENGTH),
                PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.SWIFTNESS))) {
            helper.assertValueEqual(store.getQuantity(prototype, ItemMatch.EXACT), 1000L, "amount of " + prototype);
        }
        helper.assertValueEqual(store.getQuantity(new ItemStack(Items.AIR), ItemMatch.EXACT), 0L, "no air");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBatterySeed(GameTestHelper helper) {
        FakePlayer playerA = player(helper, GameType.SURVIVAL);
        FakePlayer playerB = player(helper, GameType.SURVIVAL);
        run(helper, source(playerA, 2), "integratedstorage testbattery integratedstorage:item 50 64 42");
        run(helper, source(playerB, 2), "integratedstorage testbattery integratedstorage:item 50 64 42");
        ItemStack batteryA = given(helper, playerA);
        ItemStack batteryB = given(helper, playerB);
        helper.assertFalse(batteryA.get(RegistryEntries.COMPONENT_STORE_ID).equals(batteryB.get(RegistryEntries.COMPONENT_STORE_ID)), "separate stores");
        // 50 types of at most 64 fit in the base capacity
        helper.assertValueEqual(batteryA.get(RegistryEntries.COMPONENT_CAPACITY), (long) GeneralConfig.itemBatteryCapacity, "capacity");

        IIngredientStore<ItemStack, Integer> storeA = store(batteryA, IngredientComponent.ITEMSTACK);
        IIngredientStore<ItemStack, Integer> storeB = store(batteryB, IngredientComponent.ITEMSTACK);
        helper.assertValueEqual(storeA.getTypeCount(), 50, "types");
        helper.assertValueEqual(storeB.getTypeCount(), 50, "types of the second battery");
        long first = -1;
        boolean varied = false;
        for (Iterator<Map.Entry<ItemStack, Long>> it = storeA.iterate(); it.hasNext(); ) {
            Map.Entry<ItemStack, Long> entry = it.next();
            long amount = entry.getValue();
            helper.assertTrue(amount >= 1 && amount <= 64, "amount " + amount + " in range");
            helper.assertValueEqual(storeB.getQuantity(entry.getKey(), ItemMatch.EXACT), amount, "same amount of " + entry.getKey());
            varied |= first != -1 && amount != first;
            first = amount;
        }
        helper.assertTrue(varied, "random amounts");
        // The types are picked at random from all items
        helper.assertFalse(storeA.contains(BatteryTypes.ITEM.getKnownPrototypes(helper.getLevel()).get(0), ItemMatch.EXACT)
                && storeA.contains(BatteryTypes.ITEM.getKnownPrototypes(helper.getLevel()).get(1), ItemMatch.EXACT), "not the first types");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBatteryTypeOverhead(GameTestHelper helper) {
        int overhead = GeneralConfig.itemBatteryTypeOverhead;
        GeneralConfig.itemBatteryTypeOverhead = 100;
        try {
            FakePlayer player = player(helper, GameType.SURVIVAL);
            run(helper, source(player, 2), "integratedstorage testbattery integratedstorage:item 10");
            ItemStack battery = given(helper, player);
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CAPACITY), 11_000L, "capacity with overhead");
            helper.assertValueEqual(store(battery, IngredientComponent.ITEMSTACK).getTypeCount(), 10, "all types fit");
            helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used(), 11_000L, "full");
        } finally {
            GeneralConfig.itemBatteryTypeOverhead = overhead;
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemBatteryLargeAmount(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        long amount = Long.MAX_VALUE / 2 + 1;
        run(helper, source(player, 2), "integratedstorage testbattery integratedstorage:item 2 " + amount);
        ItemStack battery = given(helper, player);
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CAPACITY), Long.MAX_VALUE, "capped capacity");
        IIngredientStore<ItemStack, Integer> store = store(battery, IngredientComponent.ITEMSTACK);
        List<ItemStack> prototypes = BatteryTypes.ITEM.getKnownPrototypes(helper.getLevel());
        helper.assertValueEqual(store.getQuantity(prototypes.get(0), ItemMatch.EXACT), amount, "first type");
        helper.assertValueEqual(store.getQuantity(prototypes.get(1), ItemMatch.EXACT), amount - 1, "second type up to the capacity");
        helper.assertValueEqual(store.getUsed(), Long.MAX_VALUE, "full");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidBattery(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        int types = BatteryTypes.FLUID.getKnownPrototypes(helper.getLevel()).size();
        helper.assertValueEqual(run(helper, source(player, 2), "integratedstorage testbattery integratedstorage:fluid"), types, "result");

        ItemStack battery = given(helper, player);
        helper.assertTrue(battery.is(RegistryEntries.BLOCK_FLUID_BATTERY.get().asItem()), "fluid battery");
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CAPACITY),
                Math.max((long) GeneralConfig.fluidBatteryCapacity, types * 1000L), "capacity");
        IIngredientStore<FluidStack, Integer> store = store(battery, IngredientComponent.FLUIDSTACK);
        helper.assertValueEqual(store.getTypeCount(), types, "types");

        place(helper, POS, battery);
        IIngredientComponentStorage<FluidStack, Integer> storage = storage(helper, POS, IngredientComponent.FLUIDSTACK);
        helper.assertValueEqual(storage.extract(new FluidStack(Fluids.WATER, 1000), FluidMatch.FLUID | FluidMatch.AMOUNT, true).getAmount(), 1000, "water");
        helper.assertValueEqual(storage.extract(new FluidStack(Fluids.LAVA, 1000), FluidMatch.FLUID | FluidMatch.AMOUNT, true).getAmount(), 1000, "lava");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testEnergyBattery(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        helper.assertValueEqual(run(helper, source(player, 2), "integratedstorage testbattery integrateddynamics:energy"), 1, "result");

        ItemStack battery = given(helper, player);
        helper.assertTrue(battery.is(org.cyclops.integrateddynamics.RegistryEntries.ITEM_ENERGY_BATTERY.value()), "energy battery");
        EnergyHandler energyStorage = battery.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(battery));
        helper.assertValueEqual(energyStorage.getAmountAsInt(), Integer.MAX_VALUE, "energy");
        helper.assertValueEqual(energyStorage.getCapacityAsInt(), Integer.MAX_VALUE, "capacity");

        placeItem(helper, POS, battery);
        BlockEntityEnergyBattery placed = helper.getBlockEntity(POS, BlockEntityEnergyBattery.class);
        helper.assertValueEqual(placed.getEnergyStored(), Integer.MAX_VALUE, "placed energy");
        helper.assertValueEqual(placed.getMaxEnergyStored(), Integer.MAX_VALUE, "placed capacity");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testEnergyBatteryAmount(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withEntity(player).withSuppressedOutput();
        helper.assertValueEqual(run(helper, source, "integratedstorage testbattery integrateddynamics:energy 1000 @s"), 1, "result");

        ItemStack battery = given(helper, player);
        EnergyHandler energyStorage = battery.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(battery));
        helper.assertValueEqual(energyStorage.getAmountAsInt(), 1000, "energy");
        helper.assertValueEqual(energyStorage.getCapacityAsInt(), BlockEnergyBatteryConfig.capacity, "default capacity");
        helper.assertFalse(battery.has(org.cyclops.cyclopscore.RegistryEntries.COMPONENT_CAPACITY), "no capacity component, like a crafted battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryTypeSuggestions(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        ServerPlayerSuggestionContext context = new ServerPlayerSuggestionContext(player) {
            @Override
            public PermissionSet permissions() {
                return LevelBasedPermissionSet.forLevel(PermissionLevel.byId(2));
            }
        };
        List<String> suggestions = helper.getLevel().getServer().getCommands().suggestionBox()
                .parse("integratedstorage testbattery ", context).computeSuggestions()
                .join().getList().stream()
                .map(Suggestion::getText)
                .toList();
        helper.assertTrue(suggestions.contains("integratedstorage:item"), "item suggested in " + suggestions);
        helper.assertTrue(suggestions.contains("integratedstorage:fluid"), "fluid suggested in " + suggestions);
        helper.assertTrue(suggestions.contains("integrateddynamics:energy"), "energy suggested in " + suggestions);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testUnknownBatteryType(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        // Ids without a namespace are in the minecraft namespace
        for (String type : List.of("integratedstorage:unknown", "item")) {
            try {
                execute(helper, source(player, 2), "integratedstorage testbattery " + type);
                throw new GameTestAssertException(Component.literal("Expected " + type + " to be refused"), (int) helper.getTick());
            } catch (CommandSyntaxException e) {
                helper.assertTrue(e.getRawMessage() instanceof Component component
                        && component.getContents() instanceof TranslatableContents contents
                        && contents.getKey().equals("command.integratedstorage.testbattery.unknown")
                        && contents.getArgs()[0].equals(Identifier.parse(type).toString()), "unknown battery type " + type);
            }
        }
        helper.assertTrue(player.getInventory().isEmpty(), "nothing given");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testBatteryBlock(GameTestHelper helper) {
        helper.assertValueEqual(CommandTestBattery.getBatteryBlock(BatteryTypes.ITEM), RegistryEntries.BLOCK_ITEM_BATTERY.get(), "item battery");
        helper.assertValueEqual(CommandTestBattery.getBatteryBlock(BatteryTypes.FLUID), RegistryEntries.BLOCK_FLUID_BATTERY.get(), "fluid battery");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testPlayerArgument(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withEntity(player).withSuppressedOutput();
        helper.assertValueEqual(run(helper, source, "integratedstorage testbattery integratedstorage:fluid 1 5 1 @s"), 1, "result");
        ItemStack battery = given(helper, player);
        helper.assertValueEqual(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).typeCount(), 1, "types");
        helper.assertTrue(battery.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY).used() <= 5, "amount");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testNotOp(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        for (String args : List.of("integratedstorage:item 1", "integrateddynamics:energy")) {
            try {
                execute(helper, source(player, 0), "integratedstorage testbattery " + args);
                throw new GameTestAssertException(Component.literal("Expected the command to be refused for " + args), (int) helper.getTick());
            } catch (CommandSyntaxException e) {
                // Commands that the source may not use are unknown to it
            }
        }
        helper.assertTrue(player.getInventory().isEmpty(), "nothing given");
        helper.succeed();
    }

}
