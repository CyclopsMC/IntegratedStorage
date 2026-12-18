package org.cyclops.integratedstorage.part.aspect;

import com.google.common.collect.Lists;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.tuple.Pair;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.helper.BlockEntityHelpers;
import org.cyclops.integrateddynamics.api.part.PartTarget;
import org.cyclops.integrateddynamics.api.part.aspect.IAspect;
import org.cyclops.integrateddynamics.api.part.aspect.IAspectRead;
import org.cyclops.integrateddynamics.api.part.aspect.property.IAspectProperties;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeItemStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeDouble;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeList;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeLong;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integrateddynamics.core.part.aspect.build.IAspectValuePropagator;
import org.cyclops.integrateddynamics.part.aspect.Aspects;
import org.cyclops.integrateddynamics.part.aspect.read.AspectReadBuilders;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Aspects for Integrated Dynamics' readers that read what their adapters can not show for batteries,
 * because batteries share one capacity among all their types.
 * @author rubensworks
 */
public class BatteryAspects {

    public static void register() {
        Aspects.REGISTRY.register(PartTypes.INVENTORY_READER, Lists.<IAspect>newArrayList(
                Item.LONG_CAPACITY,
                Item.LONG_USED,
                Item.DOUBLE_FILLRATIO,
                Item.LIST_ITEMS
        ));
        Aspects.REGISTRY.register(PartTypes.FLUID_READER, Lists.<IAspect>newArrayList(
                Fluid.LONG_CAPACITY,
                Fluid.LONG_USED,
                Fluid.DOUBLE_FILLRATIO
        ));
    }

    /**
     * @param component The ingredient component of the batteries to read.
     * @return The store of the targeted battery, or null if the target is no battery of the given component.
     */
    public static IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> propGetStore(IngredientComponent<?, ?> component) {
        return input -> BlockEntityHelpers.get(input.getLeft().getTarget().getPos(), BlockEntityIngredientBattery.class)
                .filter(battery -> battery.getBatteryType().getIngredientComponent() == component)
                .map(BlockEntityIngredientBattery::getStore)
                .orElse(null);
    }

    public static long getCapacity(@Nullable IIngredientStore<?, ?> store) {
        return store == null ? 0 : store.getCapacity();
    }

    public static long getUsed(@Nullable IIngredientStore<?, ?> store) {
        return store == null ? 0 : store.getUsed();
    }

    public static double getFillRatio(@Nullable IIngredientStore<?, ?> store) {
        long capacity = getCapacity(store);
        return capacity <= 0 ? 0 : Math.clamp((double) getUsed(store) / capacity, 0, 1);
    }

    @SuppressWarnings("unchecked")
    public static ValueTypeList.ValueList getItems(@Nullable IIngredientStore<?, ?> store, int limit) {
        List<ValueObjectTypeItemStack.ValueItemStack> values = Lists.newArrayList();
        if (store != null) {
            Iterator<Map.Entry<ItemStack, Long>> it = ((IIngredientStore<ItemStack, Integer>) store).iterate();
            while (it.hasNext() && values.size() < limit) {
                Map.Entry<ItemStack, Long> entry = it.next();
                values.add(ValueObjectTypeItemStack.ValueItemStack.of(entry.getKey().copyWithCount((int) Math.min(entry.getValue(), Integer.MAX_VALUE))));
            }
        }
        return ValueTypeList.ValueList.ofList(ValueTypes.OBJECT_ITEMSTACK, values);
    }

    public static final class Item {

        private static final IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> PROP_GET_STORE =
                propGetStore(IngredientComponent.ITEMSTACK);

        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_CAPACITY =
                AspectReadBuilders.BUILDER_LONG.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getCapacity).handle(AspectReadBuilders.PROP_GET_LONG, "batterycapacity").buildRead();
        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_USED =
                AspectReadBuilders.BUILDER_LONG.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getUsed).handle(AspectReadBuilders.PROP_GET_LONG, "batteryused").buildRead();
        public static final IAspectRead<ValueTypeDouble.ValueDouble, ValueTypeDouble> DOUBLE_FILLRATIO =
                AspectReadBuilders.BUILDER_DOUBLE.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getFillRatio).handle(AspectReadBuilders.PROP_GET_DOUBLE, "batteryfillratio").buildRead();
        // TODO: Remove when updating to NeoForge's transaction-based transfer API (MC 1.21.9+), see ItemHandlerBattery.
        public static final IAspectRead<ValueTypeList.ValueList, ValueTypeList> LIST_ITEMS =
                AspectReadBuilders.BUILDER_LIST.byMod(IntegratedStorage._instance).appendKind("inventory")
                        .handle(input -> getItems(PROP_GET_STORE.getOutput(input), GeneralConfig.aspectBatteryItemsLimit), "batteryitems").buildRead();

    }

    public static final class Fluid {

        private static final IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> PROP_GET_STORE =
                propGetStore(IngredientComponent.FLUIDSTACK);

        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_CAPACITY =
                AspectReadBuilders.BUILDER_LONG.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getCapacity).handle(AspectReadBuilders.PROP_GET_LONG, "batterycapacity").buildRead();
        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_USED =
                AspectReadBuilders.BUILDER_LONG.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getUsed).handle(AspectReadBuilders.PROP_GET_LONG, "batteryused").buildRead();
        public static final IAspectRead<ValueTypeDouble.ValueDouble, ValueTypeDouble> DOUBLE_FILLRATIO =
                AspectReadBuilders.BUILDER_DOUBLE.byMod(IntegratedStorage._instance).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getFillRatio).handle(AspectReadBuilders.PROP_GET_DOUBLE, "batteryfillratio").buildRead();

    }

}
