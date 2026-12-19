package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.Reference;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.core.store.IStoreCapacityPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Batteries that store fluids, in mB.
 * @author rubensworks
 */
public class FluidBatteryType implements IBatteryType<FluidStack, Integer> {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "fluid");

    protected FluidBatteryType() {
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public IngredientComponent<FluidStack, Integer> getIngredientComponent() {
        return IngredientComponent.FLUIDSTACK;
    }

    @Override
    public long getBaseCapacity() {
        return GeneralConfig.fluidBatteryCapacity;
    }

    @Override
    public IStoreCapacityPolicy<FluidStack> getCapacityPolicy() {
        return GeneralConfig.getFluidBatteryCapacityPolicy();
    }

    @Override
    public Codec<FluidStack> getPrototypeCodec() {
        return FluidStack.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, FluidStack> getPrototypeStreamCodec() {
        return FluidStack.STREAM_CODEC;
    }

    @Override
    public Component formatQuantity(long quantity) {
        return Component.translatable("general.integratedstorage.fluid_amount", String.format(Locale.ROOT, "%,d", quantity));
    }

    @Override
    public FluidStack getPrototype(ItemStack itemStack) {
        return FluidUtil.getFluidContained(itemStack).map(fluidStack -> fluidStack.copyWithAmount(1)).orElse(FluidStack.EMPTY);
    }

    @Override
    public Component getName(FluidStack prototype) {
        return prototype.getHoverName();
    }

    /**
     * @return Each source fluid.
     */
    @Override
    public List<FluidStack> getKnownPrototypes(Level level) {
        List<FluidStack> prototypes = new ArrayList<>();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState())) {
                prototypes.add(new FluidStack(fluid, 1));
            }
        }
        return prototypes;
    }

}
