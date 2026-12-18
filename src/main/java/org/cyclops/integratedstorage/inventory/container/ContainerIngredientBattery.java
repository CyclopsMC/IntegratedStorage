package org.cyclops.integratedstorage.inventory.container;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.helper.ValueNotifierHelpers;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.cyclops.integrateddynamics.core.inventory.container.slot.SlotVariable;
import org.cyclops.integratedstorage.RegistryEntries;
import org.cyclops.integratedstorage.api.battery.IBatteryType;
import org.cyclops.integratedstorage.block.BlockIngredientBattery;
import org.cyclops.integratedstorage.blockentity.BatteryVariables;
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
 * with a slot that absorbs battery items into the battery, and slots for its filter and priority variables.
 * @author rubensworks
 */
public class ContainerIngredientBattery extends ContainerExtended {

    public static final int ABSORB_SLOT_X = 152;
    public static final int ABSORB_SLOT_Y = 46;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 174;
    public static final int VARIABLE_SLOT_X = 152;
    public static final int PRIORITY_SLOT_Y = 104;
    public static final int FILTER_SLOT_Y = 142;

    private final BlockIngredientBattery block;
    private final Optional<BlockEntityIngredientBattery> battery;
    private final SimpleContainer absorbInventory = new SimpleContainer(1);
    private final Slot absorbSlot;
    private final Slot filterSlot;
    private final Slot prioritySlot;

    private final Supplier<Tag> variableContentSummary;
    private final Supplier<Tag> variableCapacity;
    private final int priorityValueId;
    private final int channelValueId;
    private final int lockedValueId;
    private final int voidOverflowValueId;
    private final int filterErrorsValueId;
    private final int priorityErrorsValueId;
    private final int networkPriorityValueId;
    private final Supplier<Integer> variableAbsorbResult;
    @Nullable
    private BlockEntityIngredientBattery.AbsorbResult absorbResult;
    private boolean absorbing;
    @Nullable
    private ContentSummary encodedSummary;
    private Tag encodedSummaryTag = new CompoundTag();
    @Nullable
    private Tag decodedSummaryTag;
    private ContentSummary decodedSummary = ContentSummary.EMPTY;

    public ContainerIngredientBattery(int id, Inventory playerInventory, RegistryFriendlyByteBuf packetBuffer) {
        this(id, playerInventory, (BlockIngredientBattery) BuiltInRegistries.BLOCK.get(packetBuffer.readResourceLocation()), Optional.empty());
    }

    public ContainerIngredientBattery(int id, Inventory playerInventory, BlockEntityIngredientBattery battery) {
        this(id, playerInventory, battery.getBlock(), Optional.of(battery));
    }

    protected ContainerIngredientBattery(int id, Inventory playerInventory, BlockIngredientBattery block,
                                         Optional<BlockEntityIngredientBattery> battery) {
        super(RegistryEntries.CONTAINER_BATTERY.get(), id, playerInventory);
        this.block = block;
        this.battery = battery;

        this.absorbSlot = addSlot(new SlotAbsorb(absorbInventory, ABSORB_SLOT_X, ABSORB_SLOT_Y));
        Container variables = battery.<Container>map(b -> b.getVariables().getInventory()).orElseGet(() -> new SimpleContainer(2));
        this.filterSlot = addSlot(new SlotFilter(variables, BatteryVariables.SLOT_FILTER, VARIABLE_SLOT_X, FILTER_SLOT_Y));
        this.prioritySlot = addSlot(new SlotVariable(variables, BatteryVariables.SLOT_PRIORITY, VARIABLE_SLOT_X, PRIORITY_SLOT_Y));
        addPlayerInventory(playerInventory, INVENTORY_X, INVENTORY_Y);
        if (battery.isPresent()) {
            absorbInventory.addListener(container -> absorbSlotItem());
        }

        this.variableContentSummary = registerSyncedVariable(Tag.class, this::encodeContentSummary);
        // Synced variables have no long type
        this.variableCapacity = registerSyncedVariable(Tag.class, () -> LongTag.valueOf(getStore().map(IIngredientStore::getCapacity).orElse(0L)));
        this.priorityValueId = getNextValueId();
        this.channelValueId = getNextValueId();
        this.lockedValueId = getNextValueId();
        this.voidOverflowValueId = getNextValueId();
        this.filterErrorsValueId = getNextValueId();
        this.priorityErrorsValueId = getNextValueId();
        this.networkPriorityValueId = getNextValueId();
        this.variableAbsorbResult = registerSyncedVariable(Integer.class, () -> absorbResult == null ? -1 : absorbResult.ordinal());
    }

    // Items are absorbed as soon as they are put in the slot, and stay there if they can not be absorbed
    protected void absorbSlotItem() {
        if (absorbing) {
            return;
        }
        absorbing = true;
        try {
            ItemStack itemStack = absorbInventory.getItem(0);
            BlockEntityIngredientBattery.AbsorbResult result = itemStack.isEmpty() ? null : battery.orElseThrow().absorb(itemStack);
            if (itemStack.isEmpty()) {
                absorbInventory.setItem(0, ItemStack.EMPTY);
                result = null;
            }
            absorbResult = result;
        } finally {
            absorbing = false;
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

    public BlockIngredientBattery getBlock() {
        return block;
    }

    public IBatteryType<?, ?> getBatteryType() {
        return block.getBatteryType();
    }

    public boolean isCreative() {
        return block.isCreative();
    }

    public Slot getAbsorbSlot() {
        return absorbSlot;
    }

    public Slot getFilterSlot() {
        return filterSlot;
    }

    public Slot getPrioritySlot() {
        return prioritySlot;
    }

    public List<MutableComponent> getFilterErrors() {
        return ValueNotifierHelpers.getValueTextComponentList(this, filterErrorsValueId);
    }

    public List<MutableComponent> getPriorityErrors() {
        return ValueNotifierHelpers.getValueTextComponentList(this, priorityErrorsValueId);
    }

    /**
     * @return The priority with which the battery is positioned in its network, which can come from its priority variable.
     */
    public int getNetworkPriority() {
        return ValueNotifierHelpers.getValueInt(this, networkPriorityValueId);
    }

    /**
     * @return Why the item in the absorb slot was not absorbed, or null if the slot is empty.
     */
    @Nullable
    public BlockEntityIngredientBattery.AbsorbResult getAbsorbResult() {
        Integer ordinal = variableAbsorbResult.get();
        BlockEntityIngredientBattery.AbsorbResult[] values = BlockEntityIngredientBattery.AbsorbResult.values();
        return ordinal == null || ordinal < 0 || ordinal >= values.length ? null : values[ordinal];
    }

    public long getUsed() {
        return getContentSummary().used();
    }

    public long getCapacity() {
        return getLong(variableCapacity);
    }

    protected static long getLong(Supplier<Tag> variable) {
        return variable.get() instanceof NumericTag tag ? tag.getAsLong() : 0;
    }

    public int getTypeCount() {
        return getContentSummary().typeCount();
    }

    public int getPriorityValueId() {
        return priorityValueId;
    }

    public int getChannelValueId() {
        return channelValueId;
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

    public int getPriority() {
        return ValueNotifierHelpers.getValueInt(this, priorityValueId);
    }

    public int getChannel() {
        return ValueNotifierHelpers.getValueInt(this, channelValueId);
    }

    @Override
    protected void initializeValues() {
        ValueNotifierHelpers.setValue(this, priorityValueId, battery.map(BlockEntityIngredientBattery::getPriority).orElse(BlockEntityIngredientBattery.DEFAULT_PRIORITY));
        ValueNotifierHelpers.setValue(this, channelValueId, battery.map(BlockEntityIngredientBattery::getChannel).orElse(BlockEntityIngredientBattery.DEFAULT_CHANNEL));
        ValueNotifierHelpers.setValue(this, lockedValueId, battery.map(BlockEntityIngredientBattery::isLocked).orElse(false));
        ValueNotifierHelpers.setValue(this, voidOverflowValueId, battery.map(BlockEntityIngredientBattery::isVoidOverflow).orElse(false));
    }

    @Override
    public void onUpdate(int valueId, CompoundTag value) {
        super.onUpdate(valueId, value);
        if (valueId == priorityValueId || valueId == channelValueId) {
            battery.ifPresent(b -> b.setPriorityAndChannel(getPriority(), getChannel()));
        } else if (valueId == lockedValueId) {
            battery.ifPresent(b -> b.setLocked(isLocked()));
        } else if (valueId == voidOverflowValueId) {
            battery.ifPresent(b -> b.setVoidOverflow(isVoidOverflow()));
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        battery.ifPresent(b -> {
            BatteryVariables variables = b.getVariables();
            ValueNotifierHelpers.setValue(this, filterErrorsValueId, variables.getFilterErrors());
            ValueNotifierHelpers.setValue(this, priorityErrorsValueId, variables.getPriorityErrors());
            ValueNotifierHelpers.setValue(this, networkPriorityValueId, b.getNetworkPriority());
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return battery.map(b -> Container.stillValidBlockEntity(b, player)).orElse(true);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (battery.isPresent()) {
            clearContainer(player, absorbInventory);
        }
    }

    @Override
    protected int getSizeInventory() {
        return 3;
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
        public boolean isActive() {
            return !isCreative();
        }
    }

    /**
     * Slot for battery items of the same type.
     */
    protected class SlotAbsorb extends Slot {

        public SlotAbsorb(Container container, int x, int y) {
            super(container, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack itemStack) {
            return isActive() && itemStack.getItem() instanceof ItemBlockIngredientBattery item && item.getBlock() == block;
        }

        @Override
        public boolean isActive() {
            return !isCreative();
        }
    }

}
