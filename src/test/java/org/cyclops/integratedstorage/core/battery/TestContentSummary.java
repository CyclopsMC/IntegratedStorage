package org.cyclops.integratedstorage.core.battery;

import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.Test;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestContentSummary {

    @Test
    public void testOfEmpty() {
        assertThat(ContentSummary.of(new IngredientStore<>(COMPONENT, 100)), is(ContentSummary.EMPTY));
    }

    @Test
    public void testOf() {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, 100);
        store.insert(stack(STONE, 20), false);
        store.insert(stack(DIRT, 5), false);
        assertThat(ContentSummary.of(store), is(new ContentSummary(0.25F, 2)));
        store.insert(stack(SAND, 1000), false);
        assertThat(ContentSummary.of(store), is(new ContentSummary(1F, 3)));
    }

    @Test
    public void testOfZeroCapacity() {
        assertThat(ContentSummary.of(new IngredientStore<>(COMPONENT, 0)), is(ContentSummary.EMPTY));
    }

}
