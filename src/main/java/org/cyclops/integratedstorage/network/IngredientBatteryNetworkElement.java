package org.cyclops.integratedstorage.network;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.cyclopscore.helper.IModHelpers;
import org.cyclops.integrateddynamics.api.network.IEventListenableNetworkElement;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.INetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonNetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.ConsumingNetworkElementBase;
import org.cyclops.integratedstorage.GeneralConfig;
import org.cyclops.integratedstorage.blockentity.BlockEntityIngredientBattery;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Adds the storage of a battery as a position to the ingredient network of the battery's component.
 * @author rubensworks
 */
public class IngredientBatteryNetworkElement extends ConsumingNetworkElementBase implements IPositionedAddonNetworkElement,
        IEventListenableNetworkElement<BlockEntityIngredientBattery> {

    private final DimPos pos;
    private final IngredientComponent<?, ?> component;
    private int priority;
    private int channel;

    public IngredientBatteryNetworkElement(DimPos pos, IngredientComponent<?, ?> component, int priority, int channel) {
        this.pos = pos;
        this.component = component;
        this.priority = priority;
        this.channel = channel;
    }

    protected PartPos getPartPos() {
        return PartPos.of(pos, null);
    }

    protected Optional<? extends IPositionedAddonsNetworkIngredients<?, ?>> getIngredientNetwork(INetwork network) {
        return NetworkHelpers.getIngredientNetwork(Optional.of(network), component);
    }

    @Override
    public int getUpdateInterval() {
        return 0;
    }

    // Batteries are only ticked when they use energy, so they cost nothing by default
    @Override
    public boolean isUpdate() {
        return org.cyclops.integrateddynamics.GeneralConfig.energyConsumptionMultiplier > 0 && getConsumptionRate() > 0;
    }

    @Override
    public int getConsumptionRate() {
        return GeneralConfig.batteryBaseConsumption;
    }

    @Override
    public void update(INetwork network) {

    }

    @Override
    public void beforeNetworkKill(INetwork network, @Nullable BlockState blockState, @Nullable BlockEntity blockEntity) {

    }

    @Override
    public void afterNetworkAlive(INetwork network) {

    }

    @Override
    public void addDrops(BlockState blockState, BlockEntity blockEntity, List<ItemStack> itemStacks, boolean dropMainElement, boolean saveState) {

    }

    protected boolean addPosition(IPositionedAddonsNetworkIngredients<?, ?> ingredientNetwork) {
        PartPos partPos = getPartPos();
        boolean added = ingredientNetwork.addPosition(partPos, getPriority(), getChannel());
        ingredientNetwork.scheduleObservationForced(getChannel(), partPos);
        return added;
    }

    protected void removePosition(IPositionedAddonsNetworkIngredients<?, ?> ingredientNetwork) {
        PartPos partPos = getPartPos();
        ingredientNetwork.scheduleObservationForced(getChannel(), partPos);
        ingredientNetwork.removePosition(partPos);
    }

    @Override
    public boolean onNetworkAddition(INetwork network) {
        // Without a network for this component (no mod provides one), the battery only joins as a plain element.
        return getIngredientNetwork(network).map(this::addPosition).orElse(true);
    }

    @Override
    public void onNetworkRemoval(INetwork network, BlockState blockState, BlockEntity blockEntity) {
        getIngredientNetwork(network).ifPresent(this::removePosition);
    }

    @Override
    public boolean isPositionedIn(IPositionedAddonsNetwork network) {
        return network.hasPosition(getPartPos());
    }

    @Override
    public void onPreRemoved(INetwork network) {

    }

    @Override
    public void onNeighborBlockChange(@Nullable INetwork network, BlockGetter level, @Nullable Direction side) {

    }

    @Override
    public void setPriorityAndChannel(INetwork network, int priority, int channel) {
        // The ingredient network only reads the priority and channel of a position when it is added
        Optional<? extends IPositionedAddonsNetworkIngredients<?, ?>> ingredientNetwork = getIngredientNetwork(network);
        ingredientNetwork.ifPresent(this::removePosition);
        this.priority = priority;
        this.channel = channel;
        ingredientNetwork.ifPresent(this::addPosition);
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public int getChannel() {
        return channel;
    }

    @Override
    public boolean canRevalidate(INetwork network) {
        return canRevalidatePositioned(network, pos);
    }

    @Override
    public void revalidate(INetwork network) {
        super.revalidate(network);
        revalidatePositioned(network, pos);
    }

    // The battery listens to changes of the variables in the network, for its own variables
    @Override
    public Optional<BlockEntityIngredientBattery> getNetworkEventListener() {
        Level level = pos.getLevel(true);
        return level == null ? Optional.empty() : IModHelpers.get().getBlockEntityHelpers().get(level, pos.getBlockPos(), BlockEntityIngredientBattery.class);
    }

    @Override
    public boolean isLoaded() {
        return INetworkElement.shouldTick(pos);
    }

    @Override
    public int compareTo(INetworkElement o) {
        if (o instanceof IngredientBatteryNetworkElement other) {
            return pos.compareTo(other.pos);
        }
        return getClass().getCanonicalName().compareTo(o.getClass().getCanonicalName());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof IngredientBatteryNetworkElement other && pos.equals(other.pos);
    }

    @Override
    public int hashCode() {
        return pos.hashCode();
    }

}
