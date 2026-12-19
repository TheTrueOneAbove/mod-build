package com.trueoneabove.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** "Become God": the player is drawn as The God Legacy's statue, by that mod's own renderer, on a client-only copy of it. */
public final class GodBody {
    private static final Set<UUID> GODS = new HashSet<>();
    private static final Map<UUID, Entity> BODIES = new HashMap<>();
    private static final float SCALE = 0.5F; // his model is ~6.7 blocks tall: half keeps a towering but playable 3.3

    private GodBody() {}

    public static void set(UUID id, boolean on) {
        if (on) GODS.add(id);
        else { GODS.remove(id); BODIES.remove(id); }
    }

    public static boolean active(Player p) { return GODS.contains(p.getUUID()); }

    /** Called from the player render event: true when we drew God instead (the caller cancels the player). */
    public static boolean render(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        if (!GODS.contains(p.getUUID())) return false;
        Entity god = BODIES.get(p.getUUID());
        if (god == null || god.level() != p.level()) {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("god", "new_god"));
            if (type == null || !ForgeRegistries.ENTITY_TYPES.getKey(type).getNamespace().equals("god")) return false;
            god = type.create(p.level());
            if (god == null) return false;
            try { god.getClass().getMethod("stage", int.class).invoke(god, 2); } catch (ReflectiveOperationException ignored) {} // awake
            BODIES.put(p.getUUID(), god);
        }
        float yaw = p.yBodyRot;
        god.setPos(p.getX(), p.getY(), p.getZ());
        god.setYRot(yaw);
        god.yRotO = p.yBodyRotO;
        god.tickCount = p.tickCount;
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity> r = (EntityRenderer<Entity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(god);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.scale(SCALE, SCALE, SCALE);
        try {
            r.render(god, yaw, event.getPartialTick(), pose, event.getMultiBufferSource(), event.getPackedLight());
        } finally {
            pose.popPose();
        }
        return true;
    }
}
