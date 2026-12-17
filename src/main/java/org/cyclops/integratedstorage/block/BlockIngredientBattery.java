package org.cyclops.integratedstorage.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.cyclops.integrateddynamics.core.block.BlockContainerCabled;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityCableConnectable;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * A battery that stores ingredients of a battery type.
 * @author rubensworks
 */
public class BlockIngredientBattery extends BlockContainerCabled {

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
        return level.isClientSide() ? null : createTickerHelper(type, blockEntityType.get(), new BlockEntityCableConnectable.Ticker<>());
    }

    public IBatteryType<?, ?> getBatteryType() {
        return batteryType;
    }

    /**
     * @return If this battery offers an infinite quantity of everything that was ever inserted.
     */
    public boolean isCreative() {
        return creative;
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
