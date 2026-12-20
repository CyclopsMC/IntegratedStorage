package org.cyclops.integratedstorage.command;

import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author rubensworks
 */
public class TestCommandTestBattery {

    @Test
    public void testRequiredCapacity() {
        assertEquals(30, CommandTestBattery.getRequiredCapacity(IStoreCapacityPolicy.ofTypeOverhead(0), List.of("a", "b"), new long[]{10, 20}));
        assertEquals(40, CommandTestBattery.getRequiredCapacity(IStoreCapacityPolicy.ofTypeOverhead(5), List.of("a", "b"), new long[]{10, 20}));
        assertEquals(0, CommandTestBattery.getRequiredCapacity(IStoreCapacityPolicy.ofTypeOverhead(5), List.of(), new long[]{}));
    }

    @Test
    public void testRequiredCapacitySaturates() {
        assertEquals(Long.MAX_VALUE, CommandTestBattery.getRequiredCapacity(IStoreCapacityPolicy.ofTypeOverhead(0), List.of("a", "b"), new long[]{Long.MAX_VALUE, 1}));
        assertEquals(Long.MAX_VALUE, CommandTestBattery.getRequiredCapacity(IStoreCapacityPolicy.ofTypeOverhead(Long.MAX_VALUE), List.of("a"), new long[]{1}));
    }

}
