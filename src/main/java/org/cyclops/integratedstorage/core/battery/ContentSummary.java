package org.cyclops.integratedstorage.core.battery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import org.cyclops.integratedstorage.core.store.IIngredientStore;

/**
 * A small summary of the contents of a battery, so that items and clients do not need the store itself.
 * @param fillFraction The used fraction of the capacity, between 0 and 1.
 * @param typeCount The number of distinct prototypes.
 * @author rubensworks
 */
public record ContentSummary(float fillFraction, int typeCount) {

    public static final ContentSummary EMPTY = new ContentSummary(0, 0);

    public static final Codec<ContentSummary> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.floatRange(0, 1).fieldOf("fill_fraction").forGetter(ContentSummary::fillFraction),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("type_count").forGetter(ContentSummary::typeCount)
    ).apply(builder, ContentSummary::new));

    public static final StreamCodec<ByteBuf, ContentSummary> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, ContentSummary::fillFraction,
            ByteBufCodecs.VAR_INT, ContentSummary::typeCount,
            ContentSummary::new
    );

    public static ContentSummary of(IIngredientStore<?, ?> store) {
        long capacity = store.getCapacity();
        long used = store.getUsed();
        float fillFraction = capacity <= 0 ? (used > 0 ? 1 : 0) : (float) Math.min(1D, (double) used / capacity);
        return new ContentSummary(fillFraction, store.getTypeCount());
    }

}
