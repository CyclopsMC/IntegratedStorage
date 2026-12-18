package org.cyclops.integratedstorage.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.cyclops.integratedstorage.IntegratedStorage;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClient;
import org.cyclops.integratedstorage.api.battery.client.IBatteryTypeClientRegistry;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Renders battery items as their block, with the same contents as placed batteries.
 * @author rubensworks
 */
public class ItemStackBlockEntityIngredientBatteryRender extends BlockEntityWithoutLevelRenderer {

    private final Map<IBatteryType<?, ?>, Optional<RenderBlockEntityIngredientBatteryBase>> renderers = new IdentityHashMap<>();

    public ItemStackBlockEntityIngredientBatteryRender() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack itemStack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource buffer,
                             int combinedLight, int combinedOverlay) {
        if (!(itemStack.getItem() instanceof ItemBlockIngredientBattery item)) {
            return;
        }
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(item.getBlock().defaultBlockState(), poseStack, buffer,
                combinedLight, combinedOverlay, ModelData.EMPTY, null);
        RenderBlockEntityIngredientBatteryBase renderer = getRenderer(item.getBatteryType());
        if (renderer != null) {
            renderer.renderContents(null, itemStack.getOrDefault(RegistryEntries.COMPONENT_CONTENT_SUMMARY, ContentSummary.EMPTY),
                    (float) item.getFill(itemStack), item.isCreative(), 0, poseStack, buffer, combinedLight);
        }
    }

    @Nullable
    protected RenderBlockEntityIngredientBatteryBase getRenderer(IBatteryType<?, ?> batteryType) {
        return renderers.computeIfAbsent(batteryType, type -> {
            IBatteryTypeClient<?> client = IntegratedStorage._instance.getRegistryManager()
                    .getRegistry(IBatteryTypeClientRegistry.class).getClient(type);
            BlockEntityRendererProvider<BlockEntityIngredientBattery> provider = client == null ? null : client.getBlockEntityRenderer();
            if (provider == null) {
                return Optional.empty();
            }
            Minecraft mc = Minecraft.getInstance();
            BlockEntityRenderer<BlockEntityIngredientBattery> renderer = provider.create(new BlockEntityRendererProvider.Context(
                    mc.getBlockEntityRenderDispatcher(), mc.getBlockRenderer(), mc.getItemRenderer(), mc.getEntityRenderDispatcher(),
                    mc.getEntityModels(), mc.font));
            return renderer instanceof RenderBlockEntityIngredientBatteryBase base ? Optional.of(base) : Optional.empty();
        }).orElse(null);
    }

}
