package org.cyclops.integratedstorage;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.apache.logging.log4j.Level;
import org.cyclops.cyclopscore.config.ConfigHandlerCommon;
import org.cyclops.cyclopscore.infobook.IInfoBookRegistry;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.cyclopscore.persist.world.GlobalCounters;
import org.cyclops.cyclopscore.proxy.IClientProxy;
import org.cyclops.cyclopscore.proxy.ICommonProxy;
import org.cyclops.integrateddynamics.IntegratedDynamics;
import org.cyclops.integrateddynamics.core.event.IntegratedDynamicsSetupEvent;
import org.cyclops.integrateddynamics.infobook.OnTheDynamicsOfIntegrationBook;
import org.cyclops.integratedstorage.advancement.criterion.BatteryFilterSetTriggerConfig;
import org.cyclops.integratedstorage.advancement.criterion.BatteryUpgradedTriggerConfig;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.IBatteryTypeRegistry;
import org.cyclops.integratedstorage.block.BlockIngredientBatteryConfig;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBatteryConfig;
import org.cyclops.integratedstorage.client.battery.BatteryTypeClients;
import org.cyclops.integratedstorage.command.CommandTestBattery;
import org.cyclops.integratedstorage.component.DataComponentCapacityConfig;
import org.cyclops.integratedstorage.component.DataComponentChannelConfig;
import org.cyclops.integratedstorage.component.DataComponentContentSummaryConfig;
import org.cyclops.integratedstorage.component.DataComponentLockedTypesConfig;
import org.cyclops.integratedstorage.component.DataComponentPendingStoreIdsConfig;
import org.cyclops.integratedstorage.component.DataComponentPriorityConfig;
import org.cyclops.integratedstorage.component.DataComponentStoreIdConfig;
import org.cyclops.integratedstorage.component.DataComponentVoidOverflowConfig;
import org.cyclops.integratedstorage.core.battery.BatteryTypeRegistry;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.gametest.*;
import org.cyclops.integratedstorage.item.BatteryItemChanges;
import org.cyclops.integratedstorage.inventory.container.ContainerIngredientBatteryConfig;
import org.cyclops.integratedstorage.loot.functions.LootFunctionCopyBatteryDataConfig;
import org.cyclops.integratedstorage.part.aspect.BatteryAspects;
import org.cyclops.integratedstorage.proxy.ClientProxy;
import org.cyclops.integratedstorage.proxy.CommonProxy;
import org.cyclops.integratedstorage.recipe.RecipeBatteryCombinationConfig;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/**
 * The main mod class of this mod.
 * @author rubensworks (aka kroeserr)
 *
 */
@Mod(Reference.MOD_ID)
public class IntegratedStorage extends ModBaseNeoForge<IntegratedStorage> {

    /**
     * The unique instance of this mod.
     */
    public static IntegratedStorage _instance;

    public static GlobalCounters.Access globalCounters = null;

    public IntegratedStorage(IEventBus modEventBus) {
        super(Reference.MOD_ID, (instance) -> _instance = instance, modEventBus);

        registerWorldStorage(globalCounters = new GlobalCounters.Access(this));

        getRegistryManager().addRegistry(IBatteryTypeRegistry.class, BatteryTypeRegistry.getInstance());

        // Battery types need the registry, so their blocks are registered here instead of in onConfigsRegister
        for (IBatteryType<?, ?> batteryType : List.of(BatteryTypes.ITEM, BatteryTypes.FLUID)) {
            getConfigHandler().addConfigurable(new BlockIngredientBatteryConfig(this, batteryType, false));
            getConfigHandler().addConfigurable(new BlockIngredientBatteryConfig(this, batteryType, true));
            getConfigHandler().addConfigurable(new BlockEntityIngredientBatteryConfig(this, batteryType));
        }

        if (getModHelpers().getMinecraftHelpers().isClientSide()) {
            BatteryTypeClients.register(this);
        }

        NeoForge.EVENT_BUS.addListener(StoreManager::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(StoreManager::onServerStopped);
        NeoForge.EVENT_BUS.addListener(StoreManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(StoreManager::onLevelSave);
        NeoForge.EVENT_BUS.addListener(BatteryItemChanges::onServerTick);
        NeoForge.EVENT_BUS.addListener(BatteryItemChanges::onServerStopped);
        modEventBus.addListener(this::onSetup);
    }

    @Override
    public void onConfigsRegister(ConfigHandlerCommon configHandler) {
        super.onConfigsRegister(configHandler);

        configHandler.addConfigurable(new GeneralConfig());

        configHandler.addConfigurable(new DataComponentStoreIdConfig());
        configHandler.addConfigurable(new DataComponentCapacityConfig());
        configHandler.addConfigurable(new DataComponentContentSummaryConfig());
        configHandler.addConfigurable(new DataComponentPriorityConfig());
        configHandler.addConfigurable(new DataComponentChannelConfig());
        configHandler.addConfigurable(new DataComponentPendingStoreIdsConfig());
        configHandler.addConfigurable(new DataComponentLockedTypesConfig());
        configHandler.addConfigurable(new DataComponentVoidOverflowConfig());

        configHandler.addConfigurable(new LootFunctionCopyBatteryDataConfig());

        configHandler.addConfigurable(new BatteryUpgradedTriggerConfig());
        configHandler.addConfigurable(new BatteryFilterSetTriggerConfig());

        configHandler.addConfigurable(new ContainerIngredientBatteryConfig());

        configHandler.addConfigurable(new RecipeBatteryCombinationConfig());
    }

    @Override
    protected void setup(FMLCommonSetupEvent event) {
        super.setup(event);
        BatteryTypeRegistry.getInstance().indexComponents();
    }

    protected void onSetup(IntegratedDynamicsSetupEvent event) {
        BatteryAspects.register();
        IntegratedDynamics._instance.getRegistryManager().getRegistry(IInfoBookRegistry.class)
                .registerSection(this,
                        OnTheDynamicsOfIntegrationBook.getInstance(), "info_book.integrateddynamics.manual",
                        "/data/" + Reference.MOD_ID + "/info/storage_info.xml");
        IntegratedDynamics._instance.getRegistryManager().getRegistry(IInfoBookRegistry.class)
                .registerSection(this,
                        OnTheDynamicsOfIntegrationBook.getInstance(), "info_book.integrateddynamics.tutorials",
                        "/data/" + Reference.MOD_ID + "/info/storage_tutorials.xml");
    }

    @Override
    protected LiteralArgumentBuilder<CommandSourceStack> constructBaseCommand(Commands.CommandSelection selection, CommandBuildContext context) {
        LiteralArgumentBuilder<CommandSourceStack> root = super.constructBaseCommand(selection, context);
        root.then(CommandTestBattery.make());
        return root;
    }

    @Override
    protected CreativeModeTab.Builder constructDefaultCreativeModeTab(CreativeModeTab.Builder builder) {
        return super.constructDefaultCreativeModeTab(builder)
                .icon(() -> new ItemStack(RegistryEntries.BLOCK_ITEM_BATTERY.get()));
    }

    @Override
    protected IClientProxy constructClientProxy() {
        return new ClientProxy();
    }

    @Override
    protected ICommonProxy constructCommonProxy() {
        return new CommonProxy();
    }

    @Override
    public Class<?>[] getGameTestClasses() {
        // Benchmarks run without the other tests, as the structures of finished tests stay in the world and keep ticking
        if (GameTestsPerformance.isBenchmarkingEnabled()) {
            return new Class<?>[]{
                    GameTestsPerformance.class,
                    GameTestsPerformanceStore.class,
            };
        }
        return new Class<?>[] {
                GameTestsAdvancements.class,
                GameTestsBattery.class,
                GameTestsBatteryAbsorb.class,
                GameTestsBatteryAspects.class,
                GameTestsBatteryCapabilities.class,
                GameTestsBatteryCombination.class,
                GameTestsBatteryComparator.class,
                GameTestsBatteryCreativeBinding.class,
                GameTestsBatteryEnergy.class,
                GameTestsBatteryFilter.class,
                GameTestsBatteryItem.class,
                GameTestsBatteryItemCapabilities.class,
                GameTestsBatteryTransactions.class,
                GameTestsBatteryLockVoid.class,
                GameTestsBatteryNetwork.class,
                GameTestsBatterySettings.class,
                GameTestsCommandTestBattery.class,
                GameTestsContentSummary.class,
                GameTestsIngredientStore.class,
                GameTestsPerformance.class,
                GameTestsPerformanceStore.class,
                GameTestsStoreManager.class,
                GameTestsStoreOwnership.class,
                GameTestsStoreSerializer.class,
        };
    }

    /**
     * Log a new info message for this mod.
     * @param message The message to show.
     */
    public static void clog(String message) {
        clog(Level.INFO, message);
    }

    /**
     * Log a new message of the given level for this mod.
     * @param level The level in which the message must be shown.
     * @param message The message to show.
     */
    public static void clog(Level level, String message) {
        IntegratedStorage._instance.getLoggerHelper().log(level, message);
    }

}
