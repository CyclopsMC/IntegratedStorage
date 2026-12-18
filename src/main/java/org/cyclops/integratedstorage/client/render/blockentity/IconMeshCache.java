package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The icon meshes of the items that were rendered most recently, shared by all batteries.
 * @author rubensworks
 */
public final class IconMeshCache {

    public static final int MAX_SIZE = 1024;
    private static final IconMeshCache INSTANCE = new IconMeshCache();

    private final Map<Key, IconMesh> meshes = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, IconMesh> eldest) {
            return size() > MAX_SIZE;
        }
    };

    private IconMeshCache() {

    }

    public static IconMeshCache getInstance() {
        return INSTANCE;
    }

    /**
     * @param itemRenderer The item renderer.
     * @param stack An item.
     * @param model The current item model of the item, with its overrides resolved.
     * @return The mesh of the item, or null if it must be rendered through its model every time.
     */
    @Nullable
    public IconMesh get(ItemRenderer itemRenderer, ItemStack stack, BakedModel model) {
        if (!IconMesh.canRecord(stack, model)) {
            return null;
        }
        Key key = new Key(stack);
        IconMesh mesh = meshes.get(key);
        if (mesh == null || !mesh.isFor(model)) {
            mesh = IconMesh.record(itemRenderer, stack, model);
            meshes.put(new Key(stack.copyWithCount(1)), mesh);
        }
        return mesh;
    }

    // Items with the same components look the same, whatever their count
    private record Key(ItemStack stack) {

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Key key && ItemStack.isSameItemSameComponents(stack, key.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }

    }

}
