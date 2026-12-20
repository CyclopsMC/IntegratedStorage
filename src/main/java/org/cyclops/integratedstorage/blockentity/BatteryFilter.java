package org.cyclops.integratedstorage.blockentity;

import com.google.common.collect.Lists;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeOperator;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The filter variable of a battery, an operator that is evaluated in its network to decide which types it accepts.
 * @author rubensworks
 */
public class BatteryFilter {

    public static final int SLOT = 0;
    public static final String NBT_INVENTORY = "filter";

    private final SimpleInventory inventory = new SimpleInventory(1, 1);
    private final Supplier<INetwork> network;
    private final InventoryVariableEvaluator<ValueTypeOperator.ValueOperator> evaluator;

    private boolean dirty = true;
    @Nullable
    private INetwork refreshedNetwork;
    // The filter is evaluated at most once per type and tick
    private final Map<IngredientInstanceWrapper<?, ?>, Boolean> results = new HashMap<>();
    private long resultsTick = Long.MIN_VALUE;
    @Nullable
    private MutableComponent evaluationError;

    public BatteryFilter(Supplier<Level> level, Supplier<INetwork> network) {
        this.network = network;
        this.evaluator = new InventoryVariableEvaluator<>(inventory, SLOT, () -> ValueDeseralizationContext.of(level.get()), ValueTypes.OPERATOR);
        inventory.addDirtyMarkListener(this::markDirty);
    }

    public SimpleInventory getInventory() {
        return inventory;
    }

    /**
     * Validate the variable again before it is used next, such as after the variables in the network changed.
     */
    public void markDirty() {
        dirty = true;
    }

    protected void refreshIfNeeded() {
        INetwork currentNetwork = network.get();
        if (dirty || currentNetwork != refreshedNetwork) {
            dirty = false;
            refreshedNetwork = currentNetwork;
            evaluator.refreshVariable(currentNetwork, false);
            results.clear();
            evaluationError = null;
        }
    }

    public boolean hasVariable() {
        return evaluator.hasVariable();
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
        if (!hasVariable()) {
            return true;
        }
        refreshIfNeeded();
        if (tick != resultsTick) {
            resultsTick = tick;
            results.clear();
        }
        IIngredientMatcher<T, M> matcher = component.getMatcher();
        T prototype = matcher.withQuantity(matcher.copy(instance), 1);
        IngredientInstanceWrapper<T, M> key = new IngredientInstanceWrapper<>(component, prototype);
        Boolean accepted = results.get(key);
        if (accepted == null) {
            accepted = evaluate(component, prototype);
            results.put(key, accepted);
        }
        return accepted;
    }

    /**
     * @return The filter variable, or null if there is none, or if it can not be resolved in the network of the battery.
     */
    @Nullable
    public IVariable<ValueTypeOperator.ValueOperator> getVariable() {
        refreshIfNeeded();
        INetwork currentNetwork = network.get();
        IPartNetwork partNetwork = NetworkHelpers.getPartNetwork(currentNetwork).orElse(null);
        return partNetwork == null ? null : evaluator.getVariable(currentNetwork, partNetwork);
    }

    protected <T, M> boolean evaluate(IngredientComponent<T, M> component, T prototype) {
        IVariable<ValueTypeOperator.ValueOperator> variable = getVariable();
        if (variable == null) {
            return false;
        }
        IIngredientComponentHandler<?, ?, T, M> handler = IntegratedDynamics._instance.getRegistryManager()
                .getRegistry(IIngredientComponentHandlerRegistry.class).getComponentHandler(component);
        if (handler == null) {
            evaluationError = Component.translatable("gui.integratedstorage.battery.filter.unsupported");
            return false;
        }
        try {
            IOperator operator = variable.getValue().getRawValue();
            IValue result = ValueHelpers.evaluateOperator(operator, handler.toValue(prototype));
            ValueHelpers.validatePredicateOutput(operator, result);
            evaluationError = null;
            return ((ValueTypeBoolean.ValueBoolean) result).getRawValue();
        } catch (EvaluationException e) {
            evaluationError = e.getErrorMessage().copy();
            return false;
        }
    }

    public List<Component> getErrors() {
        if (!hasVariable()) {
            return List.of();
        }
        refreshIfNeeded();
        List<Component> errors = Lists.newArrayList(evaluator.getErrors());
        if (evaluationError != null) {
            errors.add(evaluationError);
        }
        return errors;
    }

    public void read(ValueInput input) {
        inventory.clearContent();
        input.childrenList(NBT_INVENTORY).ifPresent(slots -> {
            for (ValueInput slot : slots) {
                int index = slot.getByteOr("Slot", (byte) 0);
                if (index >= 0 && index < inventory.getContainerSize()) {
                    // MC 1.21 stored the item in the slot itself
                    inventory.setItem(index, slot.read("Item", ItemStack.OPTIONAL_CODEC)
                            .or(() -> slot.read(ItemStack.MAP_CODEC))
                            .orElse(ItemStack.EMPTY));
                }
            }
        });
        markDirty();
    }

    public void write(ValueOutput output) {
        if (!inventory.isEmpty()) {
            inventory.writeToNBT(output, NBT_INVENTORY);
        }
    }

}
