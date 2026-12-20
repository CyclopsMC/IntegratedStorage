package org.cyclops.integratedstorage.command;

import com.google.common.math.LongMath;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integrateddynamics.capability.energystorage.IEnergyStorageCapacity;
import org.cyclops.integrateddynamics.capability.energystorage.IEnergyStorageMutable;
import org.cyclops.integrateddynamics.core.helper.L10NValues;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypeRegistry;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Gives a filled battery with many types, for testing large networks.
 * The types are the known prototypes of a battery type, see {@link IBatteryType#getKnownPrototypes}.
 * @author rubensworks
 */
public class CommandTestBattery {

    public static final long DEFAULT_AMOUNT = 1000;
    /**
     * The name for the Energy Battery of Integrated Dynamics, which is not a battery type.
     */
    public static final String ENERGY = "integrateddynamics:energy";

    private static final DynamicCommandExceptionType ERROR_UNKNOWN_TYPE = new DynamicCommandExceptionType(
            id -> Component.translatable("command.integratedstorage.testbattery.unknown", String.valueOf(id)));
    private static final DynamicCommandExceptionType ERROR_NO_BATTERY = new DynamicCommandExceptionType(
            id -> Component.translatable("command.integratedstorage.testbattery.no_battery", String.valueOf(id)));

    public static LiteralArgumentBuilder<CommandSourceStack> make() {
        return Commands.literal("testbattery")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal(ENERGY)
                        .executes(context -> giveEnergy(context.getSource(), Integer.MAX_VALUE, null))
                        .then(Commands.argument("amount", IntegerArgument.integer(1))
                                .executes(context -> giveEnergy(context.getSource(), IntegerArgument.getInteger(context, "amount"), null))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> giveEnergy(context.getSource(), IntegerArgument.getInteger(context, "amount"),
                                                EntityArgument.getPlayer(context, "player"))))))
                .then(Commands.argument("battery_type", IdentifierArgument.id())
                        .suggests(SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggestResource(
                                BatteryTypeRegistry.getInstance().getBatteryTypes().stream().map(IBatteryType::getId), builder)))
                        .executes(context -> give(context, Integer.MAX_VALUE, DEFAULT_AMOUNT, null, null))
                        .then(Commands.argument("types", IntegerArgument.integer(1))
                                .executes(context -> give(context, IntegerArgument.getInteger(context, "types"),
                                        DEFAULT_AMOUNT, null, null))
                                .then(Commands.argument("amount", LongArgument.longArg(1))
                                        .executes(context -> give(context, IntegerArgument.getInteger(context, "types"),
                                                LongArgument.getLong(context, "amount"), null, null))
                                        .then(Commands.argument("seed", LongArgument.longArg())
                                                .executes(context -> give(context, IntegerArgument.getInteger(context, "types"),
                                                        LongArgument.getLong(context, "amount"), LongArgument.getLong(context, "seed"), null))
                                                .then(Commands.argument("player", EntityArgument.player())
                                                        .executes(context -> give(context, IntegerArgument.getInteger(context, "types"),
                                                                LongArgument.getLong(context, "amount"), LongArgument.getLong(context, "seed"),
                                                                EntityArgument.getPlayer(context, "player"))))))));
    }

    protected static int give(CommandContext<CommandSourceStack> context, int types, long amount,
                              @Nullable Long seed, @Nullable ServerPlayer player) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, "battery_type");
        IBatteryType<?, ?> batteryType = BatteryTypeRegistry.getInstance().getBatteryType(id);
        if (batteryType == null) {
            throw ERROR_UNKNOWN_TYPE.create(id);
        }
        BlockIngredientBattery block = getBatteryBlock(batteryType);
        if (block == null) {
            throw ERROR_NO_BATTERY.create(id);
        }
        return give(context.getSource(), batteryType, block, types, amount, seed, player);
    }

    protected static <T, M> int give(CommandSourceStack source, IBatteryType<T, M> batteryType, BlockIngredientBattery block,
                                     int types, long amount, @Nullable Long seed, @Nullable ServerPlayer player) throws CommandSyntaxException {
        ServerPlayer target = player != null ? player : source.getPlayerOrException();
        ItemStack itemStack = createBattery(source.getLevel(), batteryType, block, types, amount, seed);
        if (itemStack.isEmpty()) {
            source.sendFailure(Component.translatable("command.integratedstorage.testbattery.empty"));
            return 0;
        }

        ContentSummary summary = itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        int typeCount = summary.typeCount();
        String typeText = String.format(Locale.ROOT, "%,d", typeCount);
        Component used = batteryType.formatQuantity(summary.used());
        Component capacity = batteryType.formatQuantity(itemStack.get(RegistryEntries.COMPONENT_CAPACITY));
        Component name = itemStack.getDisplayName();
        add(target, itemStack);
        source.sendSuccess(() -> Component.translatable("command.integratedstorage.testbattery.given",
                name, target.getDisplayName(), typeText, used, capacity), true);
        return typeCount;
    }

    protected static int giveEnergy(CommandSourceStack source, int amount, @Nullable ServerPlayer player) throws CommandSyntaxException {
        ServerPlayer target = player != null ? player : source.getPlayerOrException();
        ItemStack itemStack = createEnergyBattery(amount);
        EnergyHandler energyStorage = itemStack.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(itemStack));
        Component used = formatEnergy(energyStorage.getAmountAsInt());
        Component capacity = formatEnergy(energyStorage.getCapacityAsInt());
        Component name = itemStack.getDisplayName();
        add(target, itemStack);
        source.sendSuccess(() -> Component.translatable("command.integratedstorage.testbattery.given_energy",
                name, target.getDisplayName(), used, capacity), true);
        return 1;
    }

    protected static void add(ServerPlayer target, ItemStack itemStack) {
        if (!target.getInventory().add(itemStack)) {
            target.drop(itemStack, false, Prediction.SERVER_ONLY);
        }
        target.containerMenu.broadcastChanges();
    }

    protected static Component formatEnergy(int energy) {
        return Component.literal(String.format(Locale.ROOT, "%,d ", energy)).append(Component.translatable(L10NValues.GENERAL_ENERGY_UNIT));
    }

    /**
     * Create an Energy Battery item of Integrated Dynamics.
     * @param amount The energy in the battery.
     * @return The battery item, with the default capacity, or the given amount as capacity if that is larger.
     */
    public static ItemStack createEnergyBattery(int amount) {
        ItemStack itemStack = new ItemStack(org.cyclops.integrateddynamics.RegistryEntries.ITEM_ENERGY_BATTERY.value());
        // Changes the given stack directly
        EnergyHandler energyStorage = itemStack.getCapability(Capabilities.Energy.ITEM, ItemAccess.forStack(itemStack));
        ((IEnergyStorageCapacity) energyStorage).setCapacity(Math.max(energyStorage.getCapacityAsInt(), amount));
        ((IEnergyStorageMutable) energyStorage).setEnergy(amount);
        return itemStack;
    }

    /**
     * @param batteryType A battery type.
     * @return The non-creative battery block of the given type, or null if there is none.
     */
    @Nullable
    public static BlockIngredientBattery getBatteryBlock(IBatteryType<?, ?> batteryType) {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof BlockIngredientBattery battery && battery.getBatteryType() == batteryType && !battery.isCreative()) {
                return battery;
            }
        }
        return null;
    }

    /**
     * Create a battery item with a new store, like the item of a broken battery.
     * @param level The level to take the known prototypes from.
     * @param batteryType The battery type.
     * @param block The battery block.
     * @param types The maximum number of types.
     * @param amount The amount per type, or the maximum random amount per type if a seed is given.
     * @param seed The seed for picking types and amounts, or null to take the first types with a fixed amount.
     * @return The battery item, or an empty item if there were no types.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public static <T, M> ItemStack createBattery(ServerLevel level, IBatteryType<T, M> batteryType, BlockIngredientBattery block,
                                                 int types, long amount, @Nullable Long seed) {
        List<T> candidates = new ArrayList<>(batteryType.getKnownPrototypes(level));
        candidates.removeIf(prototype -> !batteryType.canStore(prototype));
        Random random = seed == null ? null : new Random(seed);
        if (random != null) {
            Collections.shuffle(candidates, random);
        }
        List<T> prototypes = candidates.subList(0, Math.min(types, candidates.size()));
        if (prototypes.isEmpty()) {
            return ItemStack.EMPTY;
        }

        long[] amounts = new long[prototypes.size()];
        for (int i = 0; i < amounts.length; i++) {
            amounts[i] = random == null ? amount : 1 + random.nextLong(amount);
        }
        long capacity = Math.max(batteryType.getBaseCapacity(), getRequiredCapacity(batteryType.getCapacityPolicy(), prototypes, amounts));
        return createBattery(batteryType, block, prototypes, amounts, capacity);
    }

    /**
     * Create a non-creative battery item with a new store that holds the given prototypes.
     * @param batteryType The battery type.
     * @param block The battery block.
     * @param prototypes The prototypes to store.
     * @param amounts The amount per prototype.
     * @param capacity The capacity of the store.
     * @return The battery item.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public static <T, M> ItemStack createBattery(IBatteryType<T, M> batteryType, BlockIngredientBattery block,
                                                 List<T> prototypes, long[] amounts, long capacity) {
        StoreManager manager = StoreManager.getInstance();
        IngredientComponent<T, M> component = batteryType.getIngredientComponent();
        int storeId = manager.create(component, capacity, store -> fill(store, prototypes, amounts));
        manager.releaseToItem(storeId);
        IIngredientStore<T, M> store = manager.get(storeId, component);

        ItemStack itemStack = new ItemStack(block);
        itemStack.set(RegistryEntries.COMPONENT_CAPACITY, capacity);
        ItemBlockIngredientBattery.setStore(itemStack, batteryType, storeId, store);
        return itemStack;
    }

    // Restored instead of inserted, so that amounts above the maximum quantity of an instance take one step
    protected static <T, M> void fill(IngredientStore<T, M> store, List<T> prototypes, long[] amounts) {
        IStoreCapacityPolicy<T> policy = store.getCapacityPolicy();
        for (int i = 0; i < amounts.length; i++) {
            long free = store.getCapacity() - store.getUsed() - policy.getTypeOverhead();
            long quantity = Math.min(amounts[i], free / policy.getUnitCost(prototypes.get(i)));
            if (quantity <= 0) {
                break;
            }
            store.restore(prototypes.get(i), quantity);
        }
    }

    /**
     * @return The capacity that the given amounts of the given prototypes take up, capped at {@link Long#MAX_VALUE}.
     */
    public static <T> long getRequiredCapacity(IStoreCapacityPolicy<T> policy, List<T> prototypes, long[] amounts) {
        long capacity = 0;
        for (int i = 0; i < amounts.length; i++) {
            long cost = LongMath.saturatedMultiply(policy.getUnitCost(prototypes.get(i)), amounts[i]);
            capacity = LongMath.saturatedAdd(capacity, LongMath.saturatedAdd(cost, policy.getTypeOverhead()));
        }
        return capacity;
    }

}
