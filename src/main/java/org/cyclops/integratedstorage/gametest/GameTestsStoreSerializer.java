package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.persist.PersistedStore;
import org.cyclops.integratedstorage.core.persist.StoreSerializer;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.util.List;

import static org.cyclops.integratedstorage.core.persist.StoreSerializer.*;

/**
 * Tests {@link StoreSerializer} with the real item and fluid components.
 * @author rubensworks
 */
public class GameTestsStoreSerializer {

    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    // The key of the instance in Common Capabilities' item serializer
    public static final String KEY_ITEM_INSTANCE = "i";

    private static <T, M> PersistedStore<T, M> roundTrip(GameTestHelper helper, PersistedStore<T, M> data) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StoreSerializer<T, M> serializer = new StoreSerializer<>(data.store().getComponent());
        return serializer.deserialize(registries, serializer.serialize(registries, data), data.store().getCapacityPolicy());
    }

    private static <T, M> void assertSameContents(GameTestHelper helper, IngredientStore<T, M> actual, IngredientStore<T, M> expected) {
        helper.assertValueEqual(actual.getTypeCount(), expected.getTypeCount(), "type count");
        helper.assertValueEqual(actual.getUsed(), expected.getUsed(), "used");
        helper.assertValueEqual(actual.getCapacity(), expected.getCapacity(), "capacity");
        for (int slot = 0; slot < expected.getTypeCount(); slot++) {
            helper.assertTrue(expected.getComponent().getMatcher().matchesExactly(actual.getSlotPrototype(slot), expected.getSlotPrototype(slot)),
                    "Slot " + slot + ": expected " + expected.getSlotPrototype(slot) + " but got " + actual.getSlotPrototype(slot));
            helper.assertValueEqual(actual.getSlotQuantity(slot), expected.getSlotQuantity(slot), "quantity in slot " + slot);
        }
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreRoundTrip(GameTestHelper helper) {
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, Long.MAX_VALUE);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 64), false);
        ItemStack named = new ItemStack(Items.STONE);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        GameTestsBattery.insert(store, named.copyWithCount(5), false);
        ItemStack damaged = new ItemStack(Items.DIAMOND_SWORD);
        damaged.setDamageValue(100);
        GameTestsBattery.insert(store, damaged, false);
        GameTestsBattery.insert(store, new ItemStack(Items.DIAMOND_SWORD), false);
        store.restore(new ItemStack(Items.COBBLESTONE), 3_000_000_000L);

        PersistedStore<ItemStack, Integer> loaded = roundTrip(helper, new PersistedStore<>(store, List.of()));
        assertSameContents(helper, loaded.store(), store);
        helper.assertValueEqual(loaded.unknownEntries().size(), 0, "unknown entries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testFluidStoreRoundTrip(GameTestHelper helper) {
        IngredientStore<FluidStack, Integer> store = new IngredientStore<>(IngredientComponent.FLUIDSTACK, Long.MAX_VALUE, IStoreCapacityPolicy.ofTypeOverhead(100));
        GameTestsBattery.insert(store, new FluidStack(Fluids.WATER, 5000), false);
        FluidStack named = new FluidStack(Fluids.WATER, 250);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        GameTestsBattery.insert(store, named, false);
        store.restore(new FluidStack(Fluids.LAVA, 1), 5_000_000_000L);

        PersistedStore<FluidStack, Integer> loaded = roundTrip(helper, new PersistedStore<>(store, List.of()));
        assertSameContents(helper, loaded.store(), store);
        helper.assertValueEqual(loaded.store().getUsed(), 5_000_005_550L, "used with type overhead");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE_EMPTY)
    public void testItemStoreKeepsUnknownEntries(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StoreSerializer<ItemStack, Integer> serializer = new StoreSerializer<>(IngredientComponent.ITEMSTACK);
        IngredientStore<ItemStack, Integer> store = new IngredientStore<>(IngredientComponent.ITEMSTACK, 1000);
        GameTestsBattery.insert(store, new ItemStack(Items.STONE, 10), false);
        GameTestsBattery.insert(store, new ItemStack(Items.DIRT, 20), false);
        CompoundTag tag = serializer.serialize(registries, new PersistedStore<>(store, List.of()));

        // Insert a removed item, and a known item with a removed data component, between the two known entries
        CompoundTag missingItem = new CompoundTag();
        missingItem.putString("id", "missingmod:thing");
        missingItem.putInt("count", 1);
        CompoundTag missingComponent = new CompoundTag();
        missingComponent.putString("id", "minecraft:stone");
        missingComponent.putInt("count", 1);
        CompoundTag components = new CompoundTag();
        components.putInt("missingmod:data", 5);
        missingComponent.put("components", components);
        CompoundTag missingItemEntry = new CompoundTag();
        missingItemEntry.put(KEY_ITEM_INSTANCE, missingItem);
        CompoundTag missingComponentEntry = new CompoundTag();
        missingComponentEntry.put(KEY_ITEM_INSTANCE, missingComponent);
        ListTag palette = tag.getList(KEY_PALETTE).orElseThrow();
        palette.add(1, missingItemEntry);
        palette.add(2, missingComponentEntry);
        tag.putLongArray(KEY_COUNTS, new long[]{10, 7, 8, 20});

        PersistedStore<ItemStack, Integer> loaded = serializer.deserialize(registries, tag, store.getCapacityPolicy());
        assertSameContents(helper, loaded.store(), store);
        helper.assertValueEqual(loaded.unknownEntries().size(), 2, "unknown entries");
        helper.assertValueEqual(loaded.unknownEntries().get(0).get(KEY_PROTOTYPE), missingItemEntry, "unknown item");
        helper.assertValueEqual(loaded.unknownEntries().get(0).getLongOr(KEY_COUNT, 0), 7L, "unknown item count");
        helper.assertValueEqual(loaded.unknownEntries().get(1).get(KEY_PROTOTYPE), missingComponentEntry, "unknown component");

        CompoundTag saved = serializer.serialize(registries, loaded);
        PersistedStore<ItemStack, Integer> reloaded = serializer.deserialize(registries, saved, store.getCapacityPolicy());
        helper.assertValueEqual(reloaded.unknownEntries(), loaded.unknownEntries(), "unknown entries after saving again");
        assertSameContents(helper, reloaded.store(), store);
        helper.succeed();
    }

}
