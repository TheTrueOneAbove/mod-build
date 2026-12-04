package com.trueoneabove;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** Small helpers for game APIs that changed shape between 1.20.1 and 26.2. */
public final class Compat {
    private Compat() {}

    /** A chunk ticket type that loads (and ticks) chunks and expires after {@code timeout} ticks (0 = never). */
    public static TicketType ticket(String name, long timeout) {
        return Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name),
                new TicketType(timeout, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));
    }

    /** Saved data kept as a plain compound tag, read and written by the old load / save code. */
    public static <T extends net.minecraft.world.level.saveddata.SavedData> net.minecraft.world.level.saveddata.SavedDataType<T> savedData(
            String name, java.util.function.Supplier<T> make, java.util.function.Function<net.minecraft.nbt.CompoundTag, T> load,
            java.util.function.BiFunction<T, net.minecraft.nbt.CompoundTag, net.minecraft.nbt.CompoundTag> save) {
        return new net.minecraft.world.level.saveddata.SavedDataType<>(Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, name), make,
                net.minecraft.nbt.CompoundTag.CODEC.xmap(load, d -> save.apply(d, new net.minecraft.nbt.CompoundTag())),
                net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    }

    public static net.minecraft.nbt.Tag uuidTag(java.util.UUID id) {
        return new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(id));
    }

    public static java.util.UUID uuid(net.minecraft.nbt.Tag t) {
        return net.minecraft.core.UUIDUtil.uuidFromIntArray(((net.minecraft.nbt.IntArrayTag) t).getAsIntArray());
    }

    /** The world spawn of a level. */
    public static BlockPos sharedSpawn(ServerLevel level) { return level.getRespawnData().pos(); }

    /** Sends an entity to another level, keeping its rotation. Returns the entity there, or null. */
    public static Entity teleport(Entity e, ServerLevel dest, Vec3 pos) {
        return e.teleport(new TeleportTransition(dest, pos, Vec3.ZERO, e.getYRot(), e.getXRot(), TeleportTransition.DO_NOTHING));
    }
}
