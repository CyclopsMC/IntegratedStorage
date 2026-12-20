package org.cyclops.integratedstorage.core.battery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.cyclops.integratedstorage.core.battery.TestContentSummary.summary;
import static org.cyclops.integratedstorage.core.store.TestIngredients.*;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestContentSummarySync {

    private static final long CAPACITY = 1000;

    private ContentSummarySync sync;
    private int computed;

    @BeforeEach
    public void beforeEach() {
        sync = new ContentSummarySync();
        computed = 0;
    }

    private Supplier<ContentSummary> supply(ContentSummary summary) {
        return () -> {
            computed++;
            return summary;
        };
    }

    @Test
    public void testFirstUpdateSends() {
        ContentSummary summary = summary(10, 1, stack(STONE, 10));
        assertThat(sync.update(0, 0, CAPACITY, supply(summary)), sameInstance(summary));
    }

    @Test
    public void testUnmodifiedIsNotComputed() {
        sync.update(0, 3, CAPACITY, supply(summary(10, 1, stack(STONE, 10))));
        assertThat(sync.update(100, 3, CAPACITY, supply(summary(500, 1, stack(STONE, 500)))), nullValue());
        assertThat(computed, is(1));
    }

    @Test
    public void testAtMostOncePerInterval() {
        sync.update(0, 0, CAPACITY, supply(summary(10, 1, stack(STONE, 10))));
        ContentSummary changed = summary(500, 1, stack(STONE, 500));
        assertThat(sync.update(1, 1, CAPACITY, supply(changed)), nullValue());
        assertThat(sync.update(ContentSummarySync.INTERVAL_TICKS - 1, 2, CAPACITY, supply(changed)), nullValue());
        assertThat(computed, is(1));
        assertThat(sync.update(ContentSummarySync.INTERVAL_TICKS, 2, CAPACITY, supply(changed)), sameInstance(changed));
    }

    @Test
    public void testSmallChangesAccumulate() {
        sync.update(0, 0, CAPACITY, supply(summary(100, 1, stack(STONE, 100))));
        assertThat(sync.update(20, 1, CAPACITY, supply(summary(105, 1, stack(STONE, 105)))), nullValue());
        assertThat(sync.update(40, 2, CAPACITY, supply(summary(110, 1, stack(STONE, 110)))), nullValue());
        // Compared to the last sent summary, not to the last computed one
        ContentSummary changed = summary(115, 1, stack(STONE, 115));
        assertThat(sync.update(60, 3, CAPACITY, supply(changed)), sameInstance(changed));
    }

    @Test
    public void testInvalidate() {
        sync.update(0, 5, CAPACITY, supply(summary(10, 1, stack(STONE, 10))));
        ContentSummary other = summary(500, 1, stack(DIRT, 500));
        assertThat(sync.update(20, 5, CAPACITY, supply(other)), nullValue());
        sync.invalidate();
        assertThat(sync.update(20, 5, CAPACITY, supply(other)), sameInstance(other));
    }

    @Test
    public void testDiffersVisiblyFromAndToEmpty() {
        ContentSummary tiny = summary(1, 1, stack(STONE, 1));
        assertThat(ContentSummarySync.differsVisibly(ContentSummary.EMPTY, tiny, 1_000_000), is(true));
        assertThat(ContentSummarySync.differsVisibly(tiny, ContentSummary.EMPTY, 1_000_000), is(true));
        assertThat(ContentSummarySync.differsVisibly(summary(1, 1), summary(0, 1), 1_000_000), is(true));
    }

    @Test
    public void testDiffersVisiblyUsed() {
        assertThat(ContentSummarySync.differsVisibly(summary(100, 1), summary(110, 1), CAPACITY), is(false));
        assertThat(ContentSummarySync.differsVisibly(summary(100, 1), summary(111, 1), CAPACITY), is(true));
        assertThat(ContentSummarySync.differsVisibly(summary(111, 1), summary(100, 1), CAPACITY), is(true));
    }

    @Test
    public void testDiffersVisiblyQuantities() {
        ContentSummary summary = summary(200, 2, stack(STONE, 100), stack(DIRT, 100));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 2, stack(STONE, 105), stack(DIRT, 95)), CAPACITY), is(false));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 2, stack(STONE, 115), stack(DIRT, 85)), CAPACITY), is(true));
    }

    @Test
    public void testDiffersVisiblyPrototypes() {
        ContentSummary summary = summary(200, 2, stack(STONE, 100), stack(DIRT, 99));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 2, stack(DIRT, 100), stack(STONE, 99)), CAPACITY), is(true));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 2, stack(STONE, 100), stack(DIRT, "x", 99)), CAPACITY), is(true));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 3, stack(STONE, 100), stack(DIRT, 99), stack(SAND, 1)), CAPACITY), is(true));
    }

    @Test
    public void testDiffersVisiblyTypeCountOnly() {
        ContentSummary summary = summary(200, 20, stack(STONE, 100));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(200, 21, stack(STONE, 100)), CAPACITY), is(false));
    }

    @Test
    public void testDiffersVisiblyInfiniteCapacity() {
        ContentSummary summary = summary(Long.MAX_VALUE, 1, stack(STONE, Integer.MAX_VALUE));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(Long.MAX_VALUE, 1, stack(STONE, 1)), Long.MAX_VALUE), is(false));
        assertThat(ContentSummarySync.differsVisibly(summary, summary(Long.MAX_VALUE, 1, stack(DIRT, Integer.MAX_VALUE)), Long.MAX_VALUE), is(true));
    }

}
