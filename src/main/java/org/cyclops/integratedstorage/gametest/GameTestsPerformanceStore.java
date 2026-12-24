package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.items.IItemHandler;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.capability.fluid.FluidHandlerBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.capability.item.ItemHandlerBattery;
import org.cyclops.integratedstorage.capability.item.SlotlessItemHandlerBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.persist.PersistedStore;
import org.cyclops.integratedstorage.core.persist.StoreSerializer;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * Performance benchmarks for stores, the capabilities that expose them, and saving and loading them.
 *
 * Each benchmark runs at several numbers of types, to show how it scales with the contents of a battery.
 * Results are written to runs/gameTestServer/logs/benchmark_results.txt for CI processing.
 *
 * @author rubensworks
 */
@GameTestHolder(GameTestsPerformance.NAMESPACE)
public class GameTestsPerformanceStore {

    public static final String TEMPLATE = GameTestsPerformance.NAMESPACE + ":" + GameTestsPerformance.TEMPLATE_EMPTY;
    public static final int[] SIZES = {10, 1_000, 100_000};
    /**
     * The number of measured operations per benchmark.
     * Operations take about a microsecond, so this makes each round long enough to not depend on timer precision.
     */
    public static final int OPERATIONS = 200_000;
    /**
     * The maximum number of unmeasured operations that are executed before each benchmark, to warm up the JIT.
     */
    public static final int WARMUP_OPERATIONS = 50_000;
    /**
     * Saving and loading take time proportional to the number of types,
     * so this is divided by the number of types to get the number of operations.
     */
    public static final int PERSISTENCE_OPERATION_TYPES = 100_000;
    /**
     * The number of times each benchmark is repeated, of which the median is reported.
     */
    public static final int ROUNDS = 5;

    @GameTestGenerator
    public Collection<TestFunction> generateBenchmarks() {
        List<TestFunction> tests = new ArrayList<>();
        for (int size : SIZES) {
            // Directly on the store
            tests.add(benchmark("store_insert_item", size, OPERATIONS, helper -> items(helper, size),
                    f -> i -> f.store.insert(f.prototype(i), false).isEmpty() ? 1 : 0));
            tests.add(benchmark("store_extract_item", size, OPERATIONS, helper -> items(helper, size),
                    f -> i -> f.store.extract(f.prototype(i), f.exact, 1, false).getCount()));
            // Ignoring data components, as when extracting by item from a network
            tests.add(benchmark("store_extract_partial_item", size, OPERATIONS, helper -> items(helper, size),
                    f -> i -> f.store.extract(f.prototype(i), ItemMatch.ITEM, 1, false).getCount()));
            tests.add(benchmark("store_insert_fluid", size, OPERATIONS, helper -> fluids(helper, size),
                    f -> i -> f.store.insert(f.prototype(i), false).isEmpty() ? 1 : 0));
            tests.add(benchmark("store_extract_fluid", size, OPERATIONS, helper -> fluids(helper, size),
                    f -> i -> f.store.extract(f.prototype(i), f.exact, 1, false).getAmount()));

            // Through the capabilities, inserting and extracting a unit per operation
            tests.add(benchmark("storage_transfer_item", size, OPERATIONS, helper -> items(helper, size), f -> i -> {
                f.storage.insert(f.prototype(i), false);
                return f.storage.extract(f.prototype(i), f.exact, false).getCount();
            }));
            tests.add(benchmark("itemhandler_transfer_item", size, OPERATIONS, helper -> items(helper, size), f -> {
                IItemHandler handler = new ItemHandlerBattery(f.storage);
                return i -> {
                    handler.insertItem(ItemHandlerBattery.SLOT_INSERT, f.prototype(i), false);
                    return handler.extractItem(f.slot(i), 1, false).getCount();
                };
            }));
            tests.add(benchmark("slotlessitemhandler_transfer_item", size, OPERATIONS, helper -> items(helper, size), f -> {
                ISlotlessItemHandler handler = new SlotlessItemHandlerBattery(f.storage);
                return i -> {
                    handler.insertItem(f.prototype(i), false);
                    return handler.extractItem(f.prototype(i), ItemMatch.EXACT, false).getCount();
                };
            }));
            tests.add(benchmark("fluidhandler_transfer_fluid", size, OPERATIONS, helper -> fluids(helper, size), f -> {
                IFluidHandler handler = new FluidHandlerBattery(f.storage);
                return i -> {
                    handler.fill(f.prototype(i), IFluidHandler.FluidAction.EXECUTE);
                    return handler.drain(f.prototype(i), IFluidHandler.FluidAction.EXECUTE).getAmount();
                };
            }));

            // Saving and loading, through compressed NBT as in save files
            int persistenceOperations = Math.max(3, Math.min(OPERATIONS, PERSISTENCE_OPERATION_TYPES / size));
            tests.add(benchmark("store_save_item", size, persistenceOperations, helper -> items(helper, size),
                    f -> i -> save(f).length));
            tests.add(benchmark("store_load_item", size, persistenceOperations, helper -> items(helper, size), f -> {
                byte[] file = save(f);
                return i -> load(f, file).store().getTypeCount();
            }));
            tests.add(new TestFunction("performance_store_file_item_" + size, "gametestsperformancestore.store_file_item_size_" + size,
                    TEMPLATE, 6000, 0, true, helper -> testFileSize(helper, size)));
        }
        return tests;
    }

    protected static Fixture<ItemStack, Integer> items(GameTestHelper helper, int size) {
        return new Fixture<>(helper, BatteryTypes.ITEM, GameTestsPerformance.itemPrototypes(helper.getLevel(), size));
    }

    protected static Fixture<FluidStack, Integer> fluids(GameTestHelper helper, int size) {
        return new Fixture<>(helper, BatteryTypes.FLUID, GameTestsPerformance.fluidPrototypes(size));
    }

    protected static <T, M> byte[] save(Fixture<T, M> fixture) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(fixture.serializer.serialize(fixture.registries, new PersistedStore<>(fixture.store, List.of())), out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected static <T, M> PersistedStore<T, M> load(Fixture<T, M> fixture, byte[] file) {
        try {
            CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(file), NbtAccounter.unlimitedHeap());
            return fixture.serializer.deserialize(fixture.registries, tag, fixture.batteryType.getCapacityPolicy());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected static void testFileSize(GameTestHelper helper, int size) {
        if (!GameTestsPerformance.isBenchmarkingEnabled()) {
            helper.succeed();
            return;
        }
        GameTestsPerformance.ensureResultsDirectory();
        int bytes = save(items(helper, size)).length;
        IntegratedStorage.clog(Level.INFO, String.format("Benchmark store_file_item size %d: %d bytes", size, bytes));
        GameTestsPerformance.writeResults(List.of(String.format("preset=store_file_item size=%d serializedBytes=%d", size, bytes)), true);
        helper.succeed();
    }

    /**
     * @param name The benchmark name.
     * @param size The number of types.
     * @param operations The number of measured operations.
     * @param fixtureFactory Creates a fixture, which is done anew for each round.
     * @param operationFactory A factory for the operation to measure, taking an operation index and returning a positive value if it had effect.
     * @return A test that appends the average execution time of the operation to the benchmark results.
     */
    protected static <F> TestFunction benchmark(String name, int size, int operations, Function<GameTestHelper, F> fixtureFactory,
                                                Function<F, IntUnaryOperator> operationFactory) {
        return new TestFunction("performance_" + name + "_" + size, "gametestsperformancestore." + name + "_size_" + size,
                TEMPLATE, 6000, 0, true, helper -> runBenchmark(helper, name, size, operations, fixtureFactory, operationFactory));
    }

    protected static <F> void runBenchmark(GameTestHelper helper, String name, int size, int operations,
                                           Function<GameTestHelper, F> fixtureFactory, Function<F, IntUnaryOperator> operationFactory) {
        if (!GameTestsPerformance.isBenchmarkingEnabled()) {
            helper.succeed();
            return;
        }
        GameTestsPerformance.ensureResultsDirectory();

        double[] operationTimes = new double[ROUNDS];
        for (int round = 0; round < ROUNDS; round++) {
            IntUnaryOperator operation = operationFactory.apply(fixtureFactory.apply(helper));

            // Count operations without effect, so that a broken operation can't pass as a fast one
            int failures = 0;
            for (int i = 0; i < Math.min(WARMUP_OPERATIONS, Math.max(1, operations / 4)); i++) {
                if (operation.applyAsInt(i) <= 0) {
                    failures++;
                }
            }

            // Collect the garbage of the setup and warmup, so that it can't be attributed to the measurement
            System.gc();

            long start = System.nanoTime();
            for (int i = 0; i < operations; i++) {
                if (operation.applyAsInt(i) <= 0) {
                    failures++;
                }
            }
            operationTimes[round] = ((double) (System.nanoTime() - start) / operations) / 1_000_000D;

            helper.assertTrue(failures == 0, String.format("Benchmark %s size %d had %d operations without effect", name, size, failures));
        }
        Arrays.sort(operationTimes);

        double operationTime = operationTimes[ROUNDS / 2];
        IntegratedStorage.clog(Level.INFO, String.format("Benchmark %s size %d: %.6f ms/op (min: %.6f, max: %.6f)",
                name, size, operationTime, operationTimes[0], operationTimes[ROUNDS - 1]));
        GameTestsPerformance.writeResults(List.of(String.format("preset=%s size=%d avgOperationTime=%.6f minOperationTime=%.6f maxOperationTime=%.6f",
                name, size, operationTime, operationTimes[0], operationTimes[ROUNDS - 1])), true);
        helper.succeed();
    }

    /**
     * A store with {@link GameTestsPerformance#AMOUNT} of each of the given prototypes, and free capacity for inserts.
     */
    protected static class Fixture<T, M> {

        private final IBatteryType<T, M> batteryType;
        private final List<T> prototypes;
        private final IngredientStore<T, M> store;
        private final IngredientComponentStorageBattery<T, M> storage;
        private final M exact;
        private final StoreSerializer<T, M> serializer;
        private final HolderLookup.Provider registries;

        public Fixture(GameTestHelper helper, IBatteryType<T, M> batteryType, List<T> prototypes) {
            this.batteryType = batteryType;
            this.prototypes = prototypes;
            long[] amounts = new long[prototypes.size()];
            Arrays.fill(amounts, GameTestsPerformance.AMOUNT);
            this.store = new IngredientStore<>(batteryType.getIngredientComponent(),
                    GameTestsPerformance.getCapacity(batteryType, prototypes, amounts), batteryType.getCapacityPolicy());
            for (T prototype : prototypes) {
                this.store.restore(prototype, GameTestsPerformance.AMOUNT);
            }
            this.storage = new IngredientComponentStorageBattery<>(this.store, batteryType);
            this.exact = batteryType.getIngredientComponent().getMatcher().getExactMatchNoQuantityCondition();
            this.serializer = new StoreSerializer<>(batteryType.getIngredientComponent());
            this.registries = helper.getLevel().registryAccess();
        }

        public T prototype(int i) {
            return this.prototypes.get(Math.floorMod(i, this.prototypes.size()));
        }

        /**
         * @return The item handler slot of the given prototype, as slots follow the order in which types were added.
         */
        public int slot(int i) {
            return ItemHandlerBattery.SLOT_INSERT + 1 + Math.floorMod(i, this.prototypes.size());
        }
    }

}
