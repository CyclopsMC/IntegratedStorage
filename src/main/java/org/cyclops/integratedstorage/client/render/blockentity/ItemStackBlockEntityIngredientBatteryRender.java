package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;
import org.joml.Vector3fc;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Renders the contents of battery items, with the same renderer as placed batteries.
 * The block itself is rendered by the block model in the item model definition.
 * @author rubensworks
 */
public class ItemStackBlockEntityIngredientBatteryRender implements SpecialModelRenderer<ItemStackBlockEntityIngredientBatteryRender.Argument> {

    // A block entity of each battery block, to find the renderer of its type, which is replaced when resources are reloaded
    private static final Map<Block, Optional<BlockEntity>> BLOCK_ENTITIES = new IdentityHashMap<>();

    @Nullable
    @Override
    public Argument extractArgument(ItemStack itemStack) {
        return getArgument(itemStack);
    }

    @Override
    public void submit(@Nullable Argument argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       int overlayCoords, boolean hasFoil, int outlineColor) {
        if (argument != null) {
            submitContents(argument.renderer(), argument, poseStack, submitNodeCollector, lightCoords);
        }
    }

    private static <S extends RenderBlockEntityIngredientBatteryBase.RenderState> void submitContents(RenderBlockEntityIngredientBatteryBase<S> renderer,
            Argument argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light) {
        S state = renderer.createItemRenderState(argument.summary(), argument.fill(), argument.creative(), Minecraft.getInstance().level);
        renderer.submitContents(state, poseStack, submitNodeCollector, light);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {

    }

    /**
     * @param itemStack An item.
     * @return What is rendered of a battery item, or null if nothing.
     */
    @Nullable
    public static Argument getArgument(ItemStack itemStack) {
        if (!(itemStack.getItem() instanceof ItemBlockIngredientBattery item)) {
            return null;
        }
        RenderBlockEntityIngredientBatteryBase<?> renderer = getRenderer(item.getBlock());
        if (renderer == null) {
            return null;
        }
        return new Argument(renderer, itemStack.getOrDefault(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.EMPTY),
                (float) item.getFill(itemStack), item.isCreative(), GeneralConfig.itemBatteryRenderFill, GeneralConfig.itemBatteryRenderIcons);
    }

    /**
     * @param itemStack An item.
     * @return If the rendered contents of the battery item change over time.
     */
    public static boolean isAnimated(ItemStack itemStack) {
        Argument argument = getArgument(itemStack);
        return argument != null && argument.fill() > 0 && isAnimated(argument.renderer(), argument);
    }

    private static <S extends RenderBlockEntityIngredientBatteryBase.RenderState> boolean isAnimated(RenderBlockEntityIngredientBatteryBase<S> renderer,
                                                                                                    Argument argument) {
        return renderer.isAnimated(renderer.createItemRenderState(argument.summary(), argument.fill(), argument.creative(),
                Minecraft.getInstance().level));
    }

    @Nullable
    protected static RenderBlockEntityIngredientBatteryBase<?> getRenderer(Block block) {
        BlockEntity blockEntity = BLOCK_ENTITIES.computeIfAbsent(block, b -> Optional.ofNullable(b instanceof EntityBlock entityBlock
                ? entityBlock.newBlockEntity(BlockPos.ZERO, b.defaultBlockState()) : null)).orElse(null);
        if (blockEntity == null) {
            return null;
        }
        Object renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        return renderer instanceof RenderBlockEntityIngredientBatteryBase<?> base ? base : null;
    }

    /**
     * What is rendered of a battery item, which identifies cached renders of the item in GUIs.
     * @param renderer The renderer of its battery type.
     * @param summary The summary of the contents.
     * @param fill How full the battery is, between 0 and 1.
     * @param creative If a creative battery.
     * @param renderFill The fill setting, which changes the rendered contents.
     * @param renderIcons The icons setting, which changes the rendered contents.
     */
    public record Argument(RenderBlockEntityIngredientBatteryBase<?> renderer, ContentSummary summary, float fill, boolean creative,
                           boolean renderFill, boolean renderIcons) {

    }

    public record Unbaked() implements SpecialModelRenderer.Unbaked<Argument> {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(Unbaked::new);

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public SpecialModelRenderer<Argument> bake(BakingContext context) {
            return new ItemStackBlockEntityIngredientBatteryRender();
        }
    }

}
