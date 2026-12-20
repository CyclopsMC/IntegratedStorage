package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;

import javax.annotation.Nullable;

/**
 * Wraps the model of a battery item, and marks it as animated when its contents are,
 * as GUIs otherwise only draw it once, which would freeze animated fluids and items.
 * @param model The wrapped model.
 * @author rubensworks
 */
public record ItemModelBatteryAnimated(ItemModel model) implements ItemModel {

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext displayContext,
                       @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        model.update(output, item, resolver, displayContext, level, owner, seed);
        // Only GUIs cache renders of items
        if (displayContext == ItemDisplayContext.GUI && ItemStackBlockEntityIngredientBatteryRender.isAnimated(item)) {
            output.setAnimated();
        }
    }

    public record Unbaked(ItemModel.Unbaked model) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
                ItemModels.CODEC.fieldOf("model").forGetter(Unbaked::model)
        ).apply(builder, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            return new ItemModelBatteryAnimated(model.bake(context, transformation));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            model.resolveDependencies(resolver);
        }
    }

}
