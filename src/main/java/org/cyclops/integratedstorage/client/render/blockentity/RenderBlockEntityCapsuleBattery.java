package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.integratedstorage.core.battery.ContentSummary;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renders a capsule-style battery.
 * @param <T> The instance type.
 * @author rubensworks
 */
public abstract class RenderBlockEntityCapsuleBattery<T> extends RenderBlockEntityIngredientBatteryBase<RenderBlockEntityCapsuleBattery.RenderState<T>> {

    // The capsule in the side texture, which is pinched in the middle
    public static final BatteryWindow WINDOW = new BatteryWindow(List.of(
            new BatteryWindow.Span(2, 3, 6, 10),
            new BatteryWindow.Span(3, 4, 5, 11),
            new BatteryWindow.Span(4, 7, 4, 12),
            new BatteryWindow.Span(7, 9, 5, 11),
            new BatteryWindow.Span(9, 12, 4, 12),
            new BatteryWindow.Span(12, 13, 5, 11),
            new BatteryWindow.Span(13, 14, 6, 10)
    ));
    // One pixel, so that small amounts remain visible
    public static final float MIN_BAND_HEIGHT = 1F / BatteryWindow.TEXTURE_SIZE;

    private final Identifier glassTexture;
    // The band heights of each summary that is rendered, until it is replaced by a new summary
    private final Map<ContentSummary, Bands> bands = new MapMaker().weakKeys().makeMap();

    /**
     * @param glassTexture The reflections and level marks of the capsule, which stay visible in front of the contents.
     */
    protected RenderBlockEntityCapsuleBattery(Identifier glassTexture) {
        super(WINDOW);
        this.glassTexture = glassTexture;
    }

    @Override
    public RenderState<T> createRenderState() {
        return new RenderState<>();
    }

    /**
     * @param prototype A prototype.
     * @return The sprite that fills its band.
     */
    protected abstract TextureAtlasSprite getSprite(T prototype);

    /**
     * Creative batteries are never full or empty, so they can show an animated sprite instead.
     * @param prototype A prototype.
     * @return The sprite that fills its band in creative batteries.
     */
    protected TextureAtlasSprite getCreativeSprite(T prototype) {
        return getSprite(prototype);
    }

    /**
     * @param prototype A prototype.
     * @return The ARGB tint of its sprite.
     */
    protected abstract int getColor(T prototype);

    /**
     * @param prototype A prototype.
     * @param light The packed light of the side.
     * @return The packed light of its band, which glowing types can raise.
     */
    protected int getLight(T prototype, int light) {
        return light;
    }

    @SuppressWarnings("unchecked")
    protected List<ContentSummary.Entry<T>> getEntries(ContentSummary summary) {
        return (List<ContentSummary.Entry<T>>) (List<?>) summary.top().entries();
    }

    // The sprite of the bottom band
    @Override
    protected TextureAtlasSprite getSprite(RenderState<T> state, Direction side) {
        return state.sprites.length == 0 ? getSprite(glassTexture) : state.sprites[0];
    }

    protected TextureAtlasSprite getSprite(Identifier texture) {
        return IModHelpers.get().getRenderHelpers().getBlockTextureGetter().apply(texture);
    }

    /**
     * @param summary The summary of the contents.
     * @param fill How full the battery is.
     * @return The heights of the bands of the largest types.
     */
    protected float[] getHeights(ContentSummary summary, float fill) {
        Bands cached = bands.get(summary);
        if (cached != null && cached.fill() == fill) {
            return cached.heights();
        }
        List<ContentSummary.Entry<T>> entries = getEntries(summary);
        long[] quantities = new long[entries.size()];
        for (int i = 0; i < quantities.length; i++) {
            quantities[i] = entries.get(i).quantity();
        }
        // Batteries with a little content show at least one pixel of it
        float height = Math.max(MIN_BAND_HEIGHT, getFillHeight(fill) - getFillHeightMin());
        float[] heights = FillBands.divide(quantities, height, MIN_BAND_HEIGHT);
        bands.put(summary, new Bands(fill, heights));
        return heights;
    }

    @Override
    protected void extractContents(@Nullable Level level, RenderState<T> state, float partialTicks) {
        if (state.fillFraction <= 0) {
            return;
        }
        List<ContentSummary.Entry<T>> entries = getEntries(state.summary);
        state.heights = getHeights(state.summary, state.fillFraction);
        int count = state.heights.length;
        state.prototypes = new ArrayList<>(count);
        state.sprites = new TextureAtlasSprite[count];
        state.colors = new int[count];
        for (int i = 0; i < count; i++) {
            T prototype = entries.get(i).prototype();
            state.prototypes.add(prototype);
            state.sprites[i] = state.creative ? getCreativeSprite(prototype) : getSprite(prototype);
            state.colors[i] = getColor(prototype);
        }
        state.glass = getSprite(glassTexture);
    }

    @Override
    public boolean isAnimated(RenderState<T> state) {
        for (TextureAtlasSprite sprite : state.sprites) {
            if (sprite.contents().isAnimated()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void submitContents(RenderState<T> state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int itemLight) {
        if (state.fillFraction <= 0 || state.glass == null) {
            return;
        }
        TextureAtlasSprite glass = state.glass;
        for (Direction side : state.sides) {
            int sideLight = getLight(state, side, itemLight);
            float y = getFillHeightMin();
            int glassColor = getShadedColor(state, side, COLOR_WHITE);
            for (int i = 0; i < state.heights.length; i++) {
                TextureAtlasSprite sprite = state.sprites[i];
                int bandLight = getLight(state.prototypes.get(i), sideLight);
                renderWindowBand(poseStack, submitNodeCollector, getRenderType(state, sprite), side, WINDOW, y, y + state.heights[i],
                        OFFSET_CONTENTS, sprite, getShadedColor(state, side, state.colors[i]), bandLight);
                // The glass is lit by the contents behind it, so it does not darken glowing contents
                renderWindowBand(poseStack, submitNodeCollector, getRenderType(state, glass), side, WINDOW, y, y + state.heights[i],
                        OFFSET_OVERLAY, glass, glassColor, bandLight);
                y += state.heights[i];
            }
        }
    }

    public static class RenderState<T> extends RenderBlockEntityIngredientBatteryBase.RenderState {
        public float[] heights = new float[0];
        public List<T> prototypes = List.of();
        public TextureAtlasSprite[] sprites = new TextureAtlasSprite[0];
        public int[] colors = new int[0];
        @Nullable
        public TextureAtlasSprite glass;
    }

    private record Bands(float fill, float[] heights) {

    }

}
