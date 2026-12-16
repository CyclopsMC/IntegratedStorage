package org.cyclops.integratedstorage;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.Level;
import org.cyclops.cyclopscore.config.ConfigHandler;
import org.cyclops.cyclopscore.init.ModBaseVersionable;
import org.cyclops.cyclopscore.persist.world.GlobalCounters;
import org.cyclops.cyclopscore.proxy.IClientProxy;
import org.cyclops.cyclopscore.proxy.ICommonProxy;
import org.cyclops.integratedstorage.proxy.ClientProxy;
import org.cyclops.integratedstorage.proxy.CommonProxy;
import org.cyclops.integratedstorage.api.battery.BatteryTypes;
import org.cyclops.integratedstorage.core.battery.FluidBatteryType;
import org.cyclops.integratedstorage.core.battery.ItemBatteryType;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The main mod class of this mod.
 * @author rubensworks (aka kroeserr)
 *
 */
@Mod(Reference.MOD_ID)
public class IntegratedStorage extends ModBaseVersionable<IntegratedStorage> {

    /**
     * The unique instance of this mod.
     */
    public static IntegratedStorage _instance;

    public static GlobalCounters globalCounters = null;

    public IntegratedStorage(IEventBus modEventBus) {
        super(Reference.MOD_ID, (instance) -> _instance = instance, modEventBus);

        registerWorldStorage(globalCounters = new GlobalCounters(this));

        BatteryTypes.register(ItemBatteryType.INSTANCE);
        BatteryTypes.register(FluidBatteryType.INSTANCE);

        NeoForge.EVENT_BUS.addListener(StoreManager::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(StoreManager::onServerStopped);
        NeoForge.EVENT_BUS.addListener(StoreManager::onServerTick);
    }

    @Override
    public void onConfigsRegister(ConfigHandler configHandler) {
        super.onConfigsRegister(configHandler);

        configHandler.addConfigurable(new GeneralConfig());
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected IClientProxy constructClientProxy() {
        return new ClientProxy();
    }

    @Override
    protected ICommonProxy constructCommonProxy() {
        return new CommonProxy();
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
