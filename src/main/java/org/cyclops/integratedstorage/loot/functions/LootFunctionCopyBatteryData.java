package org.cyclops.integratedstorage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import java.util.Optional;

/**
 * Copies the store and capacity of a battery to its item.
 * @author rubensworks
 */
public class LootFunctionCopyBatteryData extends LootItemConditionalFunction {

    public static final MapCodec<LootFunctionCopyBatteryData> CODEC = RecordCodecBuilder.mapCodec(
            builder -> commonFields(builder).apply(builder, LootFunctionCopyBatteryData::new)
    );

    protected LootFunctionCopyBatteryData(Optional<Holder<LootItemCondition>> condition) {
        super(condition);
    }

    @Override
    public ItemStack run(ItemStack itemStack, LootContext lootContext) {
        if (lootContext.getOptional(LootContextParams.BLOCK_ENTITY) instanceof BlockEntityIngredientBattery battery) {
            battery.writeToItem(itemStack);
        }
        return itemStack;
    }

    @Override
    protected void validateCustom(ValidationContext context) {
    }

    @Override
    public MapCodec<? extends LootItemConditionalFunction> codec() {
        return CODEC;
    }

}
