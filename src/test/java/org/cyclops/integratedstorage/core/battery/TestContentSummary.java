package org.cyclops.integratedstorage.core.battery;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.core.store.IngredientStore;
import org.cyclops.integratedstorage.core.store.StoreOperations;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author rubensworks
 */
public class TestContentSummary {

    static final TestBatteryType TYPE = new TestBatteryType(Identifier.parse("integratedstorage:test_summary"), COMPONENT, 100);

    @BeforeAll
    public static void beforeAll() {
        // The codecs look up battery types in the global registry
        if (BatteryTypeRegistry.getInstance().getBatteryType(TYPE.getId()) == null) {
            BatteryTypeRegistry.getInstance().register(TYPE);
        }
    }

    static ContentSummary.Top<TestStack> top(TestStack... stacks) {
        return new ContentSummary.Top<>(TYPE, Arrays.stream(stacks)
                .map(stack -> new ContentSummary.Entry<>(stack.withCount(1), stack.count()))
                .toList());
    }

    static ContentSummary summary(long used, int typeCount, TestStack... stacks) {
        return new ContentSummary(used, typeCount, stacks.length == 0 ? ContentSummary.Top.EMPTY : top(stacks));
    }

    static IngredientStore<TestStack, Integer> store(long capacity, TestStack... stacks) {
        IngredientStore<TestStack, Integer> store = new IngredientStore<>(COMPONENT, capacity);
        for (TestStack stack : stacks) {
            StoreOperations.insert(store, stack, false);
        }
        return store;
    }

    @Test
    public void testOfEmpty() {
        assertThat(ContentSummary.of(TYPE, store(100)), is(ContentSummary.EMPTY));
    }

    @Test
    public void testOf() {
        IngredientStore<TestStack, Integer> store = store(100, stack(STONE, 20), stack(DIRT, 5));
        assertThat(ContentSummary.of(TYPE, store), is(summary(25, 2, stack(STONE, 20), stack(DIRT, 5))));
        StoreOperations.insert(store, stack(SAND, 1000), false);
        assertThat(ContentSummary.of(TYPE, store), is(summary(100, 3, stack(SAND, 75), stack(STONE, 20), stack(DIRT, 5))));
    }

    @Test
    public void testOfZeroCapacity() {
        assertThat(ContentSummary.of(TYPE, store(0)), is(ContentSummary.EMPTY));
    }

    @Test
    public void testOfEqualQuantitiesInSlotOrder() {
        IngredientStore<TestStack, Integer> store = store(100,
                stack(STONE, "a", 5), stack(STONE, "b", 7), stack(STONE, "c", 5), stack(STONE, "d", 7));
        assertThat(ContentSummary.of(TYPE, store).top(),
                is(top(stack(STONE, "b", 7), stack(STONE, "d", 7), stack(STONE, "a", 5), stack(STONE, "c", 5))));
    }

    @Test
    public void testOfMaxEntries() {
        IngredientStore<TestStack, Integer> store = store(1000);
        for (int i = 1; i <= 12; i++) {
            StoreOperations.insert(store, stack(STONE, "x" + i, i), false);
        }
        List<ContentSummary.Entry<?>> entries = List.copyOf(ContentSummary.of(TYPE, store).top().entries());
        assertThat(entries.size(), is(ContentSummary.MAX_TOP_ENTRIES));
        for (int i = 0; i < entries.size(); i++) {
            assertThat(entries.get(i).quantity(), is(12L - i));
        }
    }

    @Test
    public void testOfMaxEntriesEqualQuantities() {
        IngredientStore<TestStack, Integer> store = store(1000);
        for (int i = 0; i < 12; i++) {
            StoreOperations.insert(store, stack(STONE, "x" + i, 1), false);
        }
        List<ContentSummary.Entry<?>> entries = List.copyOf(ContentSummary.of(TYPE, store).top().entries());
        assertThat(entries.size(), is(ContentSummary.MAX_TOP_ENTRIES));
        for (int i = 0; i < entries.size(); i++) {
            assertThat(((TestStack) entries.get(i).prototype()).data(), is("x" + i));
        }
    }

    @Test
    public void testOfDoesNotShareStoredPrototypes() {
        IngredientStore<TestStack, Integer> store = store(100, stack(STONE, 20));
        assertThat(ContentSummary.of(TYPE, store).top().entries().getFirst().prototype() == store.getSlotPrototype(0), is(false));
    }

    @Test
    public void testOfOtherComponent() {
        IngredientComponent<TestStack, Integer> other = new IngredientComponent<>(Identifier.parse("integratedstorage:test_other"),
                new TestIngredients.Matcher(), new TestIngredients.Serializer(), COMPONENT.getCategoryTypes());
        assertThrows(IllegalArgumentException.class, () -> ContentSummary.of(TYPE, new IngredientStore<>(other, 100)));
    }

    @Test
    public void testEquals() {
        ContentSummary summary = summary(25, 2, stack(STONE, 20), stack(DIRT, 5));
        ContentSummary same = summary(25, 2, stack(STONE, 20), stack(DIRT, 5));
        assertThat(summary, is(same));
        assertThat(summary.hashCode(), is(same.hashCode()));
        assertThat(summary, not(summary(25, 2, stack(STONE, 19), stack(DIRT, 5))));
        assertThat(summary, not(summary(25, 2, stack(STONE, "x", 20), stack(DIRT, 5))));
        assertThat(summary, not(summary(25, 2, stack(DIRT, 5), stack(STONE, 20))));
        assertThat(summary, not(summary(25, 2, stack(STONE, 20))));
        assertThat(summary(0, 0), is(ContentSummary.EMPTY));
    }

    @Test
    public void testEstimateMerge() {
        ContentSummary merged = ContentSummary.estimateMerge(List.of(
                summary(12, 2, stack(STONE, 10), stack(DIRT, 2)),
                ContentSummary.EMPTY,
                summary(13, 2, stack(SAND, 8), stack(STONE, 5))));
        assertThat(merged, is(summary(25, 4, stack(STONE, 15), stack(SAND, 8), stack(DIRT, 2))));
    }

    @Test
    public void testEstimateMergeMaxEntries() {
        TestStack[] a = new TestStack[ContentSummary.MAX_TOP_ENTRIES];
        TestStack[] b = new TestStack[ContentSummary.MAX_TOP_ENTRIES];
        for (int i = 0; i < a.length; i++) {
            a[i] = stack(STONE, "a" + i, 100 - i);
            b[i] = stack(STONE, "b" + i, 50 - i);
        }
        ContentSummary merged = ContentSummary.estimateMerge(List.of(summary(1000, 20, a), summary(1000, 20, b)));
        assertThat(merged.top(), is(top(a)));
    }

    @Test
    public void testEstimateMergeEmpty() {
        assertThat(ContentSummary.estimateMerge(List.of(ContentSummary.EMPTY, ContentSummary.EMPTY)), is(ContentSummary.EMPTY));
        assertThat(ContentSummary.estimateMerge(List.of()), is(ContentSummary.EMPTY));
    }

    @Test
    public void testEstimateMergeSaturates() {
        ContentSummary merged = ContentSummary.estimateMerge(List.of(
                summary(Long.MAX_VALUE, Integer.MAX_VALUE, stack(STONE, Long.MAX_VALUE)),
                summary(1, 1, stack(STONE, 1))));
        assertThat(merged, is(summary(Long.MAX_VALUE, Integer.MAX_VALUE, stack(STONE, Long.MAX_VALUE))));
    }

    @Test
    public void testGetFill() {
        assertEquals(0.25, summary(25, 1).getFill(100), 0.0001);
        assertEquals(1, summary(150, 1).getFill(100), 0.0001);
        assertEquals(0, summary(25, 1).getFill(0), 0.0001);
        assertEquals(1, summary(Long.MAX_VALUE, 1).getFill(Long.MAX_VALUE), 0.0001);
    }

    @Test
    public void testGetShownEntries() {
        assertThat(summary(0, 0).getShownEntries(3), is(0));
        assertThat(summary(25, 2, stack(STONE, 20), stack(DIRT, 5)).getShownEntries(3), is(2));
        assertThat(summary(25, 3, stack(STONE, 20), stack(DIRT, 4), stack(SAND, 1)).getShownEntries(3), is(3));
        assertThat(summary(25, 4, stack(STONE, 20), stack(DIRT, 3), stack(SAND, 1)).getShownEntries(3), is(2));
        assertThat(summary(25, 40, stack(STONE, 20), stack(DIRT, 3), stack(SAND, 1)).getShownEntries(3), is(2));
    }

    @Test
    public void testCodec() {
        ContentSummary summary = summary(25, 2, stack(STONE, 20), stack(DIRT, "x", 5));
        JsonElement json = ContentSummary.CODEC.encodeStart(JsonOps.INSTANCE, summary).getOrThrow();
        assertThat(ContentSummary.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), is(summary));
    }

    @Test
    public void testCodecEmptyTop() {
        JsonElement json = ContentSummary.CODEC.encodeStart(JsonOps.INSTANCE, summary(0, 0)).getOrThrow();
        assertThat(json.getAsJsonObject().has("top"), is(false));
        assertThat(ContentSummary.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), is(ContentSummary.EMPTY));
    }

    @Test
    public void testCodecUnknownType() {
        JsonObject json = ContentSummary.CODEC.encodeStart(JsonOps.INSTANCE, summary(25, 1, stack(STONE, 25))).getOrThrow().getAsJsonObject();
        json.getAsJsonObject("top").addProperty("type", "integratedstorage:missing");
        assertThat(ContentSummary.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), is(summary(25, 1)));
    }

    @Test
    public void testStreamCodec() {
        ContentSummary summary = summary(25, 2, stack(STONE, 20), stack(DIRT, "x", 5));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        ContentSummary.STREAM_CODEC.encode(buf, summary);
        ContentSummary.STREAM_CODEC.encode(buf, ContentSummary.EMPTY);
        assertThat(ContentSummary.STREAM_CODEC.decode(buf), is(summary));
        assertThat(ContentSummary.STREAM_CODEC.decode(buf), is(ContentSummary.EMPTY));
        assertThat(buf.readableBytes(), is(0));
    }

}
