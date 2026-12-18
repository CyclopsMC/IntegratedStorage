package org.cyclops.integratedstorage.api.battery;

import net.minecraft.resources.ResourceLocation;
import org.cyclops.integratedstorage.core.battery.TestBatteryType;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * @author rubensworks
 */
public class TestIBatteryType {

    @Test
    public void testKnownPrototypesDefaultEmpty() {
        TestBatteryType batteryType = new TestBatteryType(ResourceLocation.parse("integratedstorage:test"), TestIngredients.COMPONENT, 10);
        assertTrue(batteryType.getKnownPrototypes(null).isEmpty());
    }

}
