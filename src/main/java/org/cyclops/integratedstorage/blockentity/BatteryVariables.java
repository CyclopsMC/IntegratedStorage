package org.cyclops.integratedstorage.blockentity;

import com.google.common.collect.Lists;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import org.cyclops.commoncapabilities.api.ingredient.IIngredientMatcher;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.commoncapabilities.api.ingredient.IngredientInstanceWrapper;
import org.cyclops.cyclopscore.inventory.SimpleInventory;
import org.cyclops.integrateddynamics.IntegratedDynamics;
import org.cyclops.integrateddynamics.api.evaluate.EvaluationException;
import org.cyclops.integrateddynamics.api.evaluate.operator.IOperator;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValue;
import org.cyclops.integrateddynamics.api.evaluate.variable.IVariable;
import org.cyclops.integrateddynamics.api.evaluate.variable.ValueDeseralizationContext;
import org.cyclops.integrateddynamics.api.ingredient.IIngredientComponentHandler;
import org.cyclops.integrateddynamics.api.ingredient.IIngredientComponentHandlerRegistry;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.IPartNetwork;
import org.cyclops.integrateddynamics.core.evaluate.InventoryVariableEvaluator;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueHelpers;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeBoolean;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeInteger;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeOperator;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * The variables of a battery, which are evaluated in its network:
 * a filter operator that decides which types it accepts, and its priority.
 * @author rubensworks
 */
public class BatteryVariables {

    public static final int SLOT_FILTER = 0;
    public static final int SLOT_PRIORITY = 1;
    public static final String NBT_INVENTORY = "variables";

    private final SimpleInventory inventory = new SimpleInventory(2, 1);
    private final Supplier<INetwork> network;
    private final InventoryVariableEvaluator<ValueTypeOperator.ValueOperator> filterEvaluator;
    private final InventoryVariableEvaluator<ValueTypeInteger.ValueInteger> priorityEvaluator;

    private boolean dirty = true;
    @Nullable
    private INetwork refreshedNetwork;
    // The filter is evaluated at most once per type and tick
    private final Map<IngredientInstanceWrapper<?, ?>, Boolean> filterResults = new HashMap<>();
    private long filterResultsTick = Long.MIN_VALUE;
    @Nullable
    private MutableComponent filterEvaluationError;
    @Nullable
    private MutableComponent priorityEvaluationError;

    public BatteryVariables(Supplier<Level> level, Supplier<INetwork> network) {
        this.network = network;
        Supplier<ValueDeseralizationContext> context = () -> ValueDeseralizationContext.of(level.get());
        this.filterEvaluator = new InventoryVariableEvaluator<>(inventory, SLOT_FILTER, context, ValueTypes.OPERATOR);
        this.priorityEvaluator = new InventoryVariableEvaluator<>(inventory, SLOT_PRIORITY, context, ValueTypes.INTEGER);
        inventory.addDirtyMarkListener(this::markDirty);
    }

    public SimpleInventory getInventory() {
        return inventory;
    }

    /**
     * Validate the variables again before they are used next, such as after the variables in the network changed.
     */
    public void markDirty() {
        dirty = true;
    }

    protected void refreshIfNeeded() {
        INetwork currentNetwork = network.get();
        if (dirty || currentNetwork != refreshedNetwork) {
            dirty = false;
            refreshedNetwork = currentNetwork;
            filterEvaluator.refreshVariable(currentNetwork, false);
            priorityEvaluator.refreshVariable(currentNetwork, false);
            filterResults.clear();
            filterEvaluationError = null;
            priorityEvaluationError = null;
        }
    }

    public boolean hasFilter() {
        return filterEvaluator.hasVariable();
    }

    public boolean hasPriority() {
        return priorityEvaluator.hasVariable();
    }

    /**
     * Without a filter variable, everything is accepted, and nothing is accepted while the filter has errors.
     * The filter is applied to the type of the instance, with a quantity of one.
     * @param component The ingredient component.
     * @param instance An instance to insert.
     * @param tick The current game tick.
     * @return If the filter accepts the instance.
     * @param <T> The instance type.
     * @param <M> The matching condition parameter.
     */
    public <T, M> boolean accepts(IngredientComponent<T, M> component, T instance, long tick) {
        if (!hasFilter()) {
            return true;
        }
        refreshIfNeeded();
        if (tick != filterResultsTick) {
            filterResultsTick = tick;
            filterResults.clear();
        }
        IIngredientMatcher<T, M> matcher = component.getMatcher();
        T prototype = matcher.withQuantity(matcher.copy(instance), 1);
        IngredientInstanceWrapper<T, M> key = new IngredientInstanceWrapper<>(component, prototype);
        Boolean accepted = filterResults.get(key);
        if (accepted == null) {
            accepted = evaluateFilter(component, prototype);
            filterResults.put(key, accepted);
        }
        return accepted;
    }

    protected <T, M> boolean evaluateFilter(IngredientComponent<T, M> component, T prototype) {
        IVariable<ValueTypeOperator.ValueOperator> variable = getVariable(filterEvaluator);
        if (variable == null) {
            return false;
        }
        IIngredientComponentHandler<?, ?, T, M> handler = IntegratedDynamics._instance.getRegistryManager()
                .getRegistry(IIngredientComponentHandlerRegistry.class).getComponentHandler(component);
        if (handler == null) {
            filterEvaluationError = Component.translatable("gui.integratedstorage.battery.filter.unsupported");
            return false;
        }
        try {
            IOperator operator = variable.getValue().getRawValue();
            IValue result = ValueHelpers.evaluateOperator(operator, handler.toValue(prototype));
            ValueHelpers.validatePredicateOutput(operator, result);
            filterEvaluationError = null;
            return ((ValueTypeBoolean.ValueBoolean) result).getRawValue();
        } catch (EvaluationException e) {
            filterEvaluationError = e.getErrorMessage().copy();
            return false;
        }
    }

    /**
     * @return The value of the priority variable, or nothing if there is none or if it has errors.
     */
    public OptionalInt getPriority() {
        if (!hasPriority()) {
            return OptionalInt.empty();
        }
        refreshIfNeeded();
        IVariable<ValueTypeInteger.ValueInteger> variable = getVariable(priorityEvaluator);
        if (variable == null) {
            return OptionalInt.empty();
        }
        try {
            int priority = variable.getValue().getRawValue();
            priorityEvaluationError = null;
            return OptionalInt.of(priority);
        } catch (EvaluationException e) {
            priorityEvaluationError = e.getErrorMessage().copy();
            return OptionalInt.empty();
        }
    }

    @Nullable
    protected <V extends IValue> IVariable<V> getVariable(InventoryVariableEvaluator<V> evaluator) {
        INetwork currentNetwork = network.get();
        IPartNetwork partNetwork = NetworkHelpers.getPartNetwork(currentNetwork).orElse(null);
        return partNetwork == null ? null : evaluator.getVariable(currentNetwork, partNetwork);
    }

    public List<MutableComponent> getFilterErrors() {
        return getErrors(filterEvaluator, filterEvaluationError);
    }

    public List<MutableComponent> getPriorityErrors() {
        return getErrors(priorityEvaluator, priorityEvaluationError);
    }

    protected List<MutableComponent> getErrors(InventoryVariableEvaluator<?> evaluator, @Nullable MutableComponent evaluationError) {
        if (!evaluator.hasVariable()) {
            return List.of();
        }
        refreshIfNeeded();
        List<MutableComponent> errors = Lists.newArrayList(evaluator.getErrors());
        if (evaluationError != null) {
            errors.add(evaluationError);
        }
        return errors;
    }

    public void read(HolderLookup.Provider provider, CompoundTag tag) {
        inventory.readFromNBT(provider, tag, NBT_INVENTORY);
        markDirty();
    }

    public void write(HolderLookup.Provider provider, CompoundTag tag) {
        if (!inventory.isEmpty()) {
            inventory.writeToNBT(provider, tag, NBT_INVENTORY);
        }
    }

}
