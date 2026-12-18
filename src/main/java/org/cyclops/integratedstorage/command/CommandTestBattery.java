package org.cyclops.integratedstorage.command;

import com.google.common.math.LongMath;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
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
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Gives a filled battery with many types, for testing large networks.
 * @author rubensworks
 */
public class CommandTestBattery {

    public static final long DEFAULT_AMOUNT = 1000;

    public static final Kind<ItemStack, Integer> ITEM = new Kind<>("item", () -> IngredientComponent.ITEMSTACK,
            () -> RegistryEntries.BLOCK_ITEM_BATTERY.get(), CommandTestBattery::getItemPrototypes);
    public static final Kind<FluidStack, Integer> FLUID = new Kind<>("fluid", () -> IngredientComponent.FLUIDSTACK,
            () -> RegistryEntries.BLOCK_FLUID_BATTERY.get(), level -> getFluidPrototypes());

    private static final List<Kind<?, ?>> KINDS = new CopyOnWriteArrayList<>(List.of(ITEM, FLUID));

    /**
     * Add a kind of battery to this command, such as the battery of another mod.
     * This must be called before commands are registered.
     * @param kind The kind, whose name must be unique.
     */
    public static synchronized void registerKind(Kind<?, ?> kind) {
        if (KINDS.stream().anyMatch(registered -> registered.name().equals(kind.name()))) {
            throw new IllegalArgumentException("A test battery kind is already registered with name " + kind.name());
        }
        KINDS.add(kind);
    }

    /**
     * @return The kinds of batteries that this command can give.
     */
    public static List<Kind<?, ?>> getKinds() {
        return Collections.unmodifiableList(KINDS);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> make() {
        return make(getKinds());
    }

    /**
     * @param kinds The kinds of batteries to give.
     * @return The command with a subcommand per kind.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> make(List<Kind<?, ?>> kinds) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("testbattery")
                .requires(source -> source.hasPermission(2));
        for (Kind<?, ?> kind : kinds) {
            command.then(make(kind));
        }
        return command;
    }

    protected static LiteralArgumentBuilder<CommandSourceStack> make(Kind<?, ?> kind) {
        return Commands.literal(kind.name())
                .executes(context -> give(context, kind, Integer.MAX_VALUE, DEFAULT_AMOUNT, null, null))
                .then(Commands.argument("types", IntegerArgumentType.integer(1))
                        .executes(context -> give(context, kind, IntegerArgumentType.getInteger(context, "types"),
                                DEFAULT_AMOUNT, null, null))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                .executes(context -> give(context, kind, IntegerArgumentType.getInteger(context, "types"),
                                        LongArgumentType.getLong(context, "amount"), null, null))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(context -> give(context, kind, IntegerArgumentType.getInteger(context, "types"),
                                                LongArgumentType.getLong(context, "amount"), LongArgumentType.getLong(context, "seed"), null))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(context -> give(context, kind, IntegerArgumentType.getInteger(context, "types"),
                                                        LongArgumentType.getLong(context, "amount"), LongArgumentType.getLong(context, "seed"),
                                                        EntityArgument.getPlayer(context, "player")))))));
    }

    protected static <T, M> int give(CommandContext<CommandSourceStack> context, Kind<T, M> kind, int types, long amount,
                                     @Nullable Long seed, @Nullable ServerPlayer player) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = player != null ? player : source.getPlayerOrException();
        ItemStack itemStack = createBattery(source.getLevel(), kind, types, amount, seed);
        if (itemStack.isEmpty()) {
            source.sendFailure(Component.translatable("command.integratedstorage.testbattery.empty"));
            return 0;
        }

        IBatteryType<T, M> batteryType = BatteryTypeRegistry.getInstance().getBatteryType(kind.component().get());
        ContentSummary summary = itemStack.get(RegistryEntries.COMPONENT_CONTENT_SUMMARY);
        int typeCount = summary.typeCount();
        String typeText = String.format(Locale.ROOT, "%,d", typeCount);
        Component used = batteryType.formatQuantity(summary.used());
        Component capacity = batteryType.formatQuantity(itemStack.get(RegistryEntries.COMPONENT_CAPACITY));
        Component name = itemStack.getDisplayName();

        if (!target.getInventory().add(itemStack)) {
            target.drop(itemStack, false);
        }
        target.containerMenu.broadcastChanges();

        source.sendSuccess(() -> Component.translatable("command.integratedstorage.testbattery.given",
                name, target.getDisplayName(), typeText, used, capacity), true);
        return typeCount;
    }

    /**
     * Create a battery item with a new store, like the item of a broken battery.
     * @param level The level to take the available types from.
     * @param kind The kind of battery.
     * @param types The maximum number of types.
     * @param amount The amount per type, or the maximum random amount per type if a seed is given.
     * @param seed The seed for picking types and amounts, or null to take the first types with a fixed amount.
     * @return The battery item, or an empty item if there were no types.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public static <T, M> ItemStack createBattery(ServerLevel level, Kind<T, M> kind, int types, long amount, @Nullable Long seed) {
        IBatteryType<T, M> batteryType = BatteryTypeRegistry.getInstance().getBatteryType(kind.component().get());
        List<T> candidates = new ArrayList<>(kind.prototypes().apply(level));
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
        return createBattery(batteryType, kind.block().get(), prototypes, amounts, capacity);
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

    /**
     * @param level The level whose features and registries are used.
     * @return All items, each followed by its variants with data components: damaged and named tools, potions and enchanted books.
     */
    public static List<ItemStack> getItemPrototypes(ServerLevel level) {
        FeatureFlagSet features = level.enabledFeatures();
        List<Holder.Reference<Potion>> potions = BuiltInRegistries.POTION.holders()
                .filter(potion -> potion.value().isEnabled(features))
                .toList();
        List<Holder.Reference<Enchantment>> enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .holders()
                .toList();

        // Default instances can have data components too, such as the water of potions
        Set<ItemStack> prototypes = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR || !item.isEnabled(features)) {
                continue;
            }
            ItemStack prototype = item.getDefaultInstance();
            prototypes.add(prototype);
            if (prototype.isDamageableItem()) {
                ItemStack damaged = prototype.copy();
                damaged.setDamageValue(Math.max(1, prototype.getMaxDamage() / 2));
                prototypes.add(damaged);
                ItemStack named = prototype.copy();
                named.set(DataComponents.CUSTOM_NAME, Component.literal("Test"));
                prototypes.add(named);
            }
            if (prototype.has(DataComponents.POTION_CONTENTS)) {
                for (Holder<Potion> potion : potions) {
                    prototypes.add(PotionContents.createItemStack(item, potion));
                }
            }
            if (item == Items.ENCHANTED_BOOK) {
                for (Holder<Enchantment> enchantment : enchantments) {
                    prototypes.add(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, enchantment.value().getMaxLevel())));
                }
            }
        }
        return new ArrayList<>(prototypes);
    }

    /**
     * @return Each source fluid.
     */
    public static List<FluidStack> getFluidPrototypes() {
        List<FluidStack> prototypes = new ArrayList<>();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState())) {
                prototypes.add(new FluidStack(fluid, 1));
            }
        }
        return prototypes;
    }

    /**
     * A kind of battery that this command can give.
     * Other mods can add kinds with {@link #registerKind(Kind)}.
     * @param name The name in the command.
     * @param component The ingredient component.
     * @param block The non-creative battery block.
     * @param prototypes The prototypes that can be put in the battery, in a fixed order.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public static record Kind<T, M>(String name, Supplier<IngredientComponent<T, M>> component, Supplier<BlockIngredientBattery> block,
                                    Function<ServerLevel, List<T>> prototypes) {
    }

}
