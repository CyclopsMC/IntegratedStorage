package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.integrateddynamics.core.blockentity.BatteryAbsorbResult;
import org.cyclops.integrateddynamics.core.inventory.container.ContainerBatteryBase;
import org.cyclops.integrateddynamics.core.inventory.container.slot.SlotVariable;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.advancement.criterion.BatteryUpgradedTrigger;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BatteryFilter;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;
import org.cyclops.integratedstorage.core.battery.ContentSummary;
import org.cyclops.integratedstorage.core.store.IIngredientStore;
import org.cyclops.integratedstorage.item.ItemBlockIngredientBattery;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Container for the network settings and a summary of the contents of a battery,
 * with a slot that absorbs battery items into the battery, and a slot for its filter variable.
 * @author rubensworks
 */
public class ContainerIngredientBattery extends ContainerBatteryBase {

    public static final int ABSORB_SLOT_X = 152;
    public static final int ABSORB_SLOT_Y = 46;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 152;
    public static final int FILTER_SLOT_X = 152;
    public static final int FILTER_SLOT_Y = 112;

    private final Optional<BlockEntityIngredientBattery> battery;
    private final Slot filterSlot;

    private final Supplier<Tag> variableContentSummary;
    private final Supplier<Tag> variableCapacity;
    private final int lockedValueId;
    private final int voidOverflowValueId;
    private final int filterErrorsValueId;
    @Nullable
    private ContentSummary encodedSummary;
    private Tag encodedSummaryTag = new CompoundTag();
    @Nullable
    private Tag decodedSummaryTag;
    private ContentSummary decodedSummary = ContentSummary.EMPTY;

    public ContainerIngredientBattery(int id, Inventory playerInventory, FriendlyByteBuf packetBuffer) {
        this(id, playerInventory, (RegistryFriendlyByteBuf) packetBuffer);
    }

    public ContainerIngredientBattery(int id, Inventory playerInventory, RegistryFriendlyByteBuf packetBuffer) {
        this(id, playerInventory, (BlockIngredientBattery) BuiltInRegistries.BLOCK.getValue(packetBuffer.readIdentifier()), Optional.empty());
    }

    public ContainerIngredientBattery(int id, Inventory playerInventory, BlockEntityIngredientBattery battery) {
        this(id, playerInventory, battery.getBlock(), Optional.of(battery));
    }

    protected ContainerIngredientBattery(int id, Inventory playerInventory, BlockIngredientBattery block,
                                         Optional<BlockEntityIngredientBattery> battery) {
        super(RegistryEntries.CONTAINER_BATTERY.get(), id, playerInventory, block, battery, ABSORB_SLOT_X, ABSORB_SLOT_Y);
        this.battery = battery;

        Container filterInventory = battery.<Container>map(b -> b.getFilter().getInventory()).orElseGet(() -> new SimpleContainer(1));
        this.filterSlot = addSlot(new SlotFilter(filterInventory, BatteryFilter.SLOT, FILTER_SLOT_X, FILTER_SLOT_Y));
        addPlayerInventory(playerInventory, INVENTORY_X, INVENTORY_Y);

        this.variableContentSummary = registerSyncedVariable(Tag.class, this::encodeContentSummary);
        // Synced variables have no long type
        this.variableCapacity = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getCapacity).orElse(0L)));
        this.lockedValueId = getNextValueId();
        this.voidOverflowValueId = getNextValueId();
        this.filterErrorsValueId = getNextValueId();
    }

    @Override
    protected boolean isAbsorbable(ItemStack itemStack) {
        return itemStack.getItem() instanceof ItemBlockIngredientBattery item && item.getBlock() == getBlock();
    }

    @Override
    protected BatteryAbsorbResult absorb(ItemStack itemStack) {
        return battery.orElseThrow().absorb(itemStack);
    }

    @Override
    protected void onAbsorbed() {
        if (player instanceof ServerPlayer serverPlayer) {
            RegistryEntries.CRITERION_TRIGGER_BATTERY_UPGRADED.get().trigger(serverPlayer, BatteryUpgradedTrigger.Method.ABSORBING);
        }
    }

    protected void onFilterChanged() {
        if (player instanceof ServerPlayer serverPlayer && battery.isPresent()) {
            BatteryFilter filter = battery.get().getFilter();
            if (filter.getVariable() != null && filter.getErrors().isEmpty()) {
                RegistryEntries.CRITERION_TRIGGER_BATTERY_FILTER_SET.get().trigger(serverPlayer);
            }
        }
    }

    // The battery keeps the same summary until its store changes, so it is only encoded again after changes
    protected Tag encodeContentSummary() {
        ContentSummary summary = battery.map(BlockEntityIngredientBattery::getContentSummary).orElse(ContentSummary.EMPTY);
        if (summary != encodedSummary) {
            encodedSummary = summary;
            encodedSummaryTag = ContentSummary.CODEC.encodeStart(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), summary)
                    .result().orElseGet(CompoundTag::new);
        }
        return encodedSummaryTag;
    }

    /**
     * @return The exact summary of the contents of the battery.
     */
    public ContentSummary getContentSummary() {
        Tag tag = variableContentSummary.get();
        if (tag != decodedSummaryTag) {
            decodedSummaryTag = tag;
            decodedSummary = tag == null ? ContentSummary.EMPTY : ContentSummary.CODEC
                    .parse(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag)
                    .result().orElse(ContentSummary.EMPTY);
        }
        return decodedSummary;
    }

    protected Optional<IIngredientStore<?, ?>> getStore() {
        return battery.map(BlockEntityIngredientBattery::getStore);
    }

    @Override
    public BlockIngredientBattery getBlock() {
        return (BlockIngredientBattery) super.getBlock();
    }

    public IBatteryType<?, ?> getBatteryType() {
        return getBlock().getBatteryType();
    }

    @Override
    public boolean isCreative() {
        return getBlock().isCreative();
    }

    public Slot getFilterSlot() {
        return filterSlot;
    }

    public List<Component> getFilterErrors() {
        return ValueNotifierHelpers.getValueTextComponentList(this, filterErrorsValueId);
    }

    @Override
    public long getUsed() {
        return getContentSummary().used();
    }

    @Override
    public long getCapacity() {
        return getLong(variableCapacity);
    }

    protected static long getLong(Supplier<Tag> variable) {
        return variable.get() instanceof NumericTag tag ? tag.longValue() : 0;
    }

    public int getTypeCount() {
        return getContentSummary().typeCount();
    }

    @Override
    protected int getBatteryPriority() {
        return battery.orElseThrow().getPriority();
    }

    @Override
    protected int getBatteryChannel() {
        return battery.orElseThrow().getChannel();
    }

    @Override
    protected void setBatteryPriorityAndChannel(int priority, int channel) {
        battery.orElseThrow().setPriorityAndChannel(priority, channel);
    }

    public int getLockedValueId() {
        return lockedValueId;
    }

    public int getVoidOverflowValueId() {
        return voidOverflowValueId;
    }

    public boolean isLocked() {
        return ValueNotifierHelpers.getValueBoolean(this, lockedValueId);
    }

    public boolean isVoidOverflow() {
        return ValueNotifierHelpers.getValueBoolean(this, voidOverflowValueId);
    }

    @Override
    protected void initializeValues() {
        super.initializeValues();
        ValueNotifierHelpers.setValue(this, lockedValueId, battery.map(BlockEntityIngredientBattery::isLocked).orElse(false));
        ValueNotifierHelpers.setValue(this, voidOverflowValueId, battery.map(BlockEntityIngredientBattery::isVoidOverflow).orElse(false));
    }

    @Override
    public void onUpdate(int valueId, CompoundTag value) {
        super.onUpdate(valueId, value);
        if (valueId == lockedValueId) {
            battery.ifPresent(b -> b.setLocked(isLocked()));
        } else if (valueId == voidOverflowValueId) {
            battery.ifPresent(b -> b.setVoidOverflow(isVoidOverflow()));
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        battery.ifPresent(b -> ValueNotifierHelpers.setValue(this, filterErrorsValueId, b.getFilter().getErrors()));
    }

    @Override
    protected int getSizeInventory() {
        return 2;
    }

    /**
     * Slot for the filter variable, which creative batteries do not have, since they only accept the types they provide.
     */
    protected class SlotFilter extends SlotVariable {

        public SlotFilter(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack itemStack) {
            return isActive() && super.mayPlace(itemStack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            onFilterChanged();
        }

        @Override
        public boolean isActive() {
            return !isCreative();
        }
    }

}
