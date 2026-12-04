package com.trueoneabove;

import net.minecraft.server.level.TicketType;

/** The mod's chunk ticket types. Registered at startup (the registry freezes before any world loads). */
public final class Tickets {
    private Tickets() {}

    public static final TicketType ARRIVAL = Compat.ticket("arrival", 400);
    public static final TicketType MONOLITH = Compat.ticket("monolith", 400);
    public static final TicketType CRATER = Compat.ticket("crater", Crater.MAX_AGE);
    public static final TicketType WILL = Compat.ticket("will", 400);

    static void init() {}
}
