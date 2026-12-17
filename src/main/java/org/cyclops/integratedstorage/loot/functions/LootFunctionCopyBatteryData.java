package org.cyclops.integratedstorage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import java.util.List;

/**
 * Copies the store and capacity of a battery to its item.
 * @author rubensworks
 */
public class LootFunctionCopyBatteryData extends LootItemConditionalFunction {

    public static final MapCodec<LootFunctionCopyBatteryData> CODEC = RecordCodecBuilder.mapCodec(
            builder -> commonFields(builder).apply(builder, LootFunctionCopyBatteryData::new)
    );
    public static final LootItemFunctionType<LootFunctionCopyBatteryData> TYPE = new LootItemFunctionType<>(LootFunctionCopyBatteryData.CODEC);

    protected LootFunctionCopyBatteryData(List<LootItemCondition> conditions) {
        super(conditions);
    }

    @Override
    public ItemStack run(ItemStack itemStack, LootContext lootContext) {
        if (lootContext.getParamOrNull(LootContextParams.BLOCK_ENTITY) instanceof BlockEntityIngredientBattery battery) {
            battery.writeToItem(itemStack);
        }
        return itemStack;
    }

    @Override
    public LootItemFunctionType<LootFunctionCopyBatteryData> getType() {
        return TYPE;
    }

}
