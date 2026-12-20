package org.cyclops.integratedstorage.proxy;

import net.neoforged.neoforge.common.NeoForge;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.cyclopscore.proxy.ClientProxyComponent;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.client.render.blockentity.BatteryFocus;

/**
 * Proxy for the client side.
 *
 * @author rubensworks
 *
 */
public class ClientProxy extends ClientProxyComponent {

    public ClientProxy() {
        super(new CommonProxy());
    }

    @Override
    public ModBaseNeoForge getMod() {
        return IntegratedStorage._instance;
    }

    @Override
    public void registerEventHooks() {
        super.registerEventHooks();
        NeoForge.EVENT_BUS.addListener(BatteryFocus.getInstance()::onRenderFrame);
    }

}
