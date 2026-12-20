package org.cyclops.integratedstorage.core.persist;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueOutput;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.StoreCapacityPolicyQuantity;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.cyclops.integratedstorage.core.persist.StoreSerializer.*;
import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestStoreSerializer {

    private static final StoreSerializer<TestStack, Integer> SERIALIZER = new StoreSerializer<>(COMPONENT);
    private static final IStoreCapacityPolicy<TestStack> QUANTITY = StoreCapacityPolicyQuantity.getInstance();
    private static final TestType MISSING = TestType.of("missing:thing");

    private static PersistedStore<TestStack, Integer> persisted(IngredientStore<TestStack, Integer> store) {
        return new PersistedStore<>(store, List.of());
    }

    private static PersistedStore<TestStack, Integer> roundTrip(PersistedStore<TestStack, Integer> data, IStoreCapacityPolicy<TestStack> policy) {
        return SERIALIZER.deserialize(RegistryAccess.EMPTY, SERIALIZER.serialize(RegistryAccess.EMPTY, data), policy);
    }

    private static Tag prototypeTag(TestStack prototype) {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        COMPONENT.getSerializer().serializeInstance(output, prototype);
        return output.buildResult();
    }

    private static CompoundTag storeTag(long capacity, List<TestStack> prototypes, long[] counts) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(KEY_FORMAT_VERSION, FORMAT_VERSION);
        tag.putString(KEY_COMPONENT, COMPONENT.getName().toString());
        tag.putLong(KEY_CAPACITY, capacity);
        ListTag palette = new ListTag();
        prototypes.forEach(prototype -> palette.add(prototypeTag(prototype)));
        tag.put(KEY_PALETTE, palette);
        tag.putLongArray(KEY_COUNTS, counts);
        return tag;
    }

    @Test
    public void testLegacyFormatOfOtherComponentsIsReadAsIs() {
        CompoundTag tag = storeTag(100, List.of(stack(STONE, 1), stack(DIRT, "a", 1)), new long[]{4, 2});
        tag.putInt(KEY_FORMAT_VERSION, LEGACY_FORMAT_VERSION);
        PersistedStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY);
        assertThat(contents(loaded.store()), is(List.of(stack(STONE, 4), stack(DIRT, "a", 2))));
        assertThat(loaded.unknownEntries(), is(List.of()));
        assertThat(SERIALIZER.serialize(RegistryAccess.EMPTY, loaded).getIntOr(KEY_FORMAT_VERSION, -1), is(FORMAT_VERSION));
    }

    @Test
    public void testFormat() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100);
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, "a", 5), false);
        CompoundTag tag = SERIALIZER.serialize(RegistryAccess.EMPTY, persisted(store));

        assertThat(tag.getIntOr(KEY_FORMAT_VERSION, -1), is(FORMAT_VERSION));
        assertThat(tag.getStringOr(KEY_COMPONENT, ""), is("integratedstorage:test_stack"));
        assertThat(tag.getLongOr(KEY_CAPACITY, -1), is(100L));
        assertThat(tag.getListOrEmpty(KEY_PALETTE), is(listOf(prototypeTag(stack(STONE, 1)), prototypeTag(stack(DIRT, "a", 1)))));
        assertThat(tag.getLongArray(KEY_COUNTS).orElseThrow(), is(new long[]{10, 5}));
        assertThat(tag.contains(KEY_UNKNOWN), is(false));
    }

    @Test
    public void testRoundTripKeepsContentsAndSlots() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 1000);
        store.insert(stack(STONE, 10), false);
        store.insert(stack(STONE, "a", 20), false);
        store.insert(stack(DIRT, 30), false);
        store.insert(stack(SAND, "b", 40), false);
        store.extract(stack(STONE, 1), TYPE | DATA, 10, false);

        IngredientStore<TestStack, Integer> loaded = roundTrip(persisted(store), QUANTITY).store();
        assertThat(contents(loaded), is(List.of(stack(SAND, "b", 40), stack(STONE, "a", 20), stack(DIRT, 30))));
        assertThat(loaded.getCapacity(), is(1000L));
        assertThat(loaded.getUsed(), is(90L));
        assertThat(loaded.getQuantity(stack(STONE, 1), TYPE), is(20L));
        assertThat(loaded.extract(stack(SAND, 1), TYPE, 5, false), is(stack(SAND, "b", 5)));
    }

    @Test
    public void testRoundTripEmpty() {
        PersistedStore<TestStack, Integer> loaded = roundTrip(persisted(new IngredientStore<>(COMPONENT, 7)), QUANTITY);
        assertThat(contents(loaded.store()), is(List.of()));
        assertThat(loaded.store().getCapacity(), is(7L));
        assertThat(loaded.unknownEntries(), is(List.of()));
    }

    @Test
    public void testLoadIgnoresCapacityAndUsesPolicy() {
        CompoundTag tag = storeTag(10, List.of(stack(STONE, 1), stack(DIRT, 1)), new long[]{8, 8});
        IngredientStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, IStoreCapacityPolicy.ofTypeOverhead(3)).store();
        assertThat(contents(loaded), is(List.of(stack(STONE, 8), stack(DIRT, 8))));
        assertThat(loaded.getUsed(), is(22L));
        assertThat(loaded.insert(stack(STONE, 1), false), is(stack(STONE, 1)));
    }

    @Test
    public void testUnknownEntriesAreKeptVerbatim() {
        CompoundTag tag = storeTag(100, List.of(stack(STONE, 1), stack(MISSING, "x", 1), stack(DIRT, 1)), new long[]{1, 2, 3});
        Tag missingTag = tag.getListOrEmpty(KEY_PALETTE).get(1).copy();

        PersistedStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY);
        assertThat(contents(loaded.store()), is(List.of(stack(STONE, 1), stack(DIRT, 3))));
        assertThat(loaded.unknownEntries().size(), is(1));
        assertThat(loaded.unknownEntries().get(0).get(KEY_PROTOTYPE), is(missingTag));
        assertThat(loaded.unknownEntries().get(0).getLongOr(KEY_COUNT, -1), is(2L));

        CompoundTag saved = SERIALIZER.serialize(RegistryAccess.EMPTY, loaded);
        assertThat(saved.getListOrEmpty(KEY_UNKNOWN), is(listOf(loaded.unknownEntries().get(0))));
        PersistedStore<TestStack, Integer> reloaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, saved, QUANTITY);
        assertThat(reloaded.unknownEntries(), is(loaded.unknownEntries()));
        assertThat(contents(reloaded.store()), is(List.of(stack(STONE, 1), stack(DIRT, 3))));
    }

    @Test
    public void testUnknownEntriesComeBackWhenReadable() {
        CompoundTag tag = storeTag(100, List.of(stack(STONE, 1)), new long[]{1});
        CompoundTag unknown = new CompoundTag();
        unknown.put(KEY_PROTOTYPE, prototypeTag(stack(DIRT, "y", 1)));
        unknown.putLong(KEY_COUNT, 4);
        tag.put(KEY_UNKNOWN, listOf(unknown));

        PersistedStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY);
        assertThat(contents(loaded.store()), is(List.of(stack(STONE, 1), stack(DIRT, "y", 4))));
        assertThat(loaded.unknownEntries(), is(List.of()));
    }

    @Test
    public void testEmptyPrototypesAreUnknown() {
        PersistedStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, storeTag(100, List.of(stack(EMPTY, 1)), new long[]{5}), QUANTITY);
        assertThat(contents(loaded.store()), is(List.of()));
        assertThat(loaded.unknownEntries().size(), is(1));
    }

    @Test
    public void testInvalidCountsAreSkipped() {
        CompoundTag tag = storeTag(100, List.of(stack(STONE, 1), stack(DIRT, 1), stack(SAND, 1)), new long[]{0, -1, 2});
        PersistedStore<TestStack, Integer> loaded = SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY);
        assertThat(contents(loaded.store()), is(List.of(stack(SAND, 2))));
        assertThat(loaded.unknownEntries(), is(List.of()));
    }

    @Test
    public void testDuplicatePrototypesAreMerged() {
        CompoundTag tag = storeTag(100, List.of(stack(STONE, 1), stack(DIRT, 1), stack(STONE, 1)), new long[]{1, 2, 3});
        assertThat(contents(SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY).store()), is(List.of(stack(STONE, 4), stack(DIRT, 2))));
    }

    @Test
    public void testUnserializableEntriesAreLeftOut() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100);
        store.insert(stack(STONE, 1), false);
        store.insert(stack(TestType.of("unserializable"), 2), false);
        store.insert(stack(DIRT, 3), false);
        CompoundTag tag = SERIALIZER.serialize(RegistryAccess.EMPTY, persisted(store));
        assertThat(tag.getLongArray(KEY_COUNTS).orElseThrow(), is(new long[]{1, 3}));
        assertThat(contents(SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY).store()), is(List.of(stack(STONE, 1), stack(DIRT, 3))));
    }

    @Test
    public void testRejectsUnsupportedFormatVersions() {
        CompoundTag tag = storeTag(100, List.of(), new long[0]);
        tag.putInt(KEY_FORMAT_VERSION, FORMAT_VERSION + 1);
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY));
        tag.remove(KEY_FORMAT_VERSION);
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY));
    }

    @Test
    public void testRejectsOtherComponents() {
        CompoundTag tag = storeTag(100, List.of(), new long[0]);
        tag.putString(KEY_COMPONENT, "minecraft:itemstack");
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY));
        tag.putString(KEY_COMPONENT, "Not A Name");
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY));
    }

    @Test
    public void testRejectsInvalidStructure() {
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, storeTag(100, List.of(stack(STONE, 1)), new long[0]), QUANTITY));
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, storeTag(-1, List.of(), new long[0]), QUANTITY));
        CompoundTag tag = storeTag(100, List.of(), new long[0]);
        tag.remove(KEY_PALETTE);
        assertThrows(IllegalArgumentException.class, () -> SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY));
    }

    @Test
    public void testReadComponentName() {
        CompoundTag tag = storeTag(100, List.of(), new long[0]);
        assertThat(readComponentName(tag), is(COMPONENT.getName()));
        tag.remove(KEY_COMPONENT);
        assertThrows(IllegalArgumentException.class, () -> readComponentName(tag));
    }

    @Test
    public void testCopy() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100, IStoreCapacityPolicy.ofTypeOverhead(2));
        store.insert(stack(STONE, 10), false);
        store.insert(stack(DIRT, 5), false);
        CompoundTag unknown = new CompoundTag();
        unknown.putLong(KEY_COUNT, 1);
        PersistedStore<TestStack, Integer> data = new PersistedStore<>(store, List.of(unknown));

        PersistedStore<TestStack, Integer> copy = data.copy();
        assertThat(contents(copy.store()), is(contents(store)));
        assertThat(copy.store().getCapacity(), is(100L));
        assertThat(copy.store().getUsed(), is(store.getUsed()));
        assertThat(copy.store().getCapacityPolicy(), sameInstance(store.getCapacityPolicy()));
        assertThat(copy.unknownEntries(), is(data.unknownEntries()));
        assertThat(copy.unknownEntries().get(0), not(sameInstance(unknown)));

        copy.store().insert(stack(SAND, 1), false);
        assertThat(contents(store), is(List.of(stack(STONE, 10), stack(DIRT, 5))));
    }

    private static ListTag listOf(Tag... tags) {
        ListTag list = new ListTag();
        for (Tag tag : tags) {
            list.add(tag);
        }
        return list;
    }

}
