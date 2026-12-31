package dev.svvagga.webhub.sync;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** One timeline per face. Only the server advances the reference clock. */
public final class Playback {
    private double seconds = -1;
    private long anchor;
    private long savedTick = -1;
    // A chunk can be saved well before it unloads. Count only running world ticks
    // since that snapshot, not offline time or the time since a JVM started.
    public void resume(long worldTick) {
        if (savedTick >= 0 && seconds >= 0 && !paused)
            set(seconds + Math.max(0,worldTick-savedTick)/20.0,false);
        savedTick=-1;
    }
    boolean paused, expanded;
    long revision;
    long lastChange, lastResync;
    public void reset() { seconds = -1; expanded=false; revision++; lastChange = 0; savedTick = -1; }
    public double position() {
        return seconds < 0 || paused ? seconds : seconds + (System.nanoTime() - anchor) * 1e-9;
    }
    void set(double at, boolean stopped) {
        seconds = at;
        paused = stopped;
        anchor = System.nanoTime();
    }
    public void load(ValueInput input) {
        expanded=input.getBooleanOr("PlaybackExpanded",false);
        savedTick=input.getLongOr("PlaybackWorldTick",-1L);
        double at = input.getDoubleOr("PlaybackTime", -1);
        set(Double.isFinite(at) ? at : -1, input.getBooleanOr("PlaybackPaused", true));
    }
    public void save(ValueOutput out) {
        if (seconds >= 0) {
            out.putBoolean("PlaybackExpanded",expanded);
            out.putDouble("PlaybackTime", position());
            out.putBoolean("PlaybackPaused", paused);
        }
    }
}
