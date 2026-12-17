package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Map;

/**
 * The average colors of items, from the particle sprite of their model.
 * @author rubensworks
 */
public class ItemColorCache {

    private static final ItemColorCache INSTANCE = new ItemColorCache();

    private final Map<Item, Entry> colors = new Reference2ObjectOpenHashMap<>();

    public static ItemColorCache getInstance() {
        return INSTANCE;
    }

    /**
     * @param itemStack An item.
     * @return The opaque ARGB average color of the item, tinted like its first layer.
     */
    public int getColor(ItemStack itemStack) {
        Minecraft minecraft = Minecraft.getInstance();
        TextureAtlasSprite sprite = minecraft.getItemRenderer().getItemModelShaper().getItemModel(itemStack).getParticleIcon(ModelData.EMPTY);
        Entry entry = colors.get(itemStack.getItem());
        // Sprites are replaced when resources are reloaded
        if (entry == null || entry.sprite() != sprite) {
            entry = new Entry(sprite, getAverageColor(sprite));
            colors.put(itemStack.getItem(), entry);
        }
        return BatteryColors.multiply(entry.color(), minecraft.getItemColors().getColor(itemStack, 0));
    }

    protected static int getAverageColor(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        try {
            NativeImage image = contents.byMipLevel[0];
            int[] pixels = new int[contents.width() * contents.height()];
            for (int y = 0; y < contents.height(); y++) {
                for (int x = 0; x < contents.width(); x++) {
                    pixels[y * contents.width() + x] = image.getPixelRGBA(x, y);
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

}
