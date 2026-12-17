package org.cyclops.integratedstorage.core.battery;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Decides when the content summary of a battery is sent to clients.
 *
 * Summaries are only computed after the store was modified, at most once per interval,
 * and they are only sent when they differ visibly from the last sent summary.
 *
 * @author rubensworks
 */
public class ContentSummarySync {

    public static final int INTERVAL_TICKS = 20;
    public static final double MIN_CHANGE = 0.01;

    private long checkedModificationCount = -1;
    private long nextCheck = Long.MIN_VALUE;
    @Nullable
    private ContentSummary sent;

    /**
     * @param time The current time, in ticks.
     * @param modificationCount The modification count of the store.
     * @param capacity The capacity of the battery.
     * @param summary A supplier of the current summary.
     * @return The summary to send, or null if nothing should be sent.
     */
    @Nullable
    public ContentSummary update(long time, long modificationCount, long capacity, Supplier<ContentSummary> summary) {
        if (modificationCount == checkedModificationCount || time < nextCheck) {
            return null;
        }
        checkedModificationCount = modificationCount;
        nextCheck = time + INTERVAL_TICKS;
        ContentSummary current = summary.get();
        if (sent != null && !differsVisibly(sent, current, capacity)) {
            return null;
        }
        sent = current;
        return current;
    }

    /**
     * @return The last summary that was sent, or null if none was sent yet.
     */
    @Nullable
    public ContentSummary getSent() {
        return sent;
    }

    /**
     * Check the summary again at the next update, such as when the store was replaced.
     */
    public void invalidate() {
        checkedModificationCount = -1;
    }

    /**
     * @param a A summary.
     * @param b Another summary.
     * @param capacity The capacity of the battery.
     * @return If the summaries differ in a way that clients can show:
     *         a change from or to empty, other top prototypes,
     *         or a change in used capacity or in quantity of a top entry of more than {@link #MIN_CHANGE} of the capacity.
     */
    public static boolean differsVisibly(ContentSummary a, ContentSummary b, long capacity) {
        if ((a.used() == 0) != (b.used() == 0) || differsVisibly(a.used(), b.used(), capacity)
                || !a.top().hasSamePrototypes(b.top())) {
            return true;
        }
        List<? extends ContentSummary.Entry<?>> entriesA = a.top().entries();
        List<? extends ContentSummary.Entry<?>> entriesB = b.top().entries();
        for (int i = 0; i < entriesA.size(); i++) {
            if (differsVisibly(entriesA.get(i).quantity(), entriesB.get(i).quantity(), capacity)) {
                return true;
            }
        }
        return false;
    }

    protected static boolean differsVisibly(long a, long b, long capacity) {
        return capacity > 0 && Math.abs((double) a - b) / capacity > MIN_CHANGE;
    }

}
