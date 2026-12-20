package org.cyclops.integratedstorage.api.battery;

import net.minecraft.resources.Identifier;
import org.cyclops.integratedstorage.core.battery.TestBatteryType;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author rubensworks
 */
public class TestIBatteryType {

    @Test
    public void testKnownPrototypesDefaultEmpty() {
        TestBatteryType batteryType = new TestBatteryType(Identifier.parse("integratedstorage:test"), TestIngredients.COMPONENT, 10);
        assertTrue(batteryType.getKnownPrototypes(null).isEmpty());
    }

}
