package org.cyclops.integratedstorage.advancement.criterion;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Container;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.cyclops.cyclopscore.advancement.criterion.ICriterionInstanceTestable;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import java.util.Locale;
import java.util.Optional;

/**
 * Triggers when a player upgrades a battery, by combining batteries in a crafting grid, or by absorbing one into a placed battery.
 * @author rubensworks
 */
public class BatteryUpgradedTrigger extends SimpleCriterionTrigger<BatteryUpgradedTrigger.Instance> {

    public static final Codec<Instance> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                    EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                    Method.CODEC.optionalFieldOf("method").forGetter(Instance::method)
            )
            .apply(builder, Instance::new));

    public BatteryUpgradedTrigger() {
        NeoForge.EVENT_BUS.register(this);
    }

    @Override
    public Codec<Instance> codec() {
        return CODEC;
    }

    public void trigger(ServerPlayer player, Method method) {
        this.trigger(player, instance -> instance.test(player, method));
    }

    // The base recipes of batteries contain no batteries, so a battery crafted from batteries is a combination
    @SubscribeEvent
    public void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getCrafting().getItem() instanceof ItemBlockIngredientBattery) {
            Container grid = event.getInventory();
            for (int i = 0; i < grid.getContainerSize(); i++) {
                if (grid.getItem(i).getItem() instanceof ItemBlockIngredientBattery) {
                    trigger(player, Method.CRAFTING);
                    return;
                }
            }
        }
    }

    public static enum Method implements StringRepresentable {
        CRAFTING,
        ABSORBING;

        public static final Codec<Method> CODEC = StringRepresentable.fromEnum(Method::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static record Instance(
            Optional<ContextAwarePredicate> player,
            Optional<Method> method
    ) implements SimpleCriterionTrigger.SimpleInstance, ICriterionInstanceTestable<Method> {
        @Override
        public boolean test(ServerPlayer player, Method method) {
            return this.method.isEmpty() || this.method.get() == method;
        }
    }

}
