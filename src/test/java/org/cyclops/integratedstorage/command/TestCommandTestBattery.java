package org.cyclops.integratedstorage.command;

import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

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

    @Test
    public void testKinds() {
        assertEquals(CommandTestBattery.ITEM, CommandTestBattery.getKinds().get(0));
        assertEquals(CommandTestBattery.FLUID, CommandTestBattery.getKinds().get(1));
    }

    @Test
    public void testRegisterKind() {
        CommandTestBattery.Kind<String, Integer> kind = new CommandTestBattery.Kind<>("test", () -> null, () -> null, level -> List.of());
        CommandTestBattery.registerKind(kind);
        assertEquals(kind, CommandTestBattery.getKinds().get(CommandTestBattery.getKinds().size() - 1));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testRegisterKindDuplicateName() {
        CommandTestBattery.registerKind(new CommandTestBattery.Kind<>("item", () -> null, () -> null, level -> List.of()));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void testKindsUnmodifiable() {
        CommandTestBattery.getKinds().clear();
    }

}
