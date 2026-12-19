package org.cyclops.integratedstorage.part.aspect;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeItemStack;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeListProxyPositioned;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.stream.IntStream;

/**
 * A list proxy for the items in the item battery at a certain position, with their full amounts.
 * Only the position is serialized, and the items are read from the battery when they are accessed.
 * @author rubensworks
 */
public class ValueTypeListProxyPositionedBatteryItems extends ValueTypeListProxyPositioned<ValueObjectTypeItemStack, ValueObjectTypeItemStack.ValueItemStack> {

    public static final ResourceLocation NAME = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "positioned_battery_items");

    public ValueTypeListProxyPositionedBatteryItems(DimPos pos, Direction side) {
        super(NAME, ValueTypes.OBJECT_ITEMSTACK, pos, side);
    }

    public ValueTypeListProxyPositionedBatteryItems() {
        this(null, null);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    protected IIngredientStore<ItemStack, Integer> getStore() {
        return getPos() == null ? null : (IIngredientStore<ItemStack, Integer>) BatteryAspects.getStore(getPos(), IngredientComponent.ITEMSTACK);
    }

    protected static ValueObjectTypeItemStack.ValueItemStack get(@Nullable IIngredientStore<ItemStack, Integer> store, int index) {
        if (store == null || index < 0 || index >= store.getTypeCount()) {
            return ValueObjectTypeItemStack.ValueItemStack.of(ItemStack.EMPTY);
        }
        int count = (int) Math.min(store.getSlotQuantity(index), Integer.MAX_VALUE);
        return ValueObjectTypeItemStack.ValueItemStack.of(store.getSlotPrototype(index).copyWithCount(count));
    }

    @Override
    public int getLength() {
        IIngredientStore<ItemStack, Integer> store = getStore();
        return store == null ? 0 : store.getTypeCount();
    }

    @Override
    public ValueObjectTypeItemStack.ValueItemStack get(int index) {
        return get(getStore(), index);
    }

    @Override
    public Iterator<ValueObjectTypeItemStack.ValueItemStack> iterator() {
        // Look up the store once, instead of for each element
        IIngredientStore<ItemStack, Integer> store = getStore();
        int length = store == null ? 0 : store.getTypeCount();
        return IntStream.range(0, length).mapToObj(index -> get(store, index)).iterator();
    }

}
