package com.trueoneabove;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** The mod's own saved data on a player: one part kept only while alive, one kept through death. */
public final class PlayerData {
    private PlayerData() {}

    private static final AttachmentType<CompoundTag> DATA = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "data"), b -> b.persistent(CompoundTag.CODEC).initializer(CompoundTag::new));
    private static final AttachmentType<CompoundTag> KEPT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(TrueOneAboveMod.MODID, "kept"), b -> b.persistent(CompoundTag.CODEC).copyOnDeath().initializer(CompoundTag::new));

    public static void init() {}

    /** Saved with the player, reset on death. Changes to the returned tag are saved. */
    public static CompoundTag get(Player p) { return p.getAttachedOrCreate(DATA); }

    /** Saved with the player and kept through death. */
    public static CompoundTag kept(Player p) { return p.getAttachedOrCreate(KEPT).copy(); }

    public static void setKept(Player p, CompoundTag tag) { p.setAttached(KEPT, tag); }
}
