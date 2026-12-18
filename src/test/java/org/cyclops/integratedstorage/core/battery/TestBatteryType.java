package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;
import org.cyclops.integratedstorage.core.store.TestIngredients;
import org.cyclops.integratedstorage.core.store.TestIngredients.TestStack;

/**
 * A battery type for {@link TestIngredients}.
 * @author rubensworks
 */
public class TestBatteryType implements IBatteryType<TestStack, Integer> {

    private final ResourceLocation id;
    private final IngredientComponent<TestStack, Integer> component;
    private final long baseCapacity;

    public TestBatteryType(ResourceLocation id, IngredientComponent<TestStack, Integer> component, long baseCapacity) {
        this.id = id;
        this.component = component;
        this.baseCapacity = baseCapacity;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public IngredientComponent<TestStack, Integer> getIngredientComponent() {
        return component;
    }

    @Override
    public long getBaseCapacity() {
        return baseCapacity;
    }

    @Override
    public IStoreCapacityPolicy<TestStack> getCapacityPolicy() {
        return IStoreCapacityPolicy.ofTypeOverhead(0);
    }

    @Override
    public Component formatQuantity(long quantity) {
        return Component.literal(String.valueOf(quantity));
    }

    @Override
    public Codec<TestStack> getPrototypeCodec() {
        return TestIngredients.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, TestStack> getPrototypeStreamCodec() {
        return TestIngredients.STREAM_CODEC;
    }

    @Override
    public Component getName(TestStack prototype) {
        return Component.literal(prototype.type().getName());
    }

}
