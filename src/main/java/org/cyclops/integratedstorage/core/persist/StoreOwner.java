package org.cyclops.integratedstorage.core.persist;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

/**
 * What currently holds a store.
 * @author rubensworks
 */
public sealed interface StoreOwner permits StoreOwner.Block, StoreOwner.Item, StoreOwner.None {

    public static final StoreOwner ITEM = new Item();
    public static final StoreOwner NONE = new None();

    public static final String KEY_TYPE = "Type";
    public static final String KEY_DIMENSION = "Dimension";
    public static final String KEY_POS = "Pos";

    public CompoundTag serialize();

    /**
     * @param tag A serialized owner.
     * @return The owner, or {@link #NONE} if the tag is invalid.
     */
    public static StoreOwner deserialize(CompoundTag tag) {
        return switch (tag.getStringOr(KEY_TYPE, "")) {
            case Block.TYPE -> {
                Identifier dimension = Identifier.tryParse(tag.getStringOr(KEY_DIMENSION, ""));
                yield dimension == null || tag.getLong(KEY_POS).isEmpty() ? NONE
                        : new Block(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLongOr(KEY_POS, 0)));
            }
            case Item.TYPE -> ITEM;
            default -> NONE;
        };
    }

    /**
     * A block at a position.
     * @param dimension The dimension.
     * @param pos The position.
     */
    public static record Block(ResourceKey<Level> dimension, BlockPos pos) implements StoreOwner {
        public static final String TYPE = "block";

        public Block {
            pos = pos.immutable();
        }

        @Override
        public CompoundTag serialize() {
            CompoundTag tag = new CompoundTag();
            tag.putString(KEY_TYPE, TYPE);
            tag.putString(KEY_DIMENSION, dimension.identifier().toString());
            tag.putLong(KEY_POS, pos.asLong());
            return tag;
        }
    }

    /**
     * An item, somewhere.
     */
    public static record Item() implements StoreOwner {
        public static final String TYPE = "item";

        @Override
        public CompoundTag serialize() {
            CompoundTag tag = new CompoundTag();
            tag.putString(KEY_TYPE, TYPE);
            return tag;
        }
    }

    /**
     * Nothing.
     */
    public static record None() implements StoreOwner {
        public static final String TYPE = "none";

        @Override
        public CompoundTag serialize() {
            CompoundTag tag = new CompoundTag();
            tag.putString(KEY_TYPE, TYPE);
            return tag;
        }
    }

}
