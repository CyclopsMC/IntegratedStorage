package org.cyclops.integratedstorage.core.persist;

import net.minecraft.core.RegistryAccess;
import com.google.common.collect.Maps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.StoreCapacityPolicyQuantity;
import org.cyclops.integratedstorage.core.store.StoreOperations;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestType;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.cyclops.integratedstorage.core.store.TestIngredientStore.contents;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stress and failure tests for saving and loading stores, through compressed NBT as in save files.
 * @author rubensworks
 */
public class TestStoreStress {

    private static final StoreSerializer<TestStack, Integer> SERIALIZER = new StoreSerializer<>(COMPONENT);
    private static final IStoreCapacityPolicy<TestStack> QUANTITY = StoreCapacityPolicyQuantity.getInstance();
    private static final int PROTOTYPES = 100_000;
    private static final int PROTOTYPE_TYPES = 1_000;
    // Generous, so that slow CI machines pass, while still catching accidental quadratic behaviour
    private static final long MAX_MILLIS = 10_000;

    private static TestType type(int i) {
        return TestType.of("type" + i);
    }

    private static TestStack prototype(TestStack stack) {
        return stack.withCount(1);
    }

    private static byte[] save(PersistedStore<TestStack, Integer> data) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(SERIALIZER.serialize(RegistryAccess.EMPTY, data), out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PersistedStore<TestStack, Integer> load(byte[] file) {
        try {
            CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(file), NbtAccounter.unlimitedHeap());
            return SERIALIZER.deserialize(RegistryAccess.EMPTY, tag, QUANTITY);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<TestStack, Long> snapshot(IngredientStore<TestStack, Integer> store) {
        Map<TestStack, Long> snapshot = Maps.newHashMap();
        Iterator<Map.Entry<TestStack, Long>> it = store.iterate();
        while (it.hasNext()) {
            Map.Entry<TestStack, Long> entry = it.next();
            snapshot.put(prototype(entry.getKey()), entry.getValue());
        }
        return snapshot;
    }

    private static void apply(Map<TestStack, Long> model, TestStack stack, long sign) {
        if (stack.count() > 0) {
            model.merge(prototype(stack), sign * stack.count(), Long::sum);
            model.remove(prototype(stack), 0L);
        }
    }

    /**
     * Check that every view of the store agrees with the expected contents: iteration, slots, exact lookups and the type index.
     */
    private static void assertConsistent(IngredientStore<TestStack, Integer> store, Map<TestStack, Long> expected) {
        assertThat("iteration", snapshot(store), is(expected));
        assertThat("type count", store.getTypeCount(), is(expected.size()));
        assertThat("used", store.getUsed(), is(expected.values().stream().mapToLong(Long::longValue).sum()));

        Set<TestStack> slotPrototypes = new java.util.HashSet<>();
        for (int slot = 0; slot < store.getTypeCount(); slot++) {
            TestStack slotPrototype = prototype(store.getSlotPrototype(slot));
            assertTrue(slotPrototypes.add(slotPrototype), "unique slot " + slot);
            assertThat("slot " + slot, store.getSlotQuantity(slot), is(expected.get(slotPrototype)));
        }

        Map<TestType, Long> perType = Maps.newHashMap();
        Map<TestType, Integer> typesPerType = Maps.newHashMap();
        expected.forEach((prototype, quantity) -> {
            assertThat("exact " + prototype, store.getQuantity(prototype, TYPE | DATA), is(quantity));
            perType.merge(prototype.type(), quantity, Long::sum);
            typesPerType.merge(prototype.type(), 1, Integer::sum);
        });
        perType.forEach((type, quantity) -> {
            assertThat("by type " + type, store.getQuantity(stack(type, 1), TYPE), is(quantity));
            int matches = 0;
            Iterator<Map.Entry<TestStack, Long>> it = store.iterate(stack(type, 1), TYPE);
            while (it.hasNext()) {
                assertThat("iterated type", it.next().getKey().type(), is(type));
                matches++;
            }
            assertThat("matches of " + type, matches, is(typesPerType.get(type)));
        });
    }

    /**
     * Apply random inserts and extracts to the store and to the model.
     * Which prototype a partial or any match extracts depends on the order of the store, which is not kept when saving,
     * so only inserts and exact extracts give the same results on a reloaded store.
     */
    private static void mutate(IngredientStore<TestStack, Integer> store, Map<TestStack, Long> model, long seed, int operations, boolean exactOnly) {
        Random random = new Random(seed);
        for (int i = 0; i < operations; i++) {
            TestStack stack = stack(type(random.nextInt(20)), "d" + random.nextInt(100), 1 + random.nextInt(64));
            switch (random.nextInt(exactOnly ? 3 : 4)) {
                case 0, 1 -> {
                    TestStack remaining = StoreOperations.insert(store, stack, false);
                    apply(model, stack.withCount(stack.count() - remaining.count()), 1);
                }
                case 2 -> apply(model, StoreOperations.extract(store, stack, TYPE | DATA, stack.count(), false), -1);
                default -> apply(model, random.nextBoolean()
                        ? StoreOperations.extract(store, stack(stack.type(), 1), TYPE, stack.count(), false)
                        : StoreOperations.extract(store, stack.count(), false), -1);
            }
        }
    }

    @Test
    public void testManyPrototypesWithDataRoundTrip() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, Long.MAX_VALUE);
        Map<TestStack, Long> expected = Maps.newHashMap();

        long start = System.nanoTime();
        for (int i = 0; i < PROTOTYPES; i++) {
            TestStack stack = stack(type(i % PROTOTYPE_TYPES), "component" + i, 1 + i % 64);
            StoreOperations.insert(store, stack, false);
            expected.put(prototype(stack), stack.count());
        }
        long insertMillis = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        byte[] file = save(new PersistedStore<>(store, List.of()));
        long saveMillis = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        PersistedStore<TestStack, Integer> loaded = load(file);
        long loadMillis = (System.nanoTime() - start) / 1_000_000;

        System.out.printf("%d prototypes: insert %d ms, save %d ms, load %d ms, %d bytes compressed%n",
                PROTOTYPES, insertMillis, saveMillis, loadMillis, file.length);
        assertConsistent(store, expected);
        assertConsistent(loaded.store(), expected);
        assertThat("slot order", contents(loaded.store()), is(contents(store)));
        assertThat(loaded.unknownEntries(), is(List.of()));
        assertTrue(insertMillis < MAX_MILLIS, "insert took " + insertMillis + " ms");
        assertTrue(saveMillis < MAX_MILLIS, "save took " + saveMillis + " ms");
        assertTrue(loadMillis < MAX_MILLIS, "load took " + loadMillis + " ms");
    }

    @Test
    public void testReloadAfterUnsavedChanges() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 50_000);
        Map<TestStack, Long> model = Maps.newHashMap();
        mutate(store, model, 1, 5_000, false);
        Map<TestStack, Long> savedModel = Maps.newHashMap(model);
        byte[] file = save(new PersistedStore<>(store, List.of()));

        // Changes after the last save are lost when the server crashes
        mutate(store, model, 2, 5_000, true);
        assertConsistent(store, model);

        PersistedStore<TestStack, Integer> reloaded = load(file);
        assertConsistent(reloaded.store(), savedModel);

        // The reloaded store behaves like the original did after the save
        Map<TestStack, Long> replayModel = Maps.newHashMap(savedModel);
        mutate(reloaded.store(), replayModel, 2, 5_000, true);
        assertThat(replayModel, is(model));
        assertConsistent(reloaded.store(), model);

        mutate(reloaded.store(), replayModel, 3, 5_000, false);
        assertConsistent(reloaded.store(), replayModel);
    }

    @Test
    public void testUnknownEntriesSurviveRepeatedSaves() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 50_000);
        Map<TestStack, Long> model = Maps.newHashMap();
        mutate(store, model, 3, 500, false);
        StoreOperations.insert(store, stack(TestType.of("missing:removed_mod_item"), "enchanted", 7), false);

        // Saved while the mod was present, and loaded after it was removed
        PersistedStore<TestStack, Integer> data = load(save(new PersistedStore<>(store, List.of())));
        assertThat(data.unknownEntries().size(), is(1));
        CompoundTag unknown = data.unknownEntries().get(0).copy();
        assertConsistent(data.store(), model);

        for (int cycle = 0; cycle < 3; cycle++) {
            mutate(data.store(), model, 10 + cycle, 500, false);
            data = load(save(data));
            assertThat("cycle " + cycle, data.unknownEntries(), is(List.of(unknown)));
            assertConsistent(data.store(), model);
        }
    }

}
