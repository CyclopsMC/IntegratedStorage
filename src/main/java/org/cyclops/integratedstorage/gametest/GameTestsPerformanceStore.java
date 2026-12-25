package org.cyclops.integratedstorage.gametest;

import net.minecraft.core.HolderLookup;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ISlotlessItemHandler;
import org.cyclops.commoncapabilities.api.capability.itemhandler.ItemMatch;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.capability.item.SlotlessItemHandlerBattery;
import org.cyclops.integratedstorage.capability.resource.ResourceHandlerBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.persist.PersistedStore;
import org.cyclops.integratedstorage.core.persist.StoreSerializer;
import org.cyclops.integratedstorage.core.store.IngredientStore;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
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
public class GameTestsPerformanceStore {

    public static final String TEMPLATE = GameTestsPerformance.TEMPLATE_EMPTY;
    public static final int TIMEOUT_TICKS = 6000;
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

    /*
     * Each benchmark and size is a separate test in its own environment, so that they run one by one.
     * Sizes must match SIZES.
     */

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_item_10")
    public void testPerformanceStoreInsertItem10(GameTestHelper helper) {
        storeInsertItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_item_1000")
    public void testPerformanceStoreInsertItem1000(GameTestHelper helper) {
        storeInsertItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_item_100000")
    public void testPerformanceStoreInsertItem100000(GameTestHelper helper) {
        storeInsertItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_item_10")
    public void testPerformanceStoreExtractItem10(GameTestHelper helper) {
        storeExtractItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_item_1000")
    public void testPerformanceStoreExtractItem1000(GameTestHelper helper) {
        storeExtractItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_item_100000")
    public void testPerformanceStoreExtractItem100000(GameTestHelper helper) {
        storeExtractItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_partial_item_10")
    public void testPerformanceStoreExtractPartialItem10(GameTestHelper helper) {
        storeExtractPartialItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_partial_item_1000")
    public void testPerformanceStoreExtractPartialItem1000(GameTestHelper helper) {
        storeExtractPartialItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_partial_item_100000")
    public void testPerformanceStoreExtractPartialItem100000(GameTestHelper helper) {
        storeExtractPartialItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_fluid_10")
    public void testPerformanceStoreInsertFluid10(GameTestHelper helper) {
        storeInsertFluid(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_fluid_1000")
    public void testPerformanceStoreInsertFluid1000(GameTestHelper helper) {
        storeInsertFluid(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_insert_fluid_100000")
    public void testPerformanceStoreInsertFluid100000(GameTestHelper helper) {
        storeInsertFluid(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_fluid_10")
    public void testPerformanceStoreExtractFluid10(GameTestHelper helper) {
        storeExtractFluid(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_fluid_1000")
    public void testPerformanceStoreExtractFluid1000(GameTestHelper helper) {
        storeExtractFluid(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_extract_fluid_100000")
    public void testPerformanceStoreExtractFluid100000(GameTestHelper helper) {
        storeExtractFluid(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_storage_transfer_item_10")
    public void testPerformanceStorageTransferItem10(GameTestHelper helper) {
        storageTransferItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_storage_transfer_item_1000")
    public void testPerformanceStorageTransferItem1000(GameTestHelper helper) {
        storageTransferItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_storage_transfer_item_100000")
    public void testPerformanceStorageTransferItem100000(GameTestHelper helper) {
        storageTransferItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_itemhandler_transfer_item_10")
    public void testPerformanceItemHandlerTransferItem10(GameTestHelper helper) {
        itemHandlerTransferItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_itemhandler_transfer_item_1000")
    public void testPerformanceItemHandlerTransferItem1000(GameTestHelper helper) {
        itemHandlerTransferItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_itemhandler_transfer_item_100000")
    public void testPerformanceItemHandlerTransferItem100000(GameTestHelper helper) {
        itemHandlerTransferItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_slotlessitemhandler_transfer_item_10")
    public void testPerformanceSlotlessItemHandlerTransferItem10(GameTestHelper helper) {
        slotlessItemHandlerTransferItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_slotlessitemhandler_transfer_item_1000")
    public void testPerformanceSlotlessItemHandlerTransferItem1000(GameTestHelper helper) {
        slotlessItemHandlerTransferItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_slotlessitemhandler_transfer_item_100000")
    public void testPerformanceSlotlessItemHandlerTransferItem100000(GameTestHelper helper) {
        slotlessItemHandlerTransferItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_fluidhandler_transfer_fluid_10")
    public void testPerformanceFluidHandlerTransferFluid10(GameTestHelper helper) {
        fluidHandlerTransferFluid(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_fluidhandler_transfer_fluid_1000")
    public void testPerformanceFluidHandlerTransferFluid1000(GameTestHelper helper) {
        fluidHandlerTransferFluid(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_fluidhandler_transfer_fluid_100000")
    public void testPerformanceFluidHandlerTransferFluid100000(GameTestHelper helper) {
        fluidHandlerTransferFluid(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_save_item_10")
    public void testPerformanceStoreSaveItem10(GameTestHelper helper) {
        storeSaveItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_save_item_1000")
    public void testPerformanceStoreSaveItem1000(GameTestHelper helper) {
        storeSaveItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_save_item_100000")
    public void testPerformanceStoreSaveItem100000(GameTestHelper helper) {
        storeSaveItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_load_item_10")
    public void testPerformanceStoreLoadItem10(GameTestHelper helper) {
        storeLoadItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_load_item_1000")
    public void testPerformanceStoreLoadItem1000(GameTestHelper helper) {
        storeLoadItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_load_item_100000")
    public void testPerformanceStoreLoadItem100000(GameTestHelper helper) {
        storeLoadItem(helper, 100000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_file_item_10")
    public void testPerformanceStoreFileItem10(GameTestHelper helper) {
        storeFileItem(helper, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_file_item_1000")
    public void testPerformanceStoreFileItem1000(GameTestHelper helper) {
        storeFileItem(helper, 1000);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_store_file_item_100000")
    public void testPerformanceStoreFileItem100000(GameTestHelper helper) {
        storeFileItem(helper, 100000);
    }

    // Directly on the store

    protected static void storeInsertItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_insert_item", size, OPERATIONS, h -> items(h, size),
                f -> i -> GameTestsBattery.insert(f.store, f.prototype(i), false).isEmpty() ? 1 : 0);
    }

    protected static void storeExtractItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_extract_item", size, OPERATIONS, h -> items(h, size),
                f -> i -> GameTestsBattery.extract(f.store, f.prototype(i), f.exact, 1, false).getCount());
    }

    // Ignoring data components, as when extracting by item from a network
    protected static void storeExtractPartialItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_extract_partial_item", size, OPERATIONS, h -> items(h, size),
                f -> i -> GameTestsBattery.extract(f.store, f.prototype(i), ItemMatch.ITEM, 1, false).getCount());
    }

    protected static void storeInsertFluid(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_insert_fluid", size, OPERATIONS, h -> fluids(h, size),
                f -> i -> GameTestsBattery.insert(f.store, f.prototype(i), false).isEmpty() ? 1 : 0);
    }

    protected static void storeExtractFluid(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_extract_fluid", size, OPERATIONS, h -> fluids(h, size),
                f -> i -> GameTestsBattery.extract(f.store, f.prototype(i), f.exact, 1, false).getAmount());
    }

    // Through the capabilities, inserting and extracting a unit per operation

    protected static void storageTransferItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "storage_transfer_item", size, OPERATIONS, h -> items(h, size), f -> i -> {
            f.storage.insert(f.prototype(i), false);
            return f.storage.extract(f.prototype(i), f.exact, false).getCount();
        });
    }

    protected static void itemHandlerTransferItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "itemhandler_transfer_item", size, OPERATIONS, h -> items(h, size), f -> {
            ResourceHandler<ItemResource> handler = new ResourceHandlerBattery<>(f.storage, IngredientComponent.ITEMSTACK_CONVERTER, true);
            return i -> {
                ItemResource resource = ItemResource.of(f.prototype(i));
                GameTestsBattery.insert(handler, 0, resource, 1, false);
                return GameTestsBattery.extract(handler, f.slot(i), resource, 1, false);
            };
        });
    }

    protected static void slotlessItemHandlerTransferItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "slotlessitemhandler_transfer_item", size, OPERATIONS, h -> items(h, size), f -> {
            ISlotlessItemHandler handler = new SlotlessItemHandlerBattery(f.storage);
            return i -> {
                handler.insertItem(f.prototype(i), false);
                return handler.extractItem(f.prototype(i), ItemMatch.EXACT, false).getCount();
            };
        });
    }

    protected static void fluidHandlerTransferFluid(GameTestHelper helper, int size) {
        runBenchmark(helper, "fluidhandler_transfer_fluid", size, OPERATIONS, h -> fluids(h, size), f -> {
            ResourceHandler<FluidResource> handler = new ResourceHandlerBattery<>(f.storage, IngredientComponent.FLUIDSTACK_CONVERTER, false);
            return i -> {
                FluidStack prototype = f.prototype(i);
                FluidResource resource = FluidResource.of(prototype);
                GameTestsBattery.insert(handler, resource, prototype.getAmount(), false);
                return GameTestsBattery.extract(handler, resource, prototype.getAmount(), false);
            };
        });
    }

    // Saving and loading, through compressed NBT as in save files

    protected static int persistenceOperations(int size) {
        return Math.max(3, Math.min(OPERATIONS, PERSISTENCE_OPERATION_TYPES / size));
    }

    protected static void storeSaveItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_save_item", size, persistenceOperations(size), h -> items(h, size),
                f -> i -> save(f).length);
    }

    protected static void storeLoadItem(GameTestHelper helper, int size) {
        runBenchmark(helper, "store_load_item", size, persistenceOperations(size), h -> items(h, size), f -> {
            byte[] file = save(f);
            return i -> load(f, file).store().getTypeCount();
        });
    }

    protected static void storeFileItem(GameTestHelper helper, int size) {
        testFileSize(helper, size);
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
         * @return The item handler index of the given prototype, as indexes follow the order in which types were added, after the empty index.
         */
        public int slot(int i) {
            return 1 + Math.floorMod(i, this.prototypes.size());
        }
    }

}
