package org.cyclops.integratedstorage.core.persist;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.Test;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author rubensworks
 */
public class TestStoreRegistry {

    private static final ResourceKey<Level> NETHER = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("minecraft:the_nether"));
    private static final ResourceLocation ITEMS = ResourceLocation.parse("minecraft:itemstack");

    @Test
    public void testOwnerRoundTrip() {
        StoreOwner block = new StoreOwner.Block(NETHER, new BlockPos(-5, 70, 123456));
        assertThat(StoreOwner.deserialize(block.serialize()), is(block));
        assertThat(StoreOwner.deserialize(StoreOwner.ITEM.serialize()), is(StoreOwner.ITEM));
        assertThat(StoreOwner.deserialize(StoreOwner.NONE.serialize()), is(StoreOwner.NONE));
    }

    @Test
    public void testOwnerInvalidIsNone() {
        assertThat(StoreOwner.deserialize(new CompoundTag()), is(StoreOwner.NONE));
        CompoundTag tag = new StoreOwner.Block(NETHER, BlockPos.ZERO).serialize();
        tag.remove(StoreOwner.KEY_POS);
        assertThat(StoreOwner.deserialize(tag), is(StoreOwner.NONE));
    }

    @Test
    public void testBlockOwnerPositionIsImmutable() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(1, 2, 3);
        StoreOwner.Block owner = new StoreOwner.Block(NETHER, pos);
        pos.set(4, 5, 6);
        assertThat(owner.pos(), is(new BlockPos(1, 2, 3)));
    }

    @Test
    public void testMetaRoundTrip() {
        StoreMeta meta = new StoreMeta(ITEMS, 1L << 40, new StoreOwner.Block(NETHER, new BlockPos(1, 2, 3)));
        assertThat(StoreMeta.deserialize(meta.serialize()), is(meta));
        assertThat(meta.withOwner(StoreOwner.ITEM), is(new StoreMeta(ITEMS, 1L << 40, StoreOwner.ITEM)));
        assertThat(StoreMeta.deserialize(new CompoundTag()), is(nullValue()));
    }

    @Test
    public void testRegistryRoundTrip() {
        StoreRegistry registry = new StoreRegistry();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        registry.put(a, new StoreMeta(ITEMS, 100, StoreOwner.ITEM));
        registry.put(b, new StoreMeta(ITEMS, 200, new StoreOwner.Block(NETHER, new BlockPos(1, 2, 3))));
        StoreRegistry loaded = StoreRegistry.load(registry.save(new CompoundTag(), null), null);
        assertThat(loaded.getStores(), is(registry.getStores()));
        assertThat(loaded.isDirty(), is(false));
    }

    @Test
    public void testRegistryDirty() {
        StoreRegistry registry = new StoreRegistry();
        UUID id = UUID.randomUUID();
        assertThat(registry.isDirty(), is(false));
        registry.remove(id);
        assertThat(registry.isDirty(), is(false));
        registry.put(id, new StoreMeta(ITEMS, 100, StoreOwner.NONE));
        assertThat(registry.isDirty(), is(true));
        registry.setDirty(false);
        registry.remove(id);
        assertThat(registry.isDirty(), is(true));
        assertThat(registry.get(id), is(nullValue()));
    }

    @Test
    public void testRegistrySkipsInvalidEntries() {
        UUID id = UUID.randomUUID();
        CompoundTag valid = new StoreMeta(ITEMS, 100, StoreOwner.NONE).serialize();
        valid.putUUID(StoreRegistry.KEY_ID, id);
        CompoundTag withoutId = new StoreMeta(ITEMS, 100, StoreOwner.NONE).serialize();
        CompoundTag withoutComponent = new CompoundTag();
        withoutComponent.putUUID(StoreRegistry.KEY_ID, UUID.randomUUID());
        ListTag list = new ListTag();
        list.add(withoutId);
        list.add(valid);
        list.add(withoutComponent);
        CompoundTag tag = new CompoundTag();
        tag.put(StoreRegistry.KEY_STORES, list);
        assertThat(StoreRegistry.load(tag, null).getStores(), is(Map.of(id, new StoreMeta(ITEMS, 100, StoreOwner.NONE))));
    }

}
