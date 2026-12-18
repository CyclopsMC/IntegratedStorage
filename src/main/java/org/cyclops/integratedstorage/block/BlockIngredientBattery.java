package org.cyclops.integratedstorage.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.Containers;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.cyclops.cyclopscore.block.IBlockGui;
import org.cyclops.integrateddynamics.core.block.BlockContainerCabled;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * A battery that stores ingredients of a battery type.
 * @author rubensworks
 */
public class BlockIngredientBattery extends BlockContainerCabled implements IBlockGui {

    private final IBatteryType<?, ?> batteryType;
    private final boolean creative;
    private final Supplier<BlockEntityType<BlockEntityIngredientBattery>> blockEntityType;
    private final MapCodec<BlockIngredientBattery> codec;

    public BlockIngredientBattery(Properties properties, IBatteryType<?, ?> batteryType, boolean creative,
                                  Supplier<BlockEntityType<BlockEntityIngredientBattery>> blockEntityType) {
        super(properties, (pos, state) -> new BlockEntityIngredientBattery(blockEntityType.get(), pos, state));
        this.batteryType = batteryType;
        this.creative = creative;
        this.blockEntityType = blockEntityType;
        this.codec = simpleCodec(props -> new BlockIngredientBattery(props, batteryType, creative, blockEntityType));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, blockEntityType.get(), new BlockEntityIngredientBattery.Ticker());
    }

    public IBatteryType<?, ?> getBatteryType() {
        return batteryType;
    }

    /**
     * @return If this battery offers an infinite quantity of each type that it is configured with.
     */
    public boolean isCreative() {
        return creative;
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player,
                                           InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult result = super.useItemOn(heldItem, state, level, pos, player, hand, hit);
        if (result != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION || !isCreative() || !player.isCreative()
                || !BlockEntityIngredientBattery.canProvide(batteryType, heldItem)) {
            return result;
        }
        // Creative players toggle the ingredient of the held item, which is not consumed
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery) {
            BlockEntityIngredientBattery.ProvidedToggle toggle = battery.toggleProvided(heldItem);
            if (toggle != null) {
                player.displayClientMessage(Component.translatable(toggle.provided()
                        ? "general.integratedstorage.battery.provided" : "general.integratedstorage.battery.not_provided",
                        toggle.name()), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult result = super.useWithoutItem(state, level, pos, player, hit);
        if (result.consumesAction()) {
            return result;
        }
        // Sneaking passes, so that it stays free for interactions with items
        return IBlockGui.onBlockActivatedHook(this, this::getMenuProvider, state, level, pos, player, hit);
    }

    @Override
    public void writeExtraGuiData(FriendlyByteBuf packetBuffer, Level level, Player player, BlockPos pos, BlockHitResult hit) {
        packetBuffer.writeResourceLocation(BuiltInRegistries.BLOCK.getKey(this));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery ? battery.getComparatorSignal() : 0;
    }

    @Override
    public void onRemove(BlockState oldState, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        // Like the variables of parts, the filter is dropped instead of being kept in the battery item
        if (!oldState.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery) {
            Containers.dropContents(level, pos, battery.getFilter().getInventory());
        }
        super.onRemove(oldState, level, pos, newState, isMoving);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Like shulker boxes, non-empty batteries are not lost when broken in creative mode
        if (!level.isClientSide() && player.isCreative()
                && level.getBlockEntity(pos) instanceof BlockEntityIngredientBattery battery && battery.hasContents()) {
            ItemStack itemStack = new ItemStack(this);
            battery.writeToItem(itemStack);
            ItemEntity itemEntity = new ItemEntity(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, itemStack);
            itemEntity.setDefaultPickUpDelay();
            level.addFreshEntity(itemEntity);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

}
