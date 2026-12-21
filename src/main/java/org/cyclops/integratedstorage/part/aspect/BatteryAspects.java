package org.cyclops.integratedstorage.part.aspect;

import com.google.common.collect.Lists;
import org.apache.commons.lang3.tuple.Pair;
import net.minecraft.world.level.Level;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.integrateddynamics.api.part.PartTarget;
import org.cyclops.integrateddynamics.api.part.aspect.IAspect;
import org.cyclops.integrateddynamics.api.part.aspect.IAspectRead;
import org.cyclops.integrateddynamics.api.part.aspect.property.IAspectProperties;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeItemStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeDouble;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeList;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeListProxyFactories;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeListProxyNBTFactory;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeLong;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integrateddynamics.core.part.aspect.build.IAspectValuePropagator;
import org.cyclops.integrateddynamics.part.aspect.Aspects;
import org.cyclops.integrateddynamics.part.aspect.read.AspectReadBuilders;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;

/**
 * Aspects for Integrated Dynamics' readers that read what their adapters can not show for batteries,
 * because batteries share one capacity among all their types.
 * @author rubensworks
 */
public class BatteryAspects {

    public static void register() {
        PROXY_BATTERY_ITEMS = ValueTypeListProxyFactories.REGISTRY.register(new ValueTypeListProxyNBTFactory<>(
                ValueTypeListProxyPositionedBatteryItems.NAME, ValueTypeListProxyPositionedBatteryItems.class));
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

    public static ValueTypeListProxyNBTFactory<ValueObjectTypeItemStack, ValueObjectTypeItemStack.ValueItemStack, ValueTypeListProxyPositionedBatteryItems> PROXY_BATTERY_ITEMS;

    /**
     * @param pos A position.
     * @param component The ingredient component of the batteries to read.
     * @return The store of the battery at the position, or null if there is no battery of the given component.
     */
    @Nullable
    public static IIngredientStore<?, ?> getStore(DimPos pos, IngredientComponent<?, ?> component) {
        Level level = pos.getLevel(true);
        if (level == null) {
            return null;
        }
        return IModHelpers.get().getBlockEntityHelpers().get(level, pos.getBlockPos(), BlockEntityIngredientBattery.class)
                .filter(battery -> battery.getBatteryType().getIngredientComponent() == component)
                .map(BlockEntityIngredientBattery::getStore)
                .orElse(null);
    }

    /**
     * @param component The ingredient component of the batteries to read.
     * @return The store of the targeted battery, or null if the target is no battery of the given component.
     */
    public static IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> propGetStore(IngredientComponent<?, ?> component) {
        return input -> getStore(input.getLeft().getTarget().getPos(), component);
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

    public static final class Item {

        private static final IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> PROP_GET_STORE =
                propGetStore(IngredientComponent.ITEMSTACK);

        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_CAPACITY =
                AspectReadBuilders.BUILDER_LONG.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getCapacity).handle(AspectReadBuilders.PROP_GET_LONG, "batterycapacity").buildRead();
        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_USED =
                AspectReadBuilders.BUILDER_LONG.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getUsed).handle(AspectReadBuilders.PROP_GET_LONG, "batteryused").buildRead();
        public static final IAspectRead<ValueTypeDouble.ValueDouble, ValueTypeDouble> DOUBLE_FILLRATIO =
                AspectReadBuilders.BUILDER_DOUBLE.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "inventory")
                        .handle(BatteryAspects::getFillRatio).handle(AspectReadBuilders.PROP_GET_DOUBLE, "batteryfillratio").buildRead();
        // Unlike the generic inventory items aspect, this skips the empty index that the item handler needs to accept new types.
        public static final IAspectRead<ValueTypeList.ValueList, ValueTypeList> LIST_ITEMS =
                AspectReadBuilders.BUILDER_LIST.byMod(Reference.MOD_ID).appendKind("inventory")
                        .handle(input -> ValueTypeList.ValueList.ofFactory(new ValueTypeListProxyPositionedBatteryItems(
                                input.getLeft().getTarget().getPos(), input.getLeft().getTarget().getSide())), "batteryitems").buildRead();

    }

    public static final class Fluid {

        private static final IAspectValuePropagator<Pair<PartTarget, IAspectProperties>, IIngredientStore<?, ?>> PROP_GET_STORE =
                propGetStore(IngredientComponent.FLUIDSTACK);

        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_CAPACITY =
                AspectReadBuilders.BUILDER_LONG.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getCapacity).handle(AspectReadBuilders.PROP_GET_LONG, "batterycapacity").buildRead();
        public static final IAspectRead<ValueTypeLong.ValueLong, ValueTypeLong> LONG_USED =
                AspectReadBuilders.BUILDER_LONG.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getUsed).handle(AspectReadBuilders.PROP_GET_LONG, "batteryused").buildRead();
        public static final IAspectRead<ValueTypeDouble.ValueDouble, ValueTypeDouble> DOUBLE_FILLRATIO =
                AspectReadBuilders.BUILDER_DOUBLE.byMod(Reference.MOD_ID).handle(PROP_GET_STORE, "fluid")
                        .handle(BatteryAspects::getFillRatio).handle(AspectReadBuilders.PROP_GET_DOUBLE, "batteryfillratio").buildRead();

    }

}
