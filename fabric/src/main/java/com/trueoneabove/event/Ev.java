package com.trueoneabove.event;

/** Base of the mod's own event objects (stand-ins for the Forge events the handlers were written against). */
public abstract class Ev {
    private boolean canceled;
    public void setCanceled(boolean c) { canceled = c; }
    public boolean isCanceled() { return canceled; }
}
