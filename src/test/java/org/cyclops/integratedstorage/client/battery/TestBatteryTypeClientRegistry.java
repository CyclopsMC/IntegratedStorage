package org.cyclops.integratedstorage.client.battery;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.TestBatteryType;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;
import org.junit.Before;
import org.junit.Test;

import javax.annotation.Nullable;

import static org.cyclops.integratedstorage.core.store.TestIngredients.assertThrows;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestBatteryTypeClientRegistry {

    private BatteryTypeClientRegistry registry;

    @Before
    public void beforeEach() {
        registry = new BatteryTypeClientRegistry();
    }

    private static IBatteryType<TestStack, Integer> type(String id) {
        return new TestBatteryType(ResourceLocation.parse("integratedstorage:" + id), TestIngredients.COMPONENT, 10);
    }

    @Test
    public void testRegisterAndGet() {
        IBatteryType<TestStack, Integer> type = type("a");
        Client client = new Client();
        registry.register(type, client);
        assertThat(registry.getClient(type), sameInstance(client));
        // Types are looked up by their id
        assertThat(registry.getClient(type("a")), sameInstance(client));
    }

    @Test
    public void testGetUnknown() {
        assertThat(registry.getClient(type("unknown")), is(nullValue()));
    }

    @Test
    public void testRegisterTwice() {
        IBatteryType<TestStack, Integer> type = type("a");
        Client client = new Client();
        registry.register(type, client);
        assertThrows(IllegalArgumentException.class, () -> registry.register(type, new Client()));
        assertThat(registry.getClient(type), sameInstance(client));
    }

    private static class Client implements IBatteryTypeClient<TestStack> {

        @Nullable
        @Override
        public BlockEntityRendererProvider<BlockEntityIngredientBattery> getBlockEntityRenderer() {
            return null;
        }

        @Override
        public void renderPrototype(GuiGraphics guiGraphics, TestStack prototype, int x, int y, @Nullable String quantity) {
        }

        @Override
        public Component getName(TestStack prototype) {
            return Component.literal(prototype.toString());
        }

    }

}
