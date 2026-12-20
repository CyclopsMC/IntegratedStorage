package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The average colors of items, from the particle sprite of their model.
 * Only used on the main thread.
 * @author rubensworks
 */
public class ItemColorCache {

    private static final ItemColorCache INSTANCE = new ItemColorCache();

    private final Map<Item, Entry> colors = new Reference2ObjectOpenHashMap<>();
    private final LayerTrackingRenderState renderState = new LayerTrackingRenderState();
    private final RandomSource random = RandomSource.create();

    public static ItemColorCache getInstance() {
        return INSTANCE;
    }

    /**
     * @param itemStack An item.
     * @return The opaque ARGB average color of the item, tinted like its first layer.
     */
    public int getColor(ItemStack itemStack) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getItemModelResolver().updateForTopItem(renderState, itemStack, ItemDisplayContext.GUI, minecraft.level, null, 0);
        // Always pick the particle of the same layer
        random.setSeed(0);
        Material.Baked material = renderState.pickParticleMaterial(random);
        if (material == null) {
            return BatteryColors.WHITE;
        }
        TextureAtlasSprite sprite = material.sprite();
        Entry entry = colors.get(itemStack.getItem());
        // Sprites are replaced when resources are reloaded
        if (entry == null || entry.sprite() != sprite) {
            entry = new Entry(sprite, getAverageColor(sprite));
            colors.put(itemStack.getItem(), entry);
        }
        return BatteryColors.multiply(entry.color(), renderState.getFirstTint());
    }

    protected static int getAverageColor(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        try {
            NativeImage image = contents.byMipLevel[0];
            int[] pixels = new int[contents.width() * contents.height()];
            for (int y = 0; y < contents.height(); y++) {
                for (int x = 0; x < contents.width(); x++) {
                    pixels[y * contents.width() + x] = image.getPixel(x, y);
                }
            }
            return BatteryColors.average(pixels);
        } catch (IllegalStateException | IllegalArgumentException e) {
            // The image was closed or has another format
            return BatteryColors.WHITE;
        }
    }

    private record Entry(TextureAtlasSprite sprite, int color) {

    }

    // Keeps the layers that models add, as their tints cannot be read otherwise
    private static class LayerTrackingRenderState extends ItemStackRenderState {

        private final List<LayerRenderState> layers = new ArrayList<>();

        @Override
        public LayerRenderState newLayer() {
            LayerRenderState layer = super.newLayer();
            layers.add(layer);
            return layer;
        }

        @Override
        public void clear() {
            super.clear();
            layers.clear();
        }

        public int getFirstTint() {
            if (layers.isEmpty()) {
                return BatteryColors.WHITE;
            }
            IntList tints = layers.getFirst().tintLayers();
            return tints.isEmpty() ? BatteryColors.WHITE : tints.getInt(0);
        }

    }

}
