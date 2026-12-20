package org.cyclops.integratedstorage.core.persist;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

import javax.annotation.Nullable;

/**
 * The registry information of a store.
 * @param component The name of the ingredient component.
 * @param capacity The capacity.
 * @param owner The current owner.
 * @author rubensworks
 */
public record StoreMeta(Identifier component, long capacity, StoreOwner owner) {

    public static final String KEY_COMPONENT = "Component";
    public static final String KEY_CAPACITY = "Capacity";
    public static final String KEY_OWNER = "Owner";

    public StoreMeta withOwner(StoreOwner owner) {
        return new StoreMeta(component, capacity, owner);
    }

    public StoreMeta withCapacity(long capacity) {
        return new StoreMeta(component, capacity, owner);
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY_COMPONENT, component.toString());
        tag.putLong(KEY_CAPACITY, capacity);
        tag.put(KEY_OWNER, owner.serialize());
        return tag;
    }

    /**
     * @param tag A serialized meta.
     * @return The meta, or null if the tag is invalid.
     */
    @Nullable
    public static StoreMeta deserialize(CompoundTag tag) {
        String componentName = tag.getStringOr(KEY_COMPONENT, "");
        Identifier component = Identifier.tryParse(componentName);
        if (component == null || componentName.isEmpty()) {
            return null;
        }
        return new StoreMeta(component, tag.getLongOr(KEY_CAPACITY, 0), StoreOwner.deserialize(tag.getCompoundOrEmpty(KEY_OWNER)));
    }

}
