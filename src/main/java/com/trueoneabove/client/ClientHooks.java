package com.trueoneabove.client;

import com.trueoneabove.TOAConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;


import java.util.UUID;

/** Entry points for server -> client packets. Only ever loaded on the client. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void onAscend(UUID id, int duration) {
        Minecraft mc = Minecraft.getInstance();
        boolean local = mc.player != null && mc.player.getUUID().equals(id);
        if (local && ClientState.localAscension(mc) == null && ClientState.prevCamera == null) {
            ClientState.prevCamera = mc.options.getCameraType();
            if (TOAConfig.CINEMATIC_CAMERA.get()) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
        }
        ClientState.startAscension(id, duration);
        if (local) {
            ClientState.flash(0.9f, 1f, 1f, 1f);
            ClientState.addShake(0.4f);
        }
    }

    public static void onEmpower(UUID id, int kind, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean local = mc.player.getUUID().equals(id);
        if (ticks <= 0) {
            com.trueoneabove.Powers.REMOTE.remove(id);
            ClientState.AURA_KIND.remove(id);
            return;
        }
        com.trueoneabove.Powers.REMOTE.put(id, System.currentTimeMillis() + ticks * 50L);
        if (kind >= 0 || !ClientState.AURA_KIND.containsKey(id)) ClientState.AURA_KIND.put(id, kind);
        if (kind < 0) return;
        ClientState.startEmpower(id, kind);
        if (local) {
            net.minecraft.world.item.Item item = kind == 0 ? com.trueoneabove.ModContent.FLARIAL.get() : com.trueoneabove.ModContent.ATLAS.get();
            mc.gameRenderer.displayItemActivation(new net.minecraft.world.item.ItemStack(item));
            ClientState.addShake(0.9f);
            ClientState.fovKick += 14f;
            if (kind == 0) ClientState.flash(0.8f, 1f, 0.62f, 0.3f); else ClientState.flash(0.8f, 0.45f, 0.85f, 1f);
            com.trueoneabove.TrueOneAboveMod.PACKET_HANDLER.sendToServer(
                    new com.trueoneabove.Packets.SetDestination(effectiveDestination()));
        }
    }

    /** What rifts should lead to: JayRSky if that tab's switch is on, otherwise the Config tab's choice. */
    public static String effectiveDestination() {
        return TOAConfig.RIFT_TO_JAYRSKY.get() ? com.trueoneabove.ModContent.JAYRSKY_ID.toString() : TOAConfig.DESTINATION.get();
    }

    public static void onDomain(UUID caster, double x, double y, double z, int duration) {
        if (Minecraft.getInstance().level == null) return;
        ClientState.startDomain(caster, x, y, z, duration);
    }

    public static void onCut(com.trueoneabove.Packets.Cut m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ClientState.CUTS.add(new ClientState.Cut(m, ClientState.tick));
        if (ClientState.CUTS.size() > 4) ClientState.CUTS.remove(0);
        // no screen effects at all: the cut is drawn only in the world (see Fx.drawCut); the caster's own
        // sword just follows through along the slash
        if (mc.player.getUUID().equals(m.owner)) {
            ClientState.cutSwingStart = ClientState.tick;
            var cam = mc.gameRenderer.getMainCamera();
            org.joml.Vector3f left = cam.getLeftVector();
            ClientState.cutSwingSide = (m.ax * left.x() + m.ay * left.y() + m.az * left.z()) > 0f ? -1f : 1f;
        }
    }

    public static void onWillMenu(boolean full, java.util.List<String> dims) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(new WillScreen(full, dims));
    }

    public static void onWhiteHole(UUID owner, double x, double y, double z, boolean lesser, boolean active) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (active) {
            ClientState.WHITE_HOLES.put(owner, new ClientState.WhiteHole(x, y, z, ClientState.tick, lesser));
            double dist = mc.player.position().distanceTo(new Vec3(x, y, z));
            float near = Mth.clamp(1f - (float) (dist / 40.0), 0f, 1f);
            ClientState.addShake(0.6f * near);
            ClientState.flash(0.7f * near, 1f, 1f, 0.95f);
            ClientState.fovKick += 10f * near;
        } else {
            ClientState.WhiteHole wh = ClientState.WHITE_HOLES.get(owner);
            if (wh != null && wh.end < 0) wh.end = ClientState.tick;
        }
    }

    public static void onWillChunk(int cx, int cz, int state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long key = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
        ClientState.WillChunk wc = ClientState.WILL_CHUNKS.get(key);
        if (wc == null) {
            wc = new ClientState.WillChunk(cx, cz, ClientState.tick);
            ClientState.WILL_CHUNKS.put(key, wc);
        }
        if (state == 1) {
            wc.done = ClientState.tick;
            if (mc.player.chunkPosition().x == cx && mc.player.chunkPosition().z == cz) {
                ClientState.addShake(0.5f);
                ClientState.flash(0.45f, 1f, 1f, 1f);
            }
        }
    }

    public static void onDebris(com.trueoneabove.Packets.Debris m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.player.position().distanceToSqr(m.x, m.y, m.z) > 256.0 * 256.0) return;
        RandomSource r = mc.level.random;
        int cap = ClientState.debrisCap();
        for (int i = 0; i < m.pos.length; i++) {
            var st = net.minecraft.world.level.block.Block.stateById(m.state[i]);
            if (st.isAir()) continue;
            long p = m.pos[i];
            var d = new ClientState.Debris(
                    net.minecraft.core.BlockPos.getX(p) + 0.5, net.minecraft.core.BlockPos.getY(p) + 0.5, net.minecraft.core.BlockPos.getZ(p) + 0.5,
                    m.x, m.y, m.z, m.captureR, st, r.nextFloat() * 2f - 1f, r.nextFloat() * 2f - 1f);
            if (m.captureR < 0f) {
                // blown out of a crater: thrown up and outwards
                double ox = d.x - m.x, oz = d.z - m.z, ol = Math.sqrt(ox * ox + oz * oz) + 1.0E-3;
                double sp = 0.25 + r.nextDouble() * 0.55;
                d.vx = ox / ol * sp; d.vz = oz / ol * sp; d.vy = 0.5 + r.nextDouble() * 0.8;
            }
            ClientState.DEBRIS.add(d);
        }
        // oldest first out when there are too many
        int over = ClientState.DEBRIS.size() - cap;
        if (over > 0) ClientState.DEBRIS.subList(0, over).clear();
    }

    public static void onSpaghetti(int entityId, double x, double y, double z, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ClientState.SPAG.put(entityId, new ClientState.Spag(x, y, z, ClientState.tick, ticks));
        if (mc.player.getId() == entityId) {
            ClientState.addShake(0.8f);
            ClientState.flash(0.35f, 0.55f, 0.15f, 0.95f);
        }
    }

    public static void onRealityBreak(double x, double y, double z, UUID puncher, int size, float scale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean lesser = size == 1, giant = size == 2;
        ClientState.Hole hole = ClientState.addHole(x, y, z, puncher, size, scale);
        if (giant) {
            // the cut that made it arrived just before: lay the hole's disc in the same plane
            for (int i = ClientState.CUTS.size() - 1; i >= 0; i--) {
                ClientState.Cut ct = ClientState.CUTS.get(i);
                if (puncher.equals(ct.owner)) {
                    hole.cutAxes = new float[]{ct.fx, ct.fy, ct.fz, ct.ax, ct.ay, ct.az};
                    break;
                }
            }
        }

        double dist = mc.player.position().distanceTo(new Vec3(x, y, z));
        if (giant) {
            // the slash's black hole: a low rumble you feel, no flash or impact frame
            ClientState.addShake(0.8f * Mth.clamp(1f - (float) (dist / 96.0), 0f, 1f));
        } else {
            float near = Mth.clamp(1f - (float) (dist / 48.0), 0f, 1f) * (lesser ? 0.55f : 1f);
            ClientState.addShake(1.5f * near);
            ClientState.fovKick += 22f * near;
            ClientState.flash(1.0f * near, 1f, 1f, 1f);
            if (dist < 32) {
                ClientState.impactStart = ClientState.tick;
            }
        }

        double density = TOAConfig.PARTICLES.get() * ClientState.particleScale();
        RandomSource rnd = mc.level.random;
        int burst = (int) (36 * density);
        for (int i = 0; i < burst; i++) {
            double ax = rnd.nextGaussian(), ay = rnd.nextGaussian(), az = rnd.nextGaussian();
            double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
            double sp = 0.35 + rnd.nextDouble() * 0.5;
            mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, ax / len * sp, ay / len * sp, az / len * sp);
        }
        if (density > 0) {
            mc.level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
        }
    }
}
