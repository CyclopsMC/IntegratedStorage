package org.cyclops.integratedstorage.advancement.criterion;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Optional;

/**
 * Triggers when a player sets a filter variable in a battery that can be used in its network.
 * @author rubensworks
 */
public class BatteryFilterSetTrigger extends SimpleCriterionTrigger<BatteryFilterSetTrigger.Instance> {

    public static final Codec<Instance> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                    LootItemCondition.CODEC.optionalFieldOf("player").forGetter(Instance::player)
            )
            .apply(builder, Instance::new));

    @Override
    public Codec<Instance> codec() {
        return CODEC;
    }

    public void trigger(ServerPlayer player) {
        this.trigger(player, instance -> true);
    }

    public static record Instance(
            Optional<Holder<LootItemCondition>> player
    ) implements SimpleCriterionTrigger.SimpleInstance {
    }

}
