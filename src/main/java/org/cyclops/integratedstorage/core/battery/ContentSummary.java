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
 * @param used The used capacity.
 * @param typeCount The number of distinct prototypes.
 * @author rubensworks
 */
public record ContentSummary(long used, int typeCount) {

    public static final ContentSummary EMPTY = new ContentSummary(0, 0);

    public static final Codec<ContentSummary> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.LONG.optionalFieldOf("used", 0L).forGetter(ContentSummary::used),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("type_count").forGetter(ContentSummary::typeCount)
    ).apply(builder, ContentSummary::new));

    public static final StreamCodec<ByteBuf, ContentSummary> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, ContentSummary::used,
            ByteBufCodecs.VAR_INT, ContentSummary::typeCount,
            ContentSummary::new
    );

    public static ContentSummary of(IIngredientStore<?, ?> store) {
        return new ContentSummary(store.getUsed(), store.getTypeCount());
    }

}
