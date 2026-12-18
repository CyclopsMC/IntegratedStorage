package org.cyclops.integratedstorage.client.render.blockentity;

import com.google.common.collect.Maps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;

/**
 * Tracks how much the player focuses on each block, which smoothly rises while the player looks at it,
 * and smoothly falls again when the player looks away.
 * It only starts rising after a moment, so that sweeping over a wall of blocks does not make them all react.
 * Times are game times with partial ticks, which are updated every frame, so that changes never jump.
 * @author rubensworks
 */
public class BatteryFocus {

    public static final int DELAY_TICKS = 6;
    public static final int FADE_TICKS = 10;

    private static final BatteryFocus INSTANCE = new BatteryFocus();

    @Nullable
    private BlockPos pos;
    private double start;
    // The focus when the player started looking at the block, which only waits for the delay when it is zero
    private float startFocus;
    private final Map<BlockPos, Fade> fades = Maps.newHashMap();

    BatteryFocus() {

    }

    public static BatteryFocus getInstance() {
        return INSTANCE;
    }

    public void onRenderFrame(RenderFrameEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            pos = null;
            fades.clear();
        } else {
            // The same time as block entity renderers get
            update(minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null,
                    minecraft.level.getGameTime() + (double) event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /**
     * @param pos The block that the player looks at, or null.
     * @param time The game time, with partial ticks.
     */
    public void update(@Nullable BlockPos pos, double time) {
        fades.values().removeIf(fade -> fade.getFocus(time) <= 0);
        if (Objects.equals(pos, this.pos)) {
            return;
        }
        if (this.pos != null) {
            float focus = getFocus(this.pos, time);
            if (focus > 0) {
                fades.put(this.pos, new Fade(focus, time));
            }
        }
        this.pos = pos == null ? null : pos.immutable();
        this.start = time;
        Fade fade = pos == null ? null : fades.remove(pos);
        this.startFocus = fade == null ? 0 : fade.getFocus(time);
    }

    /**
     * @param pos A block.
     * @param time The game time, with partial ticks.
     * @return How much the player focuses on the block, from 0 to 1.
     */
    public float getFocus(BlockPos pos, double time) {
        if (pos.equals(this.pos)) {
            float elapsed = (float) (time - start);
            return startFocus > 0 ? Math.min(1, startFocus + elapsed / FADE_TICKS) : Mth.clamp((elapsed - DELAY_TICKS) / FADE_TICKS, 0, 1);
        }
        Fade fade = fades.get(pos);
        return fade == null ? 0 : fade.getFocus(time);
    }

    /**
     * @return The number of blocks that are still fading out.
     */
    int getFadeCount() {
        return fades.size();
    }

    private record Fade(float focus, double time) {

        public float getFocus(double now) {
            return Math.max(0, focus - (float) (now - time) / FADE_TICKS);
        }

    }

}
