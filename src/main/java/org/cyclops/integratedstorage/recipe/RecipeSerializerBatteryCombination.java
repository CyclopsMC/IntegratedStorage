package org.cyclops.integratedstorage.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Recipe serializer for battery combinations.
 * @author rubensworks
 */
public class RecipeSerializerBatteryCombination implements RecipeSerializer<RecipeBatteryCombination> {

    public static final MapCodec<RecipeBatteryCombination> CODEC = RecordCodecBuilder.mapCodec(
            builder -> builder.group(
                            Ingredient.CODEC_NONEMPTY.fieldOf("item").forGetter(RecipeBatteryCombination::getItem),
                            Codec.LONG.fieldOf("maxCapacity").forGetter(RecipeBatteryCombination::getMaxCapacity)
                    )
                    .apply(builder, RecipeBatteryCombination::new)
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeBatteryCombination> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, RecipeBatteryCombination::getItem,
            ByteBufCodecs.VAR_LONG, RecipeBatteryCombination::getMaxCapacity,
            RecipeBatteryCombination::new
    );

    @Override
    public MapCodec<RecipeBatteryCombination> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, RecipeBatteryCombination> streamCodec() {
        return STREAM_CODEC;
    }
}
