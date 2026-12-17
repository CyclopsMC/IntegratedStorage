package org.cyclops.integratedstorage.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import org.cyclops.commoncapabilities.api.ingredient.IngredientComponent;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.INetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonNetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetwork;
import org.cyclops.integrateddynamics.api.network.IPositionedAddonsNetworkIngredients;
import org.cyclops.integrateddynamics.api.part.PartPos;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.network.NetworkElementBase;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Adds the storage of a battery as a position to the ingredient network of the battery's component.
 * @author rubensworks
 */
public class IngredientBatteryNetworkElement extends NetworkElementBase implements IPositionedAddonNetworkElement {

    private final DimPos pos;
    private final IngredientComponent<?, ?> component;

    public IngredientBatteryNetworkElement(DimPos pos, IngredientComponent<?, ?> component) {
        this.pos = pos;
        this.component = component;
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

    @Override
    public boolean isUpdate() {
        return false;
    }

    @Override
    public void update(INetwork network) {

    }

    @Override
    public void beforeNetworkKill(INetwork network) {

    }

    @Override
    public void afterNetworkAlive(INetwork network) {

    }

    @Override
    public void addDrops(List<ItemStack> itemStacks, boolean dropMainElement, boolean saveState) {

    }

    @Override
    public boolean onNetworkAddition(INetwork network) {
        PartPos partPos = getPartPos();
        // Without a network for this component (no mod provides one), the battery only joins as a plain element.
        return getIngredientNetwork(network)
                .map(ingredientNetwork -> {
                    boolean added = ingredientNetwork.addPosition(partPos, getPriority(), getChannel());
                    ingredientNetwork.scheduleObservationForced(getChannel(), partPos);
                    return added;
                })
                .orElse(true);
    }

    @Override
    public void onNetworkRemoval(INetwork network) {
        PartPos partPos = getPartPos();
        getIngredientNetwork(network).ifPresent(ingredientNetwork -> {
            ingredientNetwork.scheduleObservationForced(getChannel(), partPos);
            ingredientNetwork.removePosition(partPos);
        });
    }

    @Override
    public boolean isPositionedIn(IPositionedAddonsNetwork network) {
        return network.hasPosition(getPartPos());
    }

    @Override
    public void onPreRemoved(INetwork network) {

    }

    @Override
    public void onNeighborBlockChange(@Nullable INetwork network, BlockGetter level, Block neighbourBlock, BlockPos neighbourBlockPos) {

    }

    @Override
    public void setPriorityAndChannel(INetwork network, int priority, int channel) {

    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public int getChannel() {
        return IPositionedAddonsNetwork.DEFAULT_CHANNEL;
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
