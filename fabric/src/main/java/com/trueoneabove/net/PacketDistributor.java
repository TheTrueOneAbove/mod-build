package com.trueoneabove.net;

import com.trueoneabove.TrueOneAboveMod;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Who a message goes to (kept close to Forge's API, so the senders read the same as before). */
public final class PacketDistributor<T> {
    public interface Target { Collection<ServerPlayer> players(); }

    private final java.util.function.Function<T, Target> make;

    private PacketDistributor(java.util.function.Function<T, Target> make) { this.make = make; }

    public Target with(Supplier<T> s) { return make.apply(s.get()); }

    public Target noArg() { return make.apply(null); }

    public record TargetPoint(double x, double y, double z, double r2, ResourceKey<Level> dim) {
    }

    public static final PacketDistributor<Void> ALL = new PacketDistributor<>(v -> () -> {
        MinecraftServer s = TrueOneAboveMod.server();
        return s == null ? List.of() : PlayerLookup.all(s);
    });

    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(p -> () -> List.of(p));

    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>(t -> () -> {
        MinecraftServer s = TrueOneAboveMod.server();
        ServerLevel level = s == null ? null : s.getLevel(t.dim());
        return level == null ? List.of() : PlayerLookup.around(level, new Vec3(t.x(), t.y(), t.z()), t.r2());
    });

    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>(e -> () -> {
        java.util.LinkedHashSet<ServerPlayer> out = new java.util.LinkedHashSet<>(PlayerLookup.tracking(e));
        if (e instanceof ServerPlayer sp) out.add(sp);
        return out;
    });

    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<Entity>(e -> () -> PlayerLookup.tracking(e));
}
