package org.cyclops.integratedstorage.client.battery;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.cyclops.cyclopscore.init.ModBaseNeoForge;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.client.gui.tooltip.ClientBatteryTooltip;
import org.cyclops.integratedstorage.client.render.blockentity.ItemStackBlockEntityIngredientBatteryRender;
import org.cyclops.integratedstorage.core.battery.BatteryTypes;
import org.cyclops.integratedstorage.item.BatteryTooltip;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

/**
 * Client handlers of the battery types of this mod.
 * @author rubensworks
 */
public final class BatteryTypeClients {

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
        mod.getModEventBus().addListener((RegisterClientExtensionsEvent event) -> registerItemRenderers(mod, event));
        mod.getModEventBus().addListener((RegisterClientTooltipComponentFactoriesEvent event)
                -> event.register(BatteryTooltip.class, ClientBatteryTooltip::new));
    }

    // Battery items of other mods are left to them, as their models need to use the renderer
    protected static void registerItemRenderers(ModBaseNeoForge<?> mod, RegisterClientExtensionsEvent event) {
        IClientItemExtensions extensions = new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new ItemStackBlockEntityIngredientBatteryRender();
                }
                return renderer;
            }
        };
        Item[] items = BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getKey().location().getNamespace().equals(mod.getModId())
                        && entry.getValue() instanceof ItemBlockIngredientBattery)
                .map(java.util.Map.Entry::getValue)
                .toArray(Item[]::new);
        event.registerItem(extensions, items);
    }

}
