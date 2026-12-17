package org.cyclops.integratedstorage.core.battery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.junit.Before;
import org.junit.Test;

import static org.cyclops.integratedstorage.core.store.TestIngredients.assertThrows;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestBatteryTypeRegistry {

    private BatteryTypeRegistry registry;

    @Before
    public void beforeEach() {
        registry = new BatteryTypeRegistry();
    }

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
        assertThat(registry.register(type), sameInstance(type));
        assertThat(registry.getBatteryType(ResourceLocation.parse("integratedstorage:a")), sameInstance(type));
        assertThat(registry.getBatteryType(component), sameInstance(type));
        assertThat(registry.getBatteryTypes().contains(type), is(true));
    }

    @Test
    public void testRegisterAfterIndex() {
        registry.indexComponents();
        IngredientComponent<TestIngredients.TestStack, Integer> component = component("a");
        IBatteryType<TestIngredients.TestStack, Integer> type = registry.register(type("a", component));
        assertThat(registry.getBatteryType(component), sameInstance(type));
    }

    @Test
    public void testGetUnknown() {
        assertThat(registry.getBatteryType(ResourceLocation.parse("integratedstorage:unknown")), is(nullValue()));
        assertThat(registry.getBatteryType(component("unknown")), is(nullValue()));
    }

    @Test
    public void testDuplicateIdIsRejected() {
        registry.register(type("b", component("b1")));
        assertThrows(IllegalArgumentException.class, () -> registry.register(type("b", component("b2"))));
    }

    @Test
    public void testDuplicateComponentFailsOnIndex() {
        IngredientComponent<TestIngredients.TestStack, Integer> component = component("c");
        registry.register(type("c1", component));
        registry.register(type("c2", component));
        assertThrows(IllegalStateException.class, registry::indexComponents);
    }

    @Test
    public void testDuplicateComponentAfterIndexIsRejected() {
        IngredientComponent<TestIngredients.TestStack, Integer> component = component("c");
        IBatteryType<TestIngredients.TestStack, Integer> type = registry.register(type("c1", component));
        registry.indexComponents();
        assertThrows(IllegalArgumentException.class, () -> registry.register(type("c2", component)));
        assertThat(registry.getBatteryType(ResourceLocation.parse("integratedstorage:c2")), is(nullValue()));
        assertThat(registry.getBatteryType(component), sameInstance(type));
    }

}
