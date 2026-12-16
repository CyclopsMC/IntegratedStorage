package org.cyclops.integratedstorage.api.battery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.junit.Test;

import static org.cyclops.integratedstorage.core.store.TestIngredients.assertThrows;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * The registry is global, so each test uses its own ids and components.
 * @author rubensworks
 */
public class TestBatteryTypes {

    private static IngredientComponent<TestIngredients.TestStack, Integer> component(String name) {
        return new IngredientComponent<>(ResourceLocation.parse("integratedstorage:test_" + name), new TestIngredients.Matcher(), new TestIngredients.Serializer(), TestIngredients.COMPONENT.getCategoryTypes());
    }

    private static IBatteryType<TestIngredients.TestStack, Integer> type(String id, IngredientComponent<TestIngredients.TestStack, Integer> component) {
        return new IBatteryType<>() {
            @Override
            public ResourceLocation getId() {
                return ResourceLocation.parse("integratedstorage:" + id);
            }

            @Override
            public IngredientComponent<TestIngredients.TestStack, Integer> getIngredientComponent() {
                return component;
            }

            @Override
            public long getBaseCapacity() {
                return 10;
            }

            @Override
            public IStoreCapacityPolicy<TestIngredients.TestStack> getCapacityPolicy() {
                return IStoreCapacityPolicy.ofTypeOverhead(0);
            }

            @Override
            public Component formatQuantity(long quantity) {
                return Component.literal(String.valueOf(quantity));
            }
        };
    }

    @Test
    public void testRegisterAndGet() {
        IngredientComponent<TestIngredients.TestStack, Integer> component = component("a");
        IBatteryType<TestIngredients.TestStack, Integer> type = type("a", component);
        assertThat(BatteryTypes.register(type), sameInstance(type));
        assertThat(BatteryTypes.get(ResourceLocation.parse("integratedstorage:a")), sameInstance(type));
        assertThat(BatteryTypes.get(component), sameInstance(type));
        assertThat(BatteryTypes.getAll().contains(type), is(true));
    }

    @Test
    public void testGetUnknown() {
        assertThat(BatteryTypes.get(ResourceLocation.parse("integratedstorage:unknown")), is(nullValue()));
        assertThat(BatteryTypes.get(component("unknown")), is(nullValue()));
    }

    @Test
    public void testDuplicateIdIsRejected() {
        BatteryTypes.register(type("b", component("b1")));
        assertThrows(IllegalArgumentException.class, () -> BatteryTypes.register(type("b", component("b2"))));
    }

    @Test
    public void testDuplicateComponentFailsOnLookup() {
        IngredientComponent<TestIngredients.TestStack, Integer> component = component("c");
        BatteryTypes.register(type("c1", component));
        BatteryTypes.register(type("c2", component));
        assertThrows(IllegalStateException.class, () -> BatteryTypes.get(component));
    }

}
