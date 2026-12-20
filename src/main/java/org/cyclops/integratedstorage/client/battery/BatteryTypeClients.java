package org.cyclops.integratedstorage.client.battery;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.client.gui.tooltip.ClientBatteryTooltip;
import org.cyclops.integratedstorage.client.render.blockentity.ItemModelBatteryAnimated;
import org.cyclops.integratedstorage.client.render.blockentity.ItemStackBlockEntityIngredientBatteryRender;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.item.BatteryTooltip;

/**
 * Client handlers of the battery types of this mod.
 * @author rubensworks
 */
public final class BatteryTypeClients {

    /**
     * The special model renderer of the contents of battery items, which battery item models of other mods can also use.
     */
    public static final Identifier SPECIAL_MODEL_BATTERY = Identifier.fromNamespaceAndPath(Reference.MOD_ID, "battery");
    /**
     * The item model that marks battery items with animated contents as animated.
     */
    public static final Identifier ITEM_MODEL_BATTERY_ANIMATED = Identifier.fromNamespaceAndPath(Reference.MOD_ID, "battery_animated");

    private BatteryTypeClients() {
    }

    /**
     * Add the client registry to the given mod, and register the handlers of this mod's battery types.
     * @param mod This mod.
     */
    public static void register(ModBaseNeoForge<?> mod) {
        mod.getRegistryManager().addRegistry(IBatteryTypeClientRegistry.class, BatteryTypeClientRegistry.getInstance());
        BatteryTypeClientRegistry.getInstance().register(BatteryTypes.ITEM, new ItemBatteryTypeClient());
        BatteryTypeClientRegistry.getInstance().register(BatteryTypes.FLUID, new FluidBatteryTypeClient());
        mod.getModEventBus().addListener((RegisterSpecialModelRendererEvent event)
                -> event.register(SPECIAL_MODEL_BATTERY, ItemStackBlockEntityIngredientBatteryRender.Unbaked.MAP_CODEC));
        mod.getModEventBus().addListener((RegisterItemModelsEvent event)
                -> event.register(ITEM_MODEL_BATTERY_ANIMATED, ItemModelBatteryAnimated.Unbaked.MAP_CODEC));
        mod.getModEventBus().addListener((RegisterClientTooltipComponentFactoriesEvent event)
                -> event.register(BatteryTooltip.class, ClientBatteryTooltip::new));
    }

}
