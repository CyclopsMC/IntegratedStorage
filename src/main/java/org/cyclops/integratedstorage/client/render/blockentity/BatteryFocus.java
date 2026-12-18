package org.cyclops.integratedstorage.client.render.blockentity;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Tracks the block that the player looks at, so that only that item battery shows its item types on a turning drum.
 * The drum appears once the player has looked at the battery for a moment, so that sweeping over a wall of batteries
 * does not make them flicker, and it changes back into the static icons when the player looks away.
 * @author rubensworks
 */
public class BatteryFocus {

    public static final int DELAY_TICKS = 8;
    public static final int MORPH_TICKS = 6;

    private static final BatteryFocus INSTANCE = new BatteryFocus();

    @Nullable
    private BlockPos pos;
    private long start;
    @Nullable
    private BlockPos leavingPos;
    private long leavingStart;
    private long leavingTime;

    BatteryFocus() {

    }

    public static BatteryFocus getInstance() {
        return INSTANCE;
    }

    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            update(null, 0);
        } else {
            update(minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null,
                    minecraft.level.getGameTime());
        }
    }

    /**
     * @param pos The block that the player looks at, or null.
     * @param time The game time.
     */
    public void update(@Nullable BlockPos pos, long time) {
        if (Objects.equals(pos, this.pos)) {
            return;
        }
        if (this.pos != null) {
            leavingPos = this.pos;
            leavingStart = start;
            leavingTime = time;
        }
        this.pos = pos == null ? null : pos.immutable();
        this.start = time;
    }

    /**
     * @param pos A block.
     * @param time The game time.
     * @param partialTicks The fraction of the current tick.
     * @return How far the static icons of the block have changed into the drum, from 0 to 1.
     */
    public float getMorph(BlockPos pos, long time, float partialTicks) {
        if (pos.equals(this.pos)) {
            return getMorph(time - start + partialTicks);
        }
        if (pos.equals(leavingPos)) {
            return Math.max(0, getMorph(leavingTime - leavingStart) - (time - leavingTime + partialTicks) / MORPH_TICKS);
        }
        return 0;
    }

    /**
     * @param pos A block.
     * @param time The game time.
     * @param partialTicks The fraction of the current tick.
     * @return The ticks since the drum of the block started turning, which stops when the player looks away.
     */
    public float getDrumTime(BlockPos pos, long time, float partialTicks) {
        float elapsed = pos.equals(this.pos) ? time - start + partialTicks : pos.equals(leavingPos) ? leavingTime - leavingStart : 0;
        return Math.max(0, elapsed - DELAY_TICKS - MORPH_TICKS);
    }

    private static float getMorph(float elapsed) {
        return Mth.clamp((elapsed - DELAY_TICKS) / MORPH_TICKS, 0, 1);
    }

}
