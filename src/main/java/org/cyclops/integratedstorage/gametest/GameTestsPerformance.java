package org.cyclops.integratedstorage.gametest;

import com.google.common.math.Stats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import org.cyclops.cyclopscore.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.TimeUtil;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.apache.logging.log4j.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.Wrapper;
import org.cyclops.integrateddynamics.GeneralConfig;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.diagnostics.NetworkDiagnostics;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.capability.ingredient.IngredientComponentStorageBattery;
import org.cyclops.integratedstorage.command.CommandTestBattery;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Game tests for performance benchmarking of batteries in the world and in networks.
 * Tick times are measured in the same way as Integrated Dynamics and Integrated Tunnels do.
 * Results are written to runs/gameTestServer/logs/benchmark_results.txt for CI processing.
 *
 * These tests only do actual work when the PERFORMANCE_BENCHMARK_ENABLED environment variable is set,
 * so that regular game test runs are not slowed down by them.
 *
 * @author rubensworks
 */
public class GameTestsPerformance {

    public static final int EXECUTION_SECONDS = 10;
    public static final int WARMUP_TICKS = 200;
    public static final int TIMEOUT_TICKS = (EXECUTION_SECONDS + 20) * 20;
    public static final String TEMPLATE_EMPTY = "integratedstorage:empty10";
    /**
     * The width of the template, so the maximum number of blocks along a horizontal axis.
     */
    public static final int GRID = 10;

    /**
     * The quantity of each type in batteries that are filled for benchmarks.
     */
    public static final long AMOUNT = 100_000;
    /**
     * Free capacity of batteries that are filled for benchmarks, so that inserts are not refused.
     */
    public static final long HEADROOM = 100_000_000;
    /**
     * The number of distinct item and fluid prototypes that can be requested.
     */
    public static final int MAX_PROTOTYPES = 100_000;

    /**
     * The number of batteries in the network benchmarks, each with its own types.
     */
    public static final int NETWORK_BATTERIES = GRID;
    public static final BlockPos NETWORK_CABLE = new BlockPos(0, 1, 1);

    private static final String RESULTS_FILE = "logs/benchmark_results.txt";

    private static List<ItemStack> itemPrototypes;
    private static List<FluidStack> fluidPrototypes;

    /**
     * Check if performance benchmarking is enabled via environment variable.
     *
     * @return true if PERFORMANCE_BENCHMARK_ENABLED environment variable is set to "true"
     */
    static boolean isBenchmarkingEnabled() {
        String envVar = System.getenv("PERFORMANCE_BENCHMARK_ENABLED");
        if (envVar != null && "true".equalsIgnoreCase(envVar)) {
            return true;
        }
        String sysProp = System.getProperty("PERFORMANCE_BENCHMARK_ENABLED");
        return sysProp != null && "true".equalsIgnoreCase(sysProp);
    }

    static {
        if (isBenchmarkingEnabled()) {
            // Initialize empty file
            writeResults(new ArrayList<>(), false);
        }
    }

    static void ensureResultsDirectory() {
        try {
            Files.createDirectories(Paths.get("logs"));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static synchronized void writeResults(List<String> results, boolean append) {
        try {
            String content = String.join("\n", results);
            if (append && Files.exists(Paths.get(RESULTS_FILE))) {
                String existingString = Files.readString(Paths.get(RESULTS_FILE));
                content = (existingString.isEmpty() ? content : existingString + content) + "\n";
            }
            Files.write(Paths.get(RESULTS_FILE), content.getBytes());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * @param level The level whose features are used.
     * @param count The number of prototypes.
     * @return Distinct item prototypes that batteries can store, as named variants of each item.
     *         Every prototype has a name, so that the cost per type does not change with the count.
     */
    static synchronized List<ItemStack> itemPrototypes(ServerLevel level, int count) {
        if (itemPrototypes == null) {
            List<Item> items = BuiltInRegistries.ITEM.stream()
                    .filter(item -> item != Items.AIR && item.isEnabled(level.enabledFeatures()))
                    .filter(item -> BatteryTypes.ITEM.canStore(new ItemStack(item)))
                    .toList();
            List<ItemStack> prototypes = new ArrayList<>(MAX_PROTOTYPES);
            for (int i = 0; i < MAX_PROTOTYPES; i++) {
                ItemStack prototype = new ItemStack(items.get(i % items.size()));
                prototype.set(DataComponents.CUSTOM_NAME, Component.literal("Variant " + i / items.size()));
                prototypes.add(prototype);
            }
            itemPrototypes = prototypes;
        }
        return itemPrototypes.subList(0, count);
    }

    /**
     * @param count The number of prototypes.
     * @return Distinct fluid prototypes, as named variants of each source fluid.
     *         Every prototype has a name, so that the cost per type does not change with the count.
     */
    static synchronized List<FluidStack> fluidPrototypes(int count) {
        if (fluidPrototypes == null) {
            List<Fluid> fluids = BuiltInRegistries.FLUID.stream()
                    .filter(fluid -> fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState()))
                    .toList();
            List<FluidStack> prototypes = new ArrayList<>(MAX_PROTOTYPES);
            for (int i = 0; i < MAX_PROTOTYPES; i++) {
                FluidStack prototype = new FluidStack(fluids.get(i % fluids.size()), 1);
                prototype.set(DataComponents.CUSTOM_NAME, Component.literal("Variant " + i / fluids.size()));
                prototypes.add(prototype);
            }
            fluidPrototypes = prototypes;
        }
        return fluidPrototypes.subList(0, count);
    }

    /**
     * @return An item battery with {@link #AMOUNT} of each prototype and {@link #HEADROOM} free capacity.
     */
    static ItemStack filledItemBattery(List<ItemStack> prototypes) {
        long[] amounts = new long[prototypes.size()];
        Arrays.fill(amounts, AMOUNT);
        return CommandTestBattery.createBattery(BatteryTypes.ITEM, RegistryEntries.BLOCK_ITEM_BATTERY.get(), prototypes, amounts,
                getCapacity(BatteryTypes.ITEM, prototypes, amounts));
    }

    /**
     * @return The capacity for the given amounts of the given prototypes, with {@link #HEADROOM} free capacity.
     */
    static <T, M> long getCapacity(IBatteryType<T, M> batteryType, List<T> prototypes, long[] amounts) {
        return CommandTestBattery.getRequiredCapacity(batteryType.getCapacityPolicy(), prototypes, amounts) + HEADROOM;
    }

    /*
     * Network observation: the cost of observing batteries that hold many types, with continuous changes,
     * while a reader keeps the network observed.
     * Batteries push their changes, so this cost must stay flat with the number of types,
     * while polling them scales with their contents.
     */

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_push_100")
    public void testPerformanceNetworkPush100(GameTestHelper helper) {
        testNetwork(helper, true, 10);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_poll_100")
    public void testPerformanceNetworkPoll100(GameTestHelper helper) {
        testNetwork(helper, false, 10);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_push_10000")
    public void testPerformanceNetworkPush10000(GameTestHelper helper) {
        testNetwork(helper, true, 1_000);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_poll_10000")
    public void testPerformanceNetworkPoll10000(GameTestHelper helper) {
        testNetwork(helper, false, 1_000);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_push_100000")
    public void testPerformanceNetworkPush100000(GameTestHelper helper) {
        testNetwork(helper, true, 10_000);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_network_poll_100000")
    public void testPerformanceNetworkPoll100000(GameTestHelper helper) {
        testNetwork(helper, false, 10_000);
    }

    /*
     * World traffic: the server tick cost of batteries that hoppers continuously insert into and extract from,
     * compared to chests in the same setup.
     */

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_hoppers_chests")
    public void testPerformanceHoppersChests(GameTestHelper helper) {
        testHoppers(helper, false);
    }

    @GameTest(template = TEMPLATE_EMPTY, timeoutTicks = TIMEOUT_TICKS, environment = Reference.MOD_ID + ":performance_hoppers_batteries")
    public void testPerformanceHoppersBatteries(GameTestHelper helper) {
        testHoppers(helper, true);
    }

    protected static void testNetwork(GameTestHelper helper, boolean push, int typesPerBattery) {
        if (!isBenchmarkingEnabled()) {
            IntegratedStorage.clog(Level.INFO, "Performance benchmarking disabled (PERFORMANCE_BENCHMARK_ENABLED not set)");
            helper.succeed();
            return;
        }

        int size = NETWORK_BATTERIES * typesPerBattery;
        List<ItemStack> prototypes = itemPrototypes(helper.getLevel(), size);
        Integer exact = IngredientComponent.ITEMSTACK.getMatcher().getExactMatchNoQuantityCondition();
        List<BlockPos> positions = new ArrayList<>();
        List<BlockEntityIngredientBattery> batteries = new ArrayList<>();
        for (int i = 0; i < NETWORK_BATTERIES; i++) {
            BlockPos cable = NETWORK_CABLE.east(i);
            GameTestsBatteryNetwork.cable(helper, cable);
            positions.add(cable);
        }
        for (int i = 0; i < NETWORK_BATTERIES; i++) {
            BlockPos pos = NETWORK_CABLE.east(i).south();
            List<ItemStack> types = prototypes.subList(i * typesPerBattery, (i + 1) * typesPerBattery);
            batteries.add(GameTestsBattery.place(helper, pos, filledItemBattery(types)));
            positions.add(pos);
        }

        boolean pushBefore = GeneralConfig.ingredientNetworkObserverEnablePush;
        boolean multithreadingBefore = GeneralConfig.ingredientNetworkObserverEnableMultithreading;
        GeneralConfig.ingredientNetworkObserverEnablePush = push;
        // Observing on the server thread makes the measured observer times independent of thread scheduling
        GeneralConfig.ingredientNetworkObserverEnableMultithreading = false;
        int[] tick = {0};
        helper.onEachTick(() -> {
            // Alternate inserting and extracting a unit of a different type in each battery
            int t = tick[0]++;
            for (int i = 0; i < batteries.size(); i++) {
                BlockEntityIngredientBattery battery = batteries.get(i);
                if (!battery.isRemoved() && battery.getIngredientStorage() instanceof IngredientComponentStorageBattery<?, ?> storage) {
                    IngredientComponentStorageBattery<ItemStack, Integer> itemStorage = (IngredientComponentStorageBattery<ItemStack, Integer>) storage;
                    ItemStack prototype = prototypes.get(i * typesPerBattery + (t / 2) % typesPerBattery);
                    if (t % 2 == 0) {
                        itemStorage.insert(prototype, false);
                    } else {
                        itemStorage.extract(prototype, exact, false);
                    }
                }
            }
            // Like a part that reads the network every tick
            NetworkHelpers.getIngredientNetwork(NetworkHelpers.getNetwork(helper.getLevel(), helper.absolutePos(NETWORK_CABLE), null), IngredientComponent.ITEMSTACK)
                    .ifPresent(IPositionedAddonsNetworkIngredients::scheduleObservation);
        });

        measure(helper, push ? "network_push" : "network_poll", size, true, () -> {
            GeneralConfig.ingredientNetworkObserverEnablePush = pushBefore;
            GeneralConfig.ingredientNetworkObserverEnableMultithreading = multithreadingBefore;
            clear(helper, positions);
        });
    }

    protected static void testHoppers(GameTestHelper helper, boolean batteries) {
        if (!isBenchmarkingEnabled()) {
            IntegratedStorage.clog(Level.INFO, "Performance benchmarking disabled (PERFORMANCE_BENCHMARK_ENABLED not set)");
            helper.succeed();
            return;
        }

        // Each column moves items from a filled hopper, through the battery or chest, into a hopper and a chest below
        List<Item> items = List.of(Items.STONE, Items.DIRT, Items.COBBLESTONE, Items.SAND, Items.GRAVEL, Items.OAK_LOG,
                Items.OAK_PLANKS, Items.GLASS, Items.IRON_INGOT, Items.GOLD_INGOT, Items.REDSTONE, Items.COAL);
        List<BlockPos> positions = new ArrayList<>();
        for (int x = 0; x < GRID; x++) {
            for (int z = 0; z < GRID; z++) {
                BlockPos bottom = new BlockPos(x, 1, z);
                helper.setBlock(bottom, Blocks.CHEST);
                helper.setBlock(bottom.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
                helper.setBlock(bottom.above(2), batteries ? RegistryEntries.BLOCK_ITEM_BATTERY.get() : Blocks.CHEST);
                BlockPos top = bottom.above(3);
                helper.setBlock(top, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
                if (helper.getLevel().getBlockEntity(helper.absolutePos(top)) instanceof Container hopper) {
                    for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
                        Item item = items.get((x * GRID + z + slot) % items.size());
                        hopper.setItem(slot, new ItemStack(item, item.getDefaultMaxStackSize()));
                    }
                }
                for (int y = 0; y < 4; y++) {
                    positions.add(bottom.above(y));
                }
            }
        }

        measure(helper, batteries ? "hoppers_batteries" : "hoppers_chests", GRID * GRID, false, () -> clear(helper, positions));
    }

    /**
     * Measure tick times after warming up, and append them to the benchmark results.
     * @param helper The game test helper.
     * @param preset The benchmark name.
     * @param size The benchmark size.
     * @param network If the tick time of networks must be measured as well.
     * @param cleanup Removes the measured setup.
     */
    protected static void measure(GameTestHelper helper, String preset, int size, boolean network, Runnable cleanup) {
        ensureResultsDirectory();

        String measurementId = preset + "_" + size + "_" + System.currentTimeMillis();
        Wrapper<UUID> measurementUUID = new Wrapper<>();
        Wrapper<Boolean> done = new Wrapper<>(false);
        helper.runAfterDelay(WARMUP_TICKS, () -> {
            if (network) {
                measurementUUID.set(NetworkDiagnostics.getInstance().startMeasurementWithoutPlayer(measurementId, EXECUTION_SECONDS));
            }
        });
        helper.runAfterDelay(WARMUP_TICKS + EXECUTION_SECONDS * 20, () -> done.set(true));

        helper.succeedWhen(() -> {
            String result;
            if (network) {
                if (measurementUUID.get() == null || !NetworkDiagnostics.getInstance().isMeasurementComplete(measurementUUID.get())) {
                    throw new GameTestAssertException(Component.literal("Measurement did not complete in time: " + measurementId), (int) helper.getTick());
                }
                double avgTickTime = NetworkDiagnostics.getInstance().getMeasurementAverageTickTime(measurementUUID.get());
                NetworkDiagnostics.getInstance().clearMeasurement(measurementUUID.get());
                result = String.format("preset=%s size=%d avgNetworkTickTime=%.4f avgServerTickTime=%.2f", preset, size, avgTickTime, getServerTickTime(helper));
            } else {
                if (!done.get()) {
                    throw new GameTestAssertException(Component.literal("Measurement did not complete in time: " + measurementId), (int) helper.getTick());
                }
                result = String.format("preset=%s size=%d avgServerTickTime=%.2f", preset, size, getServerTickTime(helper));
            }
            IntegratedStorage.clog(Level.INFO, "Benchmark " + result);
            writeResults(List.of(result), true);
            cleanup.run();
        });
    }

    /**
     * @return The average server tick time in milliseconds over the last 100 ticks.
     */
    protected static double getServerTickTime(GameTestHelper helper) {
        return Stats.meanOf(helper.getLevel().getServer().getTickTimesNanos()) / TimeUtil.NANOSECONDS_PER_MILLISECOND;
    }

    /**
     * Remove the blocks at the given positions, without dropping container contents.
     * Leaving them behind would keep them ticking for the remainder of the server run,
     * which distorts the measurements of all tests that run afterwards.
     */
    protected static void clear(GameTestHelper helper, List<BlockPos> positions) {
        for (BlockPos pos : positions) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof Container container) {
                container.clearContent();
            }
            helper.setBlock(pos, Blocks.AIR);
        }
    }

}
