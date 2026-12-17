package org.cyclops.integratedstorage.recipe;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.cyclops.integrateddynamics.core.recipe.type.RecipeCapacityCombinationBase;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.persist.StoreManager;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Recipe for combining batteries of the same type into one battery with their summed capacity and contents.
 *
 * The result only refers to the stores of the inputs, so that determining it has no side effects.
 * The stores are merged into a new store when the result is crafted, see {@link ItemBlockIngredientBattery}.
 *
 * @author rubensworks
 */
public class RecipeBatteryCombination extends RecipeCapacityCombinationBase {

    private final long maxCapacity;

    public RecipeBatteryCombination(Ingredient batteryItem, long maxCapacity) {
        super(batteryItem);
        this.maxCapacity = maxCapacity;
    }

    public long getMaxCapacity() {
        return maxCapacity;
    }

    /**
     * @param level The level.
     * @param battery A battery item.
     * @return The highest maximum capacity of the combination recipes for the battery, or empty if it has none.
     */
    public static OptionalLong getMaxCapacity(Level level, ItemStack battery) {
        return level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .map(RecipeHolder::value)
                .filter(recipe -> recipe instanceof RecipeBatteryCombination combination && combination.getItem().test(battery))
                .mapToLong(recipe -> ((RecipeBatteryCombination) recipe).getMaxCapacity())
                .max();
    }

    @Override
    public long getMaxCombinedCapacity() {
        return maxCapacity;
    }

    @Override
    protected long getCapacity(ItemStack input) {
        // Invalid inputs exceed every maximum, so that they have no output
        return input.getItem() instanceof ItemBlockIngredientBattery battery && !battery.isCreative()
                ? battery.getCapacity(input) : Long.MAX_VALUE;
    }

    @Override
    protected void setCapacity(ItemStack output, long capacity) {
        output.set(RegistryEntries.COMPONENT_CAPACITY, capacity);
    }

    @Override
    protected boolean combineContents(List<ItemStack> inputs, ItemStack output) {
        if (!inputs.stream().allMatch(input -> input.getItem() == output.getItem())) {
            return false;
        }

        // Each store can only be merged once
        IntList storeIds = new IntArrayList();
        for (ItemStack input : inputs) {
            for (int storeId : ItemBlockIngredientBattery.getStoreIds(input)) {
                if (storeIds.contains(storeId)) {
                    return false;
                }
                storeIds.add(storeId);
            }
        }
        if (!storeIds.isEmpty()) {
            output.set(RegistryEntries.COMPONENT_PENDING_STORE_IDS, List.copyOf(storeIds));
            output.set(RegistryEntries.COMPONENT_CONTENT_SUMMARY, estimateContentSummary(inputs, output));
        }

        combineSetting(inputs, output, RegistryEntries.COMPONENT_PRIORITY.get());
        combineSetting(inputs, output, RegistryEntries.COMPONENT_CHANNEL.get());
        return true;
    }

    /**
     * Stores can not be read here, so the type count is an upper bound until the stores are merged.
     */
    protected ContentSummary estimateContentSummary(List<ItemStack> inputs, ItemStack output) {
        double used = 0;
        int typeCount = 0;
        for (ItemStack input : inputs) {
            ContentSummary summary = input.getOrDefault(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.EMPTY);
            used += summary.fillFraction() * getCapacity(input);
            typeCount += summary.typeCount();
        }
        long capacity = output.getOrDefault(RegistryEntries.COMPONENT_CAPACITY, 0L);
        return new ContentSummary(capacity <= 0 ? 0 : (float) Math.min(1D, used / capacity), typeCount);
    }

    /**
     * A setting is only kept if all inputs have the same value for it.
     */
    protected <T> void combineSetting(List<ItemStack> inputs, ItemStack output, DataComponentType<T> type) {
        T value = inputs.getFirst().get(type);
        if (value != null && inputs.stream().allMatch(input -> Objects.equals(input.get(type), value))) {
            output.set(type, value);
        }
    }

    @Override
    public boolean matches(CraftingInput grid, Level level) {
        ItemStack output = assemble(grid, level.registryAccess());
        if (output.isEmpty()) {
            return false;
        }
        // Stores only exist on the server
        StoreManager manager = StoreManager.getInstanceOrNull();
        if (level.isClientSide() || manager == null) {
            return true;
        }
        ItemBlockIngredientBattery battery = (ItemBlockIngredientBattery) output.getItem();
        return manager.canMerge(ItemBlockIngredientBattery.getStoreIds(output), battery.getBatteryType().getIngredientComponent(), battery.getCapacity(output));
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return RegistryEntries.RECIPESERIALIZER_BATTERY_COMBINATION.get();
    }

}
