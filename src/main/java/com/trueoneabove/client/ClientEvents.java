package com.trueoneabove.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trueoneabove.Packets;
import com.trueoneabove.TOAConfig;
import com.trueoneabove.TrueOneAboveMod;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class ClientEvents {
    public static final String CATEGORY = "key.categories.trueoneabove";

    public static final KeyMapping PUNCH_KEY = new KeyMapping(
            "key.trueoneabove.reality_punch", GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY);
    public static final KeyMapping GATE_KEY = new KeyMapping(
            "key.trueoneabove.gate", GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    public static final KeyMapping JAYRSKY_KEY = new KeyMapping(
            "key.trueoneabove.jayrsky", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    private static final java.util.function.Supplier<net.minecraft.world.entity.EntityType<?>> BOSS_TYPE = com.google.common.base.Suppliers.memoize(
            () -> net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("illusioner", "illusioner")));
    public static boolean illusionerLoaded() { return net.minecraftforge.fml.ModList.get().isLoaded("illusioner"); }

    private static final String FLARIAL = "com.fqkeh.illusioner.boss.illusioner.IllusionerEntity";

    /** The puppet Flarial a player is wearing ("Become Flarial"): an invisible player with his boss standing in them. */
    /** Who asked for Flarial as a Stand (he floats behind you; you stay visible). A UUID: changing dimension makes a new player object. */
    public static java.util.UUID standFor;

    public static boolean standMode() {
        var me = Minecraft.getInstance().player;
        return standFor != null && me != null && standFor.equals(me.getUUID());
    }

    public static net.minecraft.world.entity.Entity flarialOf(net.minecraft.world.entity.player.Player p) {
        boolean stand = p.getUUID().equals(standFor) && standMode();
        if ((!stand && !p.isInvisible()) || !illusionerLoaded()) return null;
        for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(stand ? 6.0D : 1.5D)))
            if (e.getClass().getName().equals(FLARIAL)) return e;
        return null;
    }

    /** Rise profile of "Let there be light" (client ticks). */
    private static final int RISE_START = 20;
    private static final int RISE_TICKS = 150;
    private static final double RISE_HEIGHT = 34.0D;

    private static ResourceLocation whiteTexture = null;

    public static ResourceLocation getWhiteTexture() {
        if (whiteTexture == null) {
            NativeImage img = new NativeImage(64, 64, false);
            img.fillRect(0, 0, 64, 64, 0xFFFFFFFF);
            ResourceLocation id = new ResourceLocation(TrueOneAboveMod.MODID, "white_skin");
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            whiteTexture = id;
        }
        return whiteTexture;
    }

    private static int argb(float a, float r, float g, float b) {
        int ia = Mth.clamp((int) (a * 255f), 0, 255);
        int ir = Mth.clamp((int) (r * 255f), 0, 255);
        int ig = Mth.clamp((int) (g * 255f), 0, 255);
        int ib = Mth.clamp((int) (b * 255f), 0, 255);
        return (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }

    /** Draws every player's already-posed model again in full-bright white (the "TheTrueOneAbove" look). */
    public static class WhiteLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public WhiteLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (player.isInvisible() || !TrueOneAboveMod.isTheOne(player)) return;
            getParentModel().renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(getWhiteTexture())),
                    Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void clientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
            GateModel.warm();
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(PUNCH_KEY);
            event.register(GATE_KEY);
            event.register(JAYRSKY_KEY);
        }

        /** Always-on pack: black, JayRSky-named Illusioner and our boss music over theirs. Only reskins, ships none of their files. */
        @SubscribeEvent
        public static void addPacks(net.minecraftforge.event.AddPackFindersEvent event) {
            if (event.getPackType() != net.minecraft.server.packs.PackType.CLIENT_RESOURCES) return;
            java.nio.file.Path path = net.minecraftforge.fml.ModList.get().getModFileById(TrueOneAboveMod.MODID)
                    .getFile().findResource("resourcepacks/jayrsky_illusioner");
            net.minecraft.server.packs.repository.Pack pack = net.minecraft.server.packs.repository.Pack.readMetaAndCreate(
                    "trueoneabove:jayrsky_illusioner", net.minecraft.network.chat.Component.literal("Flarial boss"), true,
                    id -> new net.minecraft.server.packs.PathPackResources(id, path, true),
                    net.minecraft.server.packs.PackType.CLIENT_RESOURCES, net.minecraft.server.packs.repository.Pack.Position.TOP,
                    net.minecraft.server.packs.repository.PackSource.BUILT_IN);
            if (pack != null) event.addRepositorySource(c -> c.accept(pack));
            // JoJo bean skin: added after the Flarial pack so it wins; checked on every repository reload, so the menu toggle applies live
            java.nio.file.Path jojo = net.minecraftforge.fml.ModList.get().getModFileById(TrueOneAboveMod.MODID)
                    .getFile().findResource("resourcepacks/jojo_bean");
            net.minecraft.server.packs.repository.Pack jojoPack = net.minecraft.server.packs.repository.Pack.readMetaAndCreate(
                    "trueoneabove:jojo_bean", net.minecraft.network.chat.Component.literal("JoJo bean boss"), true,
                    id -> new net.minecraft.server.packs.PathPackResources(id, jojo, true),
                    net.minecraft.server.packs.PackType.CLIENT_RESOURCES, net.minecraft.server.packs.repository.Pack.Position.TOP,
                    net.minecraft.server.packs.repository.PackSource.BUILT_IN);
            if (jojoPack != null) event.addRepositorySource(c -> {
                boolean on;
                try { on = com.trueoneabove.TOAConfig.JOJO_SKIN.get(); } catch (IllegalStateException notLoaded) { on = false; }
                if (on) c.accept(jojoPack);
            });
        }

        @SubscribeEvent
        public static void registerDimensionEffects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(com.trueoneabove.ModContent.JAYRSKY_ID, new JayRSkyEffects());
        }

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new WhiteLayer(renderer));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = TrueOneAboveMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static class ForgeBusEvents {

        // ------------------------------------------------------------ input

        /**
         * While your Gate of Babylon is open, the mouse buttons don't use, place or break anything; while it waits,
         * right-click unleashes it.
         */
        @SubscribeEvent
        public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
            if (!GateClient.localActive()) return;
            // a tap (attack on most touch controls) or a right-click: either unleashes a waiting Gate
            if (event.isUseItem() || event.isAttack()) GateClient.command();
            event.setSwingHand(false);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onKey(InputEvent.Key event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            // Alt: hold it to open the Gate of Babylon (see GateClient.holdAlt); a tap releases a waiting Gate
            while (GATE_KEY.consumeClick()) GateClient.onAlt(mc);
            while (JAYRSKY_KEY.consumeClick()) {
                if (GodBody.active(mc.player)) { mc.setScreen(new GodWheelScreen()); break; }
                if (!illusionerLoaded()) continue;
                if (flarialOf(mc.player) != null || standMode()) { mc.setScreen(new FlarialWheelScreen(JAYRSKY_KEY)); break; }
                if (TOAConfig.JAYRSKY_BOSS.get()) TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.JayRSkyBoss());
            }
            while (PUNCH_KEY.consumeClick()) {
                boolean one = TrueOneAboveMod.isTheOne(mc.player);
                if (mc.options.keyJump.isDown()) {
                    // The Will of JayRSky: Jump + Right Shift
                    if (one || com.trueoneabove.Powers.hasAuthority(mc.player)
                            || com.trueoneabove.Armor.wears(mc.player, net.minecraft.world.entity.EquipmentSlot.HEAD)) {
                        TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.WillCast());
                    }
                    continue;
                }
                // Right Shift with a Flarial / Atlas sword: cut the universe (JayRSky's answer to the reality break)
                if (com.trueoneabove.UniverseCut.bladeKind(mc.player.getMainHandItem()) >= 0
                        && com.trueoneabove.UniverseCut.canCut(mc.player)
                        && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem().getItem())
                        && !mc.player.getCooldowns().isOnCooldown(com.trueoneabove.ModContent.FLARIAL_SWORD.get())
                        && !(one && mc.player.isShiftKeyDown())) {
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.CutRequest());
                    continue;
                }
                if (!one) continue;
                if (mc.player.isShiftKeyDown() && TrueOneAboveMod.isTheOne(mc.player)) {
                    if (ClientState.domainOf(mc.player.getUUID()) == null) {
                        TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.DomainCast());
                    }
                    continue;
                }
                if (ClientState.punchCooldown <= 0) {
                    ClientState.punchCooldown = TrueOneAboveMod.isTheOne(mc.player) ? 20 : 60;
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.RealityPunch());
                }
            }
        }

        @SubscribeEvent
        public static void onMovementInput(MovementInputUpdateEvent event) {
            Minecraft mc = Minecraft.getInstance();
            // the caster's keys do nothing while their Gate of Babylon directs them
            if (ClientState.localAscension(mc) == null && !ClientState.domainLocks(mc) && !GateClient.localActive()) return;
            Input in = event.getInput();
            in.up = false; in.down = false; in.left = false; in.right = false;
            in.jumping = false; in.shiftKeyDown = false;
            in.forwardImpulse = 0f; in.leftImpulse = 0f;
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientState.clear();
            GateClient.clear();
            com.trueoneabove.compat.DistantHorizonsCompat.leaveWorld();
        }

        // ------------------------------------------------------------ per-tick logic

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            long t = System.nanoTime();
            try {
                clientTick();
            } finally {
                com.trueoneabove.Perf.CLIENT_TICK.add(com.trueoneabove.Perf.C_TICK, t);
                com.trueoneabove.Perf.CLIENT_TICK.end();
            }
        }

        /** Closes the profiler's frame (see /trueoneabove perf). */
        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.END) com.trueoneabove.Perf.CLIENT_FRAME.end();
        }

        private static int punchHeld;

        private static void clientTick() {
            Minecraft mc = Minecraft.getInstance();
            if (com.trueoneabove.compat.DistantHorizonsCompat.PRESENT) {
                com.trueoneabove.compat.DistantHorizonsCompat.tick(TOAConfig.DH_TUNING.get(), Device.phone(),
                        TOAConfig.DH_PHONE_THREADS.get(), TOAConfig.DH_PHONE_CPU.get(),
                        mc.level != null && com.trueoneabove.Wonderland.isWonderland(mc.level),
                        TOAConfig.DH_WONDERLAND_GENERATION.get(), TOAConfig.DH_YIELD.get());
            }
            if (mc.level == null || mc.player == null) {
                if (GateClient.active()) GateClient.clear();
                ClientState.destSent = false;
                if (!ClientState.ASCENSIONS.isEmpty() || !ClientState.HOLES.isEmpty()) ClientState.clear();
                return;
            }
            // stand M1: a click punches (air too); held past ~0.3s it becomes an ORA barrage
            if (mc.screen == null && mc.options.keyAttack.isDown() && standMode()) {
                punchHeld++;
                if (punchHeld == 1) TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.FlarialPunch(false));
                else if (punchHeld >= 6 && punchHeld % 2 == 0) TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.FlarialPunch(true));
            } else punchHeld = 0;
            // JayRSky glows so the black boss shows in the dark void (client-side tag only)
            if (mc.level.getGameTime() % 20 == 0 && illusionerLoaded())
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
                    if (e.getType() == BOSS_TYPE.get() && !e.hasGlowingTag()) e.setGlowingTag(true);
            if (mc.isPaused()) return;
            ClientState.tick++;
            ClientState.decay();
            GateClient.tick(mc);
            GateClient.holdAlt(mc);

            if (!ClientState.destSent && mc.getConnection() != null) {
                ClientState.destSent = true;
                if (TrueOneAboveMod.isChosen(mc.player)) {
                    TrueOneAboveMod.PACKET_HANDLER.sendToServer(new Packets.SetDestination(ClientHooks.effectiveDestination()));
                }
            }
            // dimension title cards
            var dim = mc.level.dimension();
            if (ClientState.lastDim != null && !dim.equals(ClientState.lastDim)) {
                var id = dim.location();
                if (id.equals(com.trueoneabove.ModContent.JAYRSKY_ID)) {
                    ClientState.arrivalName = "JayRSky"; ClientState.arrivalKind = 1; ClientState.arrivalStart = ClientState.tick;
                    boolean sovereign = TrueOneAboveMod.isTheOne(mc.player);
                    ClientState.arrivalSovereign = sovereign;
                    if (sovereign) {
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 0.9f));
                        ClientState.flash(0.6f, 1f, 0.9f, 0.6f);
                    } else {
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ELDER_GUARDIAN_CURSE, 0.7f, 0.8f));
                        ClientState.addShake(1.2f);
                    }
                } else if (id.equals(com.trueoneabove.ModContent.YUYOURU_ID)) {
                    ClientState.arrivalName = "YuyoUru"; ClientState.arrivalKind = 3; ClientState.arrivalStart = ClientState.tick;
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.4f));
                } else if (id.getNamespace().equals(com.trueoneabove.Wonderland.NAMESPACE)) {
                    StringBuilder nb = new StringBuilder();
                    for (String part : id.getPath().split("_")) {
                        if (part.isEmpty()) continue;
                        if (nb.length() > 0) nb.append(' ');
                        nb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                    ClientState.arrivalName = nb.toString(); ClientState.arrivalKind = 2; ClientState.arrivalStart = ClientState.tick;
                }
            }
            ClientState.lastDim = dim;
            if (ClientState.arrivalKind == 1 && !ClientState.arrivalSovereign && ClientState.tick - ClientState.arrivalStart == 50) {
                ClientState.addShake(1.1f);
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_DEACTIVATE, 0.5f, 1.0f));
            }

            // universe cuts: sparks along the fresh cut, then expire
            double cutDensity = TOAConfig.PARTICLES.get() * ClientState.particleScale();
            if (!ClientState.CUTS.isEmpty()) {
                ClientState.CUTS.removeIf(ct -> ClientState.tick - ct.start > Fx.CUT_LIFE);
                for (ClientState.Cut ct : ClientState.CUTS) {
                    int age = ClientState.tick - ct.start;
                    if (age > 8 || cutDensity <= 0) continue;
                    int n = (int) Math.max(1, Math.round(3 * cutDensity));
                    for (int i = 0; i < n; i++) {
                        double d = mc.level.random.nextDouble() * ct.len * Math.min(1.0, (age + 1) / 5.0);
                        double s = (mc.level.random.nextDouble() - 0.5) * 1.2;
                        mc.level.addParticle(i == 0 && age < 4 ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.END_ROD,
                                ct.ox + ct.fx * d + ct.ax * s, ct.oy + ct.fy * d + ct.ay * s, ct.oz + ct.fz * d + ct.az * s,
                                (mc.level.random.nextDouble() - 0.5) * 0.1, 0.04, (mc.level.random.nextDouble() - 0.5) * 0.1);
                    }
                }
            }

            // white holes and reshaped chunks
            if (!ClientState.WHITE_HOLES.isEmpty()) {
                ClientState.WHITE_HOLES.values().removeIf(wh ->
                        (wh.end >= 0 && ClientState.tick - wh.end > 24) || ClientState.tick - wh.start > 2600);
            }
            if (!ClientState.WILL_CHUNKS.isEmpty()) {
                ClientState.WILL_CHUNKS.values().removeIf(wc ->
                        (wc.done >= 0 && ClientState.tick - wc.done > 40) || ClientState.tick - wc.start > 2400);
            }

            // black hole debris: spiral in, faster and faster, then vanish at the horizon
            if (!ClientState.DEBRIS.isEmpty()) {
                Iterator<ClientState.Debris> di = ClientState.DEBRIS.iterator();
                while (di.hasNext()) {
                    ClientState.Debris d = di.next();
                    d.px = d.x; d.py = d.y; d.pz = d.z;
                    double tx = d.hx - d.x, ty = d.hy - d.y, tz = d.hz - d.z;
                    double dist = Math.sqrt(tx * tx + ty * ty + tz * tz) + 1e-6;
                    if (d.capture < 0f) {
                        // thrown out of a crater: a plain arc
                        if (++d.age > 60) { di.remove(); continue; }
                        d.vy -= 0.045; d.vx *= 0.99; d.vz *= 0.99;
                        d.x += d.vx; d.y += d.vy; d.z += d.vz;
                        continue;
                    }
                    if (++d.age > 140 || dist < d.capture * 0.5) { di.remove(); continue; }
                    double pull = 0.08 + 0.9 * Math.min(1.0, 6.0 / dist);
                    double sx = -tz / dist, sz = tx / dist; // swirl round the hole
                    d.vx = d.vx * 0.86 + tx / dist * pull + sx * 0.12;
                    d.vy = d.vy * 0.86 + ty / dist * pull;
                    d.vz = d.vz * 0.86 + tz / dist * pull + sz * 0.12;
                    d.x += d.vx; d.y += d.vy; d.z += d.vz;
                }
            }

            // spaghettification bookkeeping
            if (!ClientState.SPAG.isEmpty()) {
                Iterator<Map.Entry<Integer, ClientState.Spag>> si = ClientState.SPAG.entrySet().iterator();
                while (si.hasNext()) {
                    Map.Entry<Integer, ClientState.Spag> se = si.next();
                    int st = ClientState.tick - se.getValue().start;
                    Entity sEnt = mc.level.getEntity(se.getKey());
                    if (st > se.getValue().ticks + 20 || (sEnt == null && st > 2)) { si.remove(); continue; }
                    if (sEnt == mc.player) ClientState.addShake(0.06f);
                    // shards of the body flaking off and streaming into the hole
                    ClientState.Spag sg = se.getValue();
                    if (sEnt != null && st <= sg.ticks && cutDensity > 0 && mc.level.random.nextDouble() < cutDensity) {
                        double bx = sEnt.getX() + (mc.level.random.nextDouble() - 0.5) * sEnt.getBbWidth();
                        double by = sEnt.getY() + mc.level.random.nextDouble() * sEnt.getBbHeight();
                        double bz = sEnt.getZ() + (mc.level.random.nextDouble() - 0.5) * sEnt.getBbWidth();
                        double kk = Math.min(1.0, st / (double) sg.ticks);
                        double vx = (sg.x - bx) * (0.06 + 0.1 * kk), vy = (sg.y - by) * (0.06 + 0.1 * kk), vz = (sg.z - bz) * (0.06 + 0.1 * kk);
                        mc.level.addParticle(st < sg.ticks / 2 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.END_ROD,
                                bx, by, bz, vx, vy, vz);
                    }
                }
            }

            // empowerment bursts and auras
            ClientState.EMPOWERS.removeIf(em -> ClientState.tick - em.start > Fx.EMPOWER_TICKS);
            int auras = 0;
            for (Player ap : mc.level.players()) {
                if (!TrueOneAboveMod.isTheOne(ap) && com.trueoneabove.Powers.hasAuthority(ap)) auras++;
            }
            ClientState.auraCount = auras;
            if ((ClientState.tick % 40) == 0 && !com.trueoneabove.Powers.REMOTE.isEmpty()) {
                long nowMs = System.currentTimeMillis();
                com.trueoneabove.Powers.REMOTE.values().removeIf(end -> end < nowMs);
            }

            Device.tick(ClientState.tick);
            int ql = Math.min(Mth.clamp(TOAConfig.QUALITY.get(), 0, 2), Device.cap());
            ClientState.quality = ql;
            Fx.q = ql;
            Fx.lod = Device.lodScale();
            double density = TOAConfig.PARTICLES.get() * ClientState.particleScale();

            // holes: expire + particles being sucked in
            Iterator<ClientState.Hole> hi = ClientState.HOLES.iterator();
            while (hi.hasNext()) {
                ClientState.Hole h = hi.next();
                int age = ClientState.tick - h.start;
                if (age > h.life + 2) { hi.remove(); continue; }
                if (age < h.life - 14 && density > 0) {
                    int n = (age & 1) == 0 ? (int) Math.round((h.lesser ? 2 : 4) * density) : 0;
                    for (int i = 0; i < n; i++) {
                        double ax = mc.level.random.nextGaussian(), ay = mc.level.random.nextGaussian(), az = mc.level.random.nextGaussian();
                        double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
                        double d = (4.0 + mc.level.random.nextDouble() * 3.5) * h.scale;
                        double ux = ax / len, uy = ay / len, uz = az / len;
                        double v = 0.28 * h.scale;
                        mc.level.addParticle(ParticleTypes.END_ROD, h.x + ux * d, h.y + uy * d, h.z + uz * d,
                                -ux * v, -uy * v, -uz * v);
                    }
                }
            }

            // domains
            ClientState.prevDomainK = ClientState.domainK;
            float bestK = 0f;
            Iterator<ClientState.Domain> di = ClientState.DOMAINS.iterator();
            while (di.hasNext()) {
                ClientState.Domain d = di.next();
                int dt = ClientState.tick - d.start;
                boolean mine = d.caster.equals(mc.player.getUUID());
                if (dt >= d.duration) {
                    if (mine) restoreDomainCamera(mc);
                    di.remove();
                    continue;
                }
                if (!d.init) {
                    d.init = true;
                    Player cp = mc.level.getPlayerByUUID(d.caster);
                    d.bodyYaw = cp != null ? cp.yBodyRot : mc.player.yBodyRot;
                    if (mine) {
                        ClientState.addShake(0.4f);
                        if (TOAConfig.CINEMATIC_CAMERA.get() && ClientState.domainPrevCam == null) {
                            ClientState.domainPrevCam = mc.options.getCameraType();
                            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        }
                    }
                }
                if (mine && dt == ClientState.DOMAIN_POSE_TICKS) restoreDomainCamera(mc);
                float dist = (float) mc.player.getEyePosition().distanceTo(new Vec3(d.x, d.y, d.z));
                float in = Fx.smooth((Fx.waveRadius(dt) - dist) / 6f);
                float out = 1f - Fx.smooth((dt - (d.duration - 25f)) / 25f);
                bestK = Math.max(bestK, in * out);
                if (dt == 48 && in > 0.3f) {
                    ClientState.addShake(1.5f * in);
                    ClientState.flash(1f, 1f, 0.92f, 0.7f);
                }
                if (mine) {
                    if (dt == 12) { ClientState.addShake(0.6f); ClientState.flash(0.8f, 1f, 0.95f, 0.8f); }
                    if (dt >= 10 && dt < 48) ClientState.addShake(0.05f);
                }
            }
            ClientState.domainK = bestK;

            // ascensions
            Iterator<Map.Entry<UUID, ClientState.Ascension>> it = ClientState.ASCENSIONS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ClientState.Ascension> entry = it.next();
                ClientState.Ascension a = entry.getValue();
                Player p = mc.level.getPlayerByUUID(entry.getKey());
                int t = ClientState.tick - a.start;
                boolean local = p != null && p == mc.player;

                if (t >= a.duration || p == null && t > 5) {
                    if (local) endLocalAscension(mc);
                    it.remove();
                    continue;
                }
                if (p == null) continue;
                if (!a.init) { a.init = true; a.startY = p.getY(); a.bodyYaw = p.yBodyRot; }

                // rising golden motes
                if (density > 0 && t > 4) {
                    int n = (int) Math.round(3 * density);
                    for (int i = 0; i < n; i++) {
                        double ang = mc.level.random.nextDouble() * Math.PI * 2;
                        double rad = 0.4 + mc.level.random.nextDouble() * 0.9;
                        mc.level.addParticle(ParticleTypes.END_ROD,
                                p.getX() + Math.cos(ang) * rad, p.getY() + mc.level.random.nextDouble() * 2.2,
                                p.getZ() + Math.sin(ang) * rad, 0, 0.06 + mc.level.random.nextDouble() * 0.05, 0);
                    }
                }

                if (local) {
                    if (t < RISE_START + 5) ClientState.addShake(0.04f + 0.012f * t);
                    if (t == RISE_START) { ClientState.addShake(0.7f); ClientState.flash(0.5f, 1f, 0.85f, 0.4f); }
                    if (t == a.duration - 32) { ClientState.addShake(1.1f); ClientState.flash(1.0f, 1f, 1f, 1f); }

                    float u = Fx.clamp01((t + 1 - RISE_START) / (float) RISE_TICKS);
                    double target = a.startY + RISE_HEIGHT * Fx.smoother(u);
                    p.setNoGravity(true);
                    p.fallDistance = 0f;
                    p.setDeltaMovement(0.0D, target - p.getY(), 0.0D);

                    // slow cinematic orbit: turn the (front-view) camera around the body
                    if (TOAConfig.CINEMATIC_CAMERA.get()) {
                        float yaw = a.bodyYaw + Mth.lerp(Fx.smoother((t - 6f) / 170f), -38f, 38f);
                        p.yRotO = p.getYRot();
                        p.setYRot(yaw);
                        p.setYHeadRot(yaw);
                    }
                }
            }
        }

        /** The caster's cast: cinematic letterbox bars only (no title text, no gold overlay). */
        private static void domainCutscene(GuiGraphics g, int w, int h, float t, boolean flashing) {
            float out = 1f - Fx.smooth((t - 112f) / 20f);
            int bar = (int) (h * 0.12f * Fx.easeOutCubic(t / 10f) * out);
            if (bar > 0) {
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }
        }

        private static void authorityHud(GuiGraphics g, int w, int ticks, float pt) {
            Font font = Minecraft.getInstance().font;
            Integer kind = ClientState.AURA_KIND.get(Minecraft.getInstance().player.getUUID());
            int k = kind == null ? -1 : kind;
            int accent = k == 0 ? 0xFFFF4545 : k == 1 ? 0xFF7480FF : 0xFF4FC9E0;
            float frac = Mth.clamp(ticks / (float) com.trueoneabove.Powers.DURATION, 0f, 1f);
            boolean low = ticks < 200;
            float blink = low ? 0.6f + 0.4f * Mth.sin((ClientState.tick + pt) * 0.5f) : 1f;
            int bw = 150, bx = (w - bw) / 2, by = 22;
            int secs = (ticks + 19) / 20;
            String label = "POWER OF JAYRSKY  " + (secs / 60) + ":" + String.format("%02d", secs % 60);
            g.fill(bx - 4, by - 14, bx + bw + 4, by + 7, 0x66000000);
            g.fill(bx - 4, by - 14, bx + bw + 4, by - 13, 0x40FFFFFF);
            g.drawCenteredString(font, label, w / 2, by - 11, (low ? 0xFFFF6A6A : 0xFFFFFFFF));
            g.fill(bx, by, bx + bw, by + 3, 0x40FFFFFF);
            int fill = (int) (bw * frac);
            int col = ((int) (255 * blink) << 24) | (accent & 0xFFFFFF);
            g.fill(bx, by, bx + fill, by + 3, col);
        }

        /**
         * Entering JayRSky. Everyone but TheTrueOneAbove watches their authority drain to zero, glitch, and their
         * head bow; TheTrueOneAbove arrives as a guest, and the meter shows their infinite respect for JayRSky.
         */
        private static void jayrskyArrival(GuiGraphics g, int w, int h, float t, boolean sovereign) {
            Font font = Minecraft.getInstance().font;
            float out = 1f - Fx.smooth((t - 112f) / 28f);
            float k = Fx.smooth(t / 6f) * out;
            if (k < 0.02f) return;

            if (sovereign) {
                g.fillGradient(0, 0, w, h / 3, argb(0.35f * k, 1f, 0.85f, 0.4f), 0x00000000);
                g.fillGradient(0, h - h / 3, w, h, 0x00000000, argb(0.35f * k, 1f, 0.85f, 0.4f));
            } else {
                g.fill(0, 0, w, h, argb(0.5f * k, 0.02f, 0.01f, 0.04f));
                int edge = h / 3;
                g.fillGradient(0, 0, w, edge, argb(0.6f * k, 0.35f, 0.02f, 0.06f), 0x00000000);
                g.fillGradient(0, h - edge, w, h, 0x00000000, argb(0.6f * k, 0.35f, 0.02f, 0.06f));
            }
            int bar = (int) (h * 0.1f * Fx.easeOutCubic(t / 10f) * out);
            if (bar > 0) {
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }

            float cy = h * 0.40f;
            int jit = (!sovereign && t > 46f && t < 70f) ? (int) (((ClientState.tick * 37) % 5) - 2) : 0;

            // glitch bars while the authority shatters
            if (!sovereign && Fx.q > 0 && t > 40f && t < 72f) {
                for (int i = 0; i < 7; i++) {
                    int seed = ClientState.tick * 13 + i * 71;
                    int gy = Math.floorMod(seed * 2654435, h);
                    int gh = 1 + Math.floorMod(seed, 5);
                    int gx = Math.floorMod(seed * 7919, w / 2);
                    g.fill(gx, gy, gx + w / 3 + Math.floorMod(seed, w / 3 + 1), gy + gh,
                            (i & 1) == 0 ? argb(0.22f * k, 1f, 0.1f, 0.2f) : argb(0.18f * k, 0.2f, 0.9f, 1f));
                }
            }

            g.pose().pushPose();
            g.pose().translate(w / 2f + jit, cy - 30f, 0f);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawCenteredString(font, sovereign ? "R E S P E C T" : "A U T H O R I T Y", 0, 0, sovereign ? argb(k, 1f, 0.88f, 0.45f) : argb(k, 0.9f, 0.9f, 0.95f));
            g.pose().popPose();

            int bw = Math.min(220, w * 2 / 3), bx = (w - bw) / 2 + jit, by = (int) (cy - 8f);
            float u = Fx.clamp01((t - 12f) / 38f);
            float level = sovereign ? 1f + 0.4f * Fx.easeOutCubic((t - 12f) / 40f) : 1f - u * u * u;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 7, argb(0.6f * k, 1f, 1f, 1f));
            g.fill(bx, by, bx + bw, by + 6, argb(0.75f * k, 0f, 0f, 0f));
            int fw = (int) (bw * Math.min(1f, level));
            float fr = 1f, fg = sovereign ? 0.85f : 0.85f * level, fb = sovereign ? 0.35f : 0.3f * level;
            if (fw > 0) g.fill(bx, by, bx + fw, by + 6, argb(k, fr, fg, fb));
            if (sovereign && level > 1f) {
                int over = (int) ((level - 1f) * bw);
                float fl = 0.6f + 0.4f * Mth.sin(t * 0.8f);
                g.fill(bx + bw, by - 2, Math.min(w, bx + bw + over), by + 8, argb(0.7f * k * fl, 1f, 0.95f, 0.6f));
            }

            String num = sovereign
                    ? (t < 52f ? String.valueOf(100 + Math.max(0, (int) ((t - 12f) / 40f * 900f))) : "\u221E")
                    : String.valueOf(Math.max(0, Math.round(100f * level)));
            boolean zero = !sovereign && level <= 0.001f;
            g.pose().pushPose();
            g.pose().translate(w / 2f + jit, cy + 8f, 0f);
            g.pose().scale(3f, 3f, 1f);
            if (zero && Fx.q > 0 && k > 0.05f) {
                int o = (ClientState.tick & 2) == 0 ? 1 : -1;
                g.drawCenteredString(font, num, o, 0, argb(0.6f * k, 0.2f, 0.9f, 1f));
                g.drawCenteredString(font, num, -o, 0, argb(0.6f * k, 1f, 0.1f, 0.2f));
            }
            g.drawCenteredString(font, num, 0, 0, zero ? argb(k, 1f, 0.2f, 0.25f)
                    : sovereign ? argb(k, 1f, 0.92f, 0.6f) : argb(k, 1f, 1f, 1f));
            g.pose().popPose();

            int ty = (int) (cy + 44f);
            if (t >= 56f) {
                g.pose().pushPose();
                g.pose().translate(w / 2f, ty, 0f);
                g.pose().scale(1.4f, 1.4f, 1f);
                WordReveal.draw(g, font, sovereign ? "TheTrueOneAbove honours JayRSky." : "You hold no authority in JayRSky.",
                        0f, 0f, sovereign ? 0xFFE073 : 0xFF5961, (t - 56f) / 20f, k, true);
                g.pose().popPose();
            }
            if (t >= 70f) {
                WordReveal.draw(g, font, sovereign ? "Infinite respect for JayRSky." : "Only TheTrueOneAbove commands this sky.",
                        w / 2f, ty + 18, 0xCCD1E6, (t - 70f) / 20f, k * 0.85f, true);
            }
        }

        /** Cinematic name card on entering a Wonderland dimension. */
        private static void arrivalCard(GuiGraphics g, int w, int h, float t) {
            Font font = Minecraft.getInstance().font;
            float in = Fx.smooth(t / 14f), out = 1f - Fx.smooth((t - 80f) / 28f);
            float k = in * out;
            if (k < 0.02f) return;
            boolean sky = ClientState.arrivalKind == 1, teto = ClientState.arrivalKind == 3;
            float cr = teto ? 1f : sky ? 0.45f : 0.75f, cg = teto ? 0.42f : sky ? 0.85f : 0.55f, cb = teto ? 0.58f : 1f;
            int bar = (int) (h * 0.09f * Fx.easeOutCubic(t / 12f) * out);
            if (bar > 0) {
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }
            int edge = h / 3;
            g.fillGradient(0, 0, w, edge, argb(0.35f * k, cr * 0.2f, cg * 0.15f, cb * 0.3f), 0x00000000);
            String name = ClientState.arrivalName;
            int shown = Mth.clamp((int) ((t - 6f) / 2.5f) + 1, 0, name.length());
            float s = Math.min(4f, w * 0.7f / Math.max(1, font.width(name)));
            int tw = font.width(name);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h * 0.36f, 0f);
            g.pose().scale(s, s, 1f);
            String part = name.substring(0, shown);
            int glow = argb(0.3f * k, cr, cg, cb);
            if (k > 0.06f) {
                g.drawString(font, part, -tw / 2 - 1, 0, glow, false);
                g.drawString(font, part, -tw / 2 + 1, 0, glow, false);
                g.drawString(font, part, -tw / 2, 1, glow, false);
            }
            g.drawString(font, part, -tw / 2, 0, argb(k, 1f, 1f, 1f), false);
            g.pose().popPose();
            float line = Fx.easeOutCubic((t - 10f) / 25f);
            int lw = (int) (tw * s * 0.6f * line);
            int ly = (int) (h * 0.36f + 10f * s + 4f);
            if (lw > 1) {
                g.fillGradient(w / 2 - lw, ly, w / 2, ly + 1, 0x00FFFFFF, argb(0.9f * k, cr, cg, cb));
                g.fillGradient(w / 2, ly, w / 2 + lw, ly + 1, argb(0.9f * k, cr, cg, cb), 0x00FFFFFF);
            }
            String sub = teto ? "TETO  TERRITORY" : sky ? "ATLAS  HORIZON" : "WONDERLAND";
            if (t >= 22f) {
                g.pose().pushPose();
                g.pose().translate(w / 2f, ly + 8f, 0f);
                g.pose().scale(1.3f, 1.3f, 1f);
                int rgb = ((int) (cr * 255f) << 16) | ((int) (cg * 255f) << 8) | (int) (cb * 255f);
                WordReveal.draw(g, font, sub, 0f, 0f, rgb, (t - 22f) / 20f, k, true);
                g.pose().popPose();
            }
        }

        private static void restoreDomainCamera(Minecraft mc) {
            if (ClientState.domainPrevCam != null) {
                mc.options.setCameraType(ClientState.domainPrevCam);
                ClientState.domainPrevCam = null;
            }
        }

        private static void endLocalAscension(Minecraft mc) {
            if (mc.player != null) mc.player.setNoGravity(false);
            if (ClientState.prevCamera != null) {
                mc.options.setCameraType(ClientState.prevCamera);
                ClientState.prevCamera = null;
            }
        }

        // ------------------------------------------------------------ camera

        @SubscribeEvent
        public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
            if (GateClient.camera(event)) return;
            float pt = (float) event.getPartialTick();
            // entering JayRSky without authority: the head bows
            if (ClientState.arrivalKind == 1 && !ClientState.arrivalSovereign) {
                float at = ClientState.tick - ClientState.arrivalStart + pt;
                if (at >= 0f && at < 120f) {
                    float bow = Fx.smooth((at - 50f) / 8f) * (1f - Fx.smooth((at - 96f) / 20f));
                    event.setPitch(event.getPitch() + 18f * bow);
                }
            }
            float s = Mth.lerp(pt, ClientState.prevShake, ClientState.shake) * TOAConfig.SHAKE.get().floatValue();
            if (s < 0.001f) return;
            float t = ClientState.tick + pt;
            event.setPitch(event.getPitch() + Mth.sin(t * 1.7f) * s * 1.6f);
            event.setYaw(event.getYaw() + Mth.cos(t * 1.3f) * s * 1.6f);
            event.setRoll(event.getRoll() + Mth.sin(t * 2.3f) * s * 2.4f);
        }

        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov event) {
            if (GateClient.fov(event)) return;
            float pt = (float) event.getPartialTick();
            float kick = Mth.lerp(pt, ClientState.prevFovKick, ClientState.fovKick);
            Minecraft mc = Minecraft.getInstance();
            ClientState.Ascension a = ClientState.localAscension(mc);
            if (a != null) {
                float t = ClientState.tick - a.start + pt;
                float rise = Fx.smooth((t - RISE_START) / RISE_TICKS);
                float out = 1f - Fx.smooth((t - (a.duration - 20f)) / 20f);
                kick += 12f * rise * out;
            }
            if (mc.player != null) {
                ClientState.Domain cd = ClientState.domainOf(mc.player.getUUID());
                if (cd != null) {
                    float ct = ClientState.tick - cd.start + pt;
                    kick -= 14f * Fx.smooth((ct - 10f) / 30f) * (1f - Fx.smooth((ct - 44f) / 4f));
                    if (ct >= 48f && ct < 66f) {
                        float pk = 1f - (ct - 48f) / 18f;
                        kick += 20f * pk * pk;
                    }
                }
            }
            if (ClientState.arrivalKind == 1) {
                float at = ClientState.tick - ClientState.arrivalStart + pt;
                if (at >= 0f && at < 120f) {
                    if (ClientState.arrivalSovereign) {
                        float pop = Fx.smooth((at - 48f) / 4f) * (1f - Fx.smooth((at - 56f) / 24f));
                        kick += 12f * pop;
                    } else {
                        kick -= 12f * Fx.smooth((at - 46f) / 8f) * (1f - Fx.smooth((at - 96f) / 20f));
                    }
                }
            }
            if (mc.player != null && !ClientState.SPAG.isEmpty()) {
                ClientState.Spag me = ClientState.SPAG.get(mc.player.getId());
                if (me != null) {
                    float sk = Fx.clamp01((ClientState.tick - me.start + pt) / me.ticks);
                    kick += 50f * sk * sk;
                }
            }
            if (Math.abs(kick) > 0.01f) event.setFOV(event.getFOV() + kick);
        }

        // ------------------------------------------------------------ player render (ascension pose)

        @SubscribeEvent
        public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
            AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
            if (GodBody.render(event)) { event.setCanceled(true); return; }
            // the Gate of Babylon: TheTrueOneAbove commands it, one arm raised to the sky
            float gatePose = GateClient.pose(player, event.getPartialTick());
            if (gatePose > 0.01f && TrueOneAboveMod.isTheOne(player)) {
                renderGatePose(event, player, gatePose);
                return;
            }
            ClientState.Ascension asc = ClientState.ASCENSIONS.get(player.getUUID());
            if (asc == null) {
                ClientState.Domain dom = ClientState.domainOf(player.getUUID());
                if (dom != null && dom.init && ClientState.tick - dom.start < ClientState.DOMAIN_POSE_TICKS + 2) {
                    renderDomainPose(event, player, dom);
                }
                return;
            }
            if (!asc.init) return;
            event.setCanceled(true);

            float pt = event.getPartialTick();
            float age = ClientState.tick - asc.start + pt;
            // spring into the pose (a small overshoot as the arms snap wide), ease back out at the end
            float k = Fx.spring(age / 20f) * (1f - Fx.easeInCubic((age - (asc.duration - 16f)) / 16f));

            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();

            float bodyRot = asc.bodyYaw;
            float headRot = bodyRot;
            float headPitch = 0f;
            float limbSwingAmount = player.walkAnimation.speed(pt);
            float limbSwing = player.walkAnimation.position(pt);
            float ageInTicks = player.tickCount + pt;

            ps.pushPose();
            ps.translate(0.0D, Mth.sin(age * 0.12f) * 0.06f * k, 0.0D);

            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
            ps.scale(-0.9375F, -0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);

            model.attackTime = 0f;
            model.riding = false;
            model.young = false;
            model.crouching = false;
            model.setAllVisible(true);
            model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, headRot - bodyRot, headPitch);

            float breathe = Mth.sin(age * 0.1f) * 0.05f;
            // arms spread wide
            model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 1.62f + breathe);
            model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -1.62f - breathe);
            model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, 0f);
            model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, 0f);
            model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, 0f);
            model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0f);
            // legs straight and together, feet slightly crossed, like Christ on the cross
            model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, 0.06f);
            model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, 0.06f);
            model.rightLeg.yRot = Mth.lerp(k, model.rightLeg.yRot, 0.10f);
            model.leftLeg.yRot = Mth.lerp(k, model.leftLeg.yRot, 0.10f);
            model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, -0.03f);
            model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -0.03f);
            // head bowed and tilted to one side
            model.head.xRot = Mth.lerp(k, model.head.xRot, 0.42f);
            model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
            model.head.zRot = Mth.lerp(k, model.head.zRot, 0.22f);
            model.hat.copyFrom(model.head);
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            model.jacket.copyFrom(model.body);

            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(getWhiteTexture()));
            model.renderToBuffer(ps, vc, Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 0.97F, 0.85F, 1.0F);
            ps.popPose();

            if (TOAConfig.SHOW_HALO.get()) {
                float haloScale = Fx.easeOutBack((age - 6f) / 16f) * (1f - Fx.smooth((age - (asc.duration - 12f)) / 12f));
                float y = player.getBbHeight() + 0.3f + Mth.sin(age * 0.15f) * 0.03f;
                Fx.halo(ps, buffer.getBuffer(FxRenderTypes.GLOW), y, haloScale, age, 1f);
            }
            ps.popPose();
        }

        /** The caster's hand sign, then arms thrown wide while hovering as the void opens. */
        /** Opening the Gate of Babylon: right arm raised high, left arm pointing at the opponent, glowing gold-white. */
        private static void renderGatePose(RenderPlayerEvent.Pre event, AbstractClientPlayer player, float k) {
            event.setCanceled(true);
            float pt = event.getPartialTick();
            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();
            float bodyRot = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
            float age = player.tickCount + pt;

            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
            ps.scale(-0.9375F, -0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);

            model.attackTime = 0f;
            model.riding = false;
            model.young = false;
            model.crouching = false;
            model.setAllVisible(true);
            model.setupAnim(player, 0f, 0f, age, 0f, 0f);

            float breathe = Mth.sin(age * 0.08f) * 0.04f;
            model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, -2.85f + breathe);
            model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, -0.1f);
            model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 0.16f);
            model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, -1.38f - breathe);
            model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0.14f);
            model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -0.08f);
            model.rightLeg.xRot = Mth.lerp(k, model.rightLeg.xRot, 0.10f);
            model.leftLeg.xRot = Mth.lerp(k, model.leftLeg.xRot, -0.04f);
            model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, 0.04f);
            model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, -0.04f);
            model.head.xRot = Mth.lerp(k, model.head.xRot, -0.12f);
            model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
            model.head.zRot = Mth.lerp(k, model.head.zRot, 0f);
            model.hat.copyFrom(model.head);
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            model.jacket.copyFrom(model.body);

            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(getWhiteTexture()));
            model.renderToBuffer(ps, vc, Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 0.95F, 0.82F, 1.0F);
            ps.popPose();
        }

        private static void renderDomainPose(RenderPlayerEvent.Pre event, AbstractClientPlayer player, ClientState.Domain dom) {
            event.setCanceled(true);
            float pt = event.getPartialTick();
            float age = ClientState.tick - dom.start + pt;
            // the hand sign snaps into place on a spring, the arms whip open, and everything settles back
            float sign = Fx.spring(age / 20f) * (1f - Fx.smooth((age - 46f) / 14f));
            float open = Fx.spring((age - 44f) / 20f);
            float k = Fx.spring(age / 14f) * (1f - Fx.easeInCubic((age - 84f) / 6f));
            float hover = open * (1f - Fx.smooth((age - 84f) / 6f)) * 0.35f;

            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();
            float bodyRot = dom.bodyYaw;

            ps.pushPose();
            ps.translate(0.0D, hover + Mth.sin(age * 0.12f) * 0.04f * open, 0.0D);
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
            ps.scale(-0.9375F, -0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);

            model.attackTime = 0f;
            model.riding = false;
            model.young = false;
            model.crouching = false;
            model.setAllVisible(true);
            model.setupAnim(player, 0f, 0f, player.tickCount + pt, 0f, 0f);

            float tremble = Mth.sin(age * 2.6f) * 0.02f * sign;
            float ax = -1.28f * sign - 0.2f * open;
            float az = -0.5f * sign + 1.2f * open;
            model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, ax + tremble);
            model.leftArm.xRot = Mth.lerp(k, model.leftArm.xRot, ax - tremble);
            model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, 0f);
            model.leftArm.yRot = Mth.lerp(k, model.leftArm.yRot, 0f);
            model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, az);
            model.leftArm.zRot = Mth.lerp(k, model.leftArm.zRot, -az);
            model.rightLeg.zRot = Mth.lerp(k, model.rightLeg.zRot, -0.06f);
            model.leftLeg.zRot = Mth.lerp(k, model.leftLeg.zRot, 0.06f);
            model.head.xRot = Mth.lerp(k, model.head.xRot, 0.4f * sign - 0.15f * open);
            model.head.yRot = Mth.lerp(k, model.head.yRot, 0f);
            model.head.zRot = Mth.lerp(k, model.head.zRot, 0.1f * sign);
            model.hat.copyFrom(model.head);
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            model.jacket.copyFrom(model.body);

            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(getWhiteTexture()));
            model.renderToBuffer(ps, vc, Fx.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            ps.popPose();
            ps.popPose();
        }

        // ------------------------------------------------------------ spaghettification (model stretch)

        private static final java.util.Set<Integer> STRETCHED = new java.util.HashSet<>();

        /** Runs last so nothing can cancel the render after we push the pose; Post always pops it. */
        /** As Flarial: your own armour and items don't float around him. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onRenderFlarial(RenderLivingEvent.Pre<?, ?> event) {
            LivingEntity le = event.getEntity();
            // his own body is hidden in first person by FlarialViewMixin (his renderer never fires this event)
            if (le instanceof net.minecraft.world.entity.player.Player p && p.isInvisible() && flarialOf(p) != null) event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
            if (ClientState.SPAG.isEmpty()) return;
            LivingEntity le = event.getEntity();
            ClientState.Spag sp = ClientState.SPAG.get(le.getId());
            if (sp == null) return;
            float pt = event.getPartialTick();
            float k = Fx.clamp01((ClientState.tick - sp.start + pt) / sp.ticks);
            Vec3 pos = le.getPosition(pt);
            float half = le.getBbHeight() * 0.5f;
            double dx = sp.x - pos.x, dy = sp.y - (pos.y + half), dz = sp.z - pos.z;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            float ux = 0f, uy = 1f, uz = 0f;
            if (len > 1e-3) { ux = (float) (dx / len); uy = (float) (dy / len); uz = (float) (dz / len); }
            // three beats: the tide takes hold (a shudder, a slight lean), then the body is drawn out into a
            // thinning, twisting strand, and the leading end races ahead into the hole
            float grip = Fx.smooth(k / 0.25f);
            float e = Fx.easeInCubic((k - 0.15f) / 0.85f);
            float shudder = (1f - Fx.smooth((k - 0.2f) / 0.15f)) * grip * 0.05f * Mth.sin((ClientState.tick + pt) * 3.1f);
            float S = 1f + 0.25f * grip + 10f * e;
            float P = (1f / Mth.sqrt(S)) * (1f - 0.7f * e);
            float pull = (float) len * (0.06f * grip + 0.9f * e);
            float d = S - P;
            PoseStack ps = event.getPoseStack();
            ps.pushPose();
            ps.translate(ux * pull + shudder, half + uy * pull, uz * pull - shudder);
            // the strand spirals as it stretches
            if (e > 0.001f) ps.mulPose(new org.joml.Quaternionf().rotateAxis(e * e * 9f, ux, uy, uz));
            ps.last().pose().mul(new Matrix4f(
                    P + d * ux * ux, d * ux * uy, d * ux * uz, 0f,
                    d * uy * ux, P + d * uy * uy, d * uy * uz, 0f,
                    d * uz * ux, d * uz * uy, P + d * uz * uz, 0f,
                    0f, 0f, 0f, 1f));
            ps.translate(0f, -half, 0f);
            STRETCHED.add(le.getId());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
            if (!STRETCHED.isEmpty() && STRETCHED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
        }

        // ------------------------------------------------------------ world-space effects

        @SubscribeEvent
        public static void onRenderLevel(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            long t = System.nanoTime();
            try {
                renderEffects(event);
            } finally {
                com.trueoneabove.Perf.CLIENT_FRAME.add(com.trueoneabove.Perf.F_EFFECTS, t);
            }
        }

        private static void renderEffects(RenderLevelStageEvent event) {
            if (ClientState.HOLES.isEmpty() && ClientState.ASCENSIONS.isEmpty() && ClientState.DOMAINS.isEmpty()
                    && ClientState.EMPOWERS.isEmpty() && ClientState.auraCount == 0 && ClientState.SPAG.isEmpty()
                    && ClientState.WHITE_HOLES.isEmpty() && ClientState.WILL_CHUNKS.isEmpty() && ClientState.CUTS.isEmpty()
                    && ClientState.DEBRIS.isEmpty() && !GateClient.active()
                    && !com.trueoneabove.ModContent.isJayRSky(Minecraft.getInstance().level)) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            PoseStack ps = event.getPoseStack();
            Camera cam = event.getCamera();
            float pt = event.getPartialTick();
            // the effects' own buffers (see FxBuffers: the shared one turned black cores into invisible glow)
            MultiBufferSource.BufferSource buf = FxBuffers.get();

            long th = System.nanoTime();
            for (ClientState.Hole h : ClientState.HOLES) {
                Vec3 pp = null;
                if (h.puncher != null && ClientState.tick - h.start < 10) {
                    Player who = mc.level.getPlayerByUUID(h.puncher);
                    if (who != null) pp = who.getPosition(pt).add(0.0D, 1.3D, 0.0D);
                }
                Fx.drawHole(ps, buf, cam, h, ClientState.tick - h.start + pt, pp);
            }
            if (!ClientState.HOLES.isEmpty()) com.trueoneabove.Perf.CLIENT_FRAME.add(com.trueoneabove.Perf.F_HOLES, th);
            for (Map.Entry<UUID, ClientState.Ascension> e : ClientState.ASCENSIONS.entrySet()) {
                ClientState.Ascension a = e.getValue();
                if (!a.init) continue;
                Player p = mc.level.getPlayerByUUID(e.getKey());
                if (p == null) continue;
                Vec3 pos = p.getPosition(pt);
                Fx.drawAscension(ps, buf, cam, pos.x, pos.y, pos.z, a.startY, ClientState.tick - a.start + pt, a.duration, a.bodyYaw);
            }
            float dk = Mth.lerp(pt, ClientState.prevDomainK, ClientState.domainK);
            for (ClientState.Domain d : ClientState.DOMAINS) {
                if (!d.init) continue;
                Fx.drawDomain(ps, buf, cam, d.x, d.y, d.z, ClientState.tick - d.start + pt, d.duration, dk);
            }
            for (ClientState.Empower em : ClientState.EMPOWERS) {
                Player ep = mc.level.getPlayerByUUID(em.id);
                if (ep == null) continue;
                Vec3 epos = ep.getPosition(pt);
                Fx.drawEmpower(ps, buf, cam, epos.x, epos.y, epos.z, ClientState.tick - em.start + pt, em.kind);
            }
            for (ClientState.Cut ct : ClientState.CUTS) Fx.drawCut(ps, buf, cam, ct, ClientState.tick - ct.start + pt);
            boolean monolithText = false;
            if (com.trueoneabove.ModContent.isJayRSky(mc.level)) {
                monolithText = Fx.drawMonolithCrown(ps, buf, cam, ClientState.tick + pt);
            }
            for (ClientState.WhiteHole wh : ClientState.WHITE_HOLES.values()) {
                float age = ClientState.tick - wh.start + pt;
                float closing = wh.end < 0 ? 0f : Fx.clamp01((ClientState.tick - wh.end + pt) / 20f);
                Fx.drawWhiteHole(ps, buf, cam, wh.x, wh.y, wh.z, age, closing, wh.lesser);
            }
            if (!ClientState.WILL_CHUNKS.isEmpty() && mc.player != null) {
                double baseY = mc.player.getY();
                for (ClientState.WillChunk wc : ClientState.WILL_CHUNKS.values()) {
                    float age = ClientState.tick - wc.start + pt;
                    float doneAge = wc.done < 0 ? -1f : ClientState.tick - wc.done + pt;
                    Fx.drawWillChunk(ps, buf, cam, wc.cx, wc.cz, baseY, age, doneAge);
                }
            }
            for (Map.Entry<Integer, ClientState.Spag> se : ClientState.SPAG.entrySet()) {
                Entity sEnt = mc.level.getEntity(se.getKey());
                if (sEnt == null || (sEnt == mc.player && mc.options.getCameraType().isFirstPerson())) continue;
                ClientState.Spag sp = se.getValue();
                float sk = Fx.clamp01((ClientState.tick - sp.start + pt) / sp.ticks);
                Vec3 sp0 = sEnt.getPosition(pt);
                float size = Math.max(0.5f, sEnt.getBbWidth() + sEnt.getBbHeight() * 0.5f);
                Fx.drawSpaghetti(ps, buf, cam, sp0.x, sp0.y + sEnt.getBbHeight() * 0.5, sp0.z, sp.x, sp.y, sp.z, sk, size);
            }
            if (ClientState.auraCount > 0) {
                for (Player ap : mc.level.players()) {
                    if (TrueOneAboveMod.isTheOne(ap) || !com.trueoneabove.Powers.hasAuthority(ap)) continue;
                    if (ap == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
                    Vec3 apos = ap.getPosition(pt);
                    Integer kind = ClientState.AURA_KIND.get(ap.getUUID());
                    if ((kind == null || kind < 0) && com.trueoneabove.Armor.fullSet(ap)) kind = com.trueoneabove.Armor.kind(ap);
                    Fx.drawAura(ps, buf, cam, apos.x, apos.y, apos.z, ClientState.tick + pt, kind == null ? -1 : kind, 1f);
                }
            }
            long tg = System.nanoTime();
            GateClient.render(ps, buf, cam, pt);
            com.trueoneabove.Perf.CLIENT_FRAME.add(com.trueoneabove.Perf.F_GATE, tg);
            long tf = System.nanoTime();
            if (GateClient.active()) {
                // the far swords are drawn with the entity shader, which fogs: at the short render distances used
                // with Distant Horizons the fog ends a few dozen blocks out and the swords vanish into the sky
                float fogStart = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
                float fogEnd = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(1.0E8F);
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(2.0E8F);
                buf.endBatch();
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(fogStart);
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(fogEnd);
            } else {
                buf.endBatch();
            }
            com.trueoneabove.Perf.CLIENT_FRAME.add(com.trueoneabove.Perf.F_FLUSH, tf);
            if (!ClientState.DEBRIS.isEmpty()) {
                // the torn-up ground, tumbling into the hole and shrinking as it falls through the horizon
                Vec3 cp = cam.getPosition();
                var blocks = mc.getBlockRenderer();
                float t = ClientState.tick + pt;
                for (ClientState.Debris d : ClientState.DEBRIS) {
                    double x = Mth.lerp(pt, d.px, d.x), y = Mth.lerp(pt, d.py, d.y), z = Mth.lerp(pt, d.pz, d.z);
                    double dx = x - cp.x, dy = y - cp.y, dz = z - cp.z;
                    if (dx * dx + dy * dy + dz * dz > 200.0 * 200.0) continue;
                    double hd = Math.sqrt((d.hx - x) * (d.hx - x) + (d.hy - y) * (d.hy - y) + (d.hz - z) * (d.hz - z));
                    float sc = d.capture < 0f ? 1f : Mth.clamp((float) (hd / (d.capture * 1.4f)), 0.15f, 1f);
                    ps.pushPose();
                    ps.translate(dx, dy, dz);
                    ps.mulPose(Axis.XP.rotationDegrees(t * 9f * d.spinX));
                    ps.mulPose(Axis.ZP.rotationDegrees(t * 9f * d.spinZ));
                    ps.scale(sc, sc, sc);
                    ps.translate(-0.5, -0.5, -0.5);
                    blocks.renderSingleBlock(d.state, ps, buf, Fx.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                    ps.popPose();
                }
                buf.endBatch();
            }
            if (monolithText) {
                // the monolith's name, floating above it and always facing you
                Vec3 cp = cam.getPosition();
                ps.pushPose();
                ps.translate(com.trueoneabove.Monolith.CX + 0.5 - cp.x, com.trueoneabove.Monolith.TOP + 16 - cp.y,
                        com.trueoneabove.Monolith.CZ + 0.5 - cp.z);
                ps.mulPose(cam.rotation());
                ps.scale(-0.55f, -0.55f, 0.55f);
                net.minecraft.client.gui.Font font = mc.font;
                String name = "JayRSky";
                float tx = -font.width(name) / 2f;
                float pulse = 0.8f + 0.2f * Mth.sin((ClientState.tick + pt) * 0.06f);
                font.drawInBatch(name, tx, 0f, argb(pulse, 0.55f, 0.9f, 1f), false, ps.last().pose(), buf,
                        net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, Fx.FULL_BRIGHT);
                ps.popPose();
                buf.endBatch();
            }
        }

        // ------------------------------------------------------------ screen effects

        /** The Gate's film grade, applied to the world image before the HUD is drawn. */
        @SubscribeEvent
        public static void onGuiPre(RenderGuiEvent.Pre event) {
            GateClient.filmPass(event.getPartialTick());
        }

        /** The HUD stays hidden while the Gate directs the camera. */
        @SubscribeEvent
        public static void onOverlay(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
            if (GateClient.hidesHud()) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onGui(RenderGuiEvent.Post event) {
            GuiGraphics g = event.getGuiGraphics();
            int w = g.guiWidth(), h = g.guiHeight();
            float pt = event.getPartialTick();
            boolean flashing = TOAConfig.FLASH_EFFECTS.get();

            // anime-style impact frame
            int ft = ClientState.tick - ClientState.impactStart;
            if (flashing && ft >= 0 && ft < 5) {
                int[] cols = {0xFFFFFFFF, 0xB8000000, 0xA0FFFFFF, 0x78000000, 0x50FFFFFF};
                g.fill(0, 0, w, h, cols[ft]);
            }

            float a = Mth.lerp(pt, ClientState.prevFlashA, ClientState.flashA) * (flashing ? 1f : 0.2f);
            if (a > 0.01f) {
                g.fill(0, 0, w, h, argb(a, ClientState.flashR, ClientState.flashG, ClientState.flashB));
            }

            // borrowed authority countdown
            Minecraft mca = Minecraft.getInstance();
            if (mca.player != null && !TrueOneAboveMod.isTheOne(mca.player) && com.trueoneabove.ModContent.AUTHORITY.isPresent()) {
                var inst = mca.player.getEffect(com.trueoneabove.ModContent.AUTHORITY.get());
                if (inst != null) authorityHud(g, w, inst.getDuration(), pt);
            }


            // dimension title card
            float at = ClientState.tick - ClientState.arrivalStart + pt;
            if (ClientState.arrivalKind == 1) {
                if (at >= 0f && at < 140f) jayrskyArrival(g, w, h, at, ClientState.arrivalSovereign);
            } else if (at >= 0f && at < 110f) {
                arrivalCard(g, w, h, at);
            }

            // caster's cutscene
            Minecraft mcs = Minecraft.getInstance();
            if (mcs.player != null) {
                ClientState.Domain mine = ClientState.domainOf(mcs.player.getUUID());
                if (mine != null && mine.init) {
                    float ct = ClientState.tick - mine.start + pt;
                    if (ct < 135f) domainCutscene(g, w, h, ct, flashing);
                }
            }

            // dark-purple vignette while a rift is close to the camera
            Minecraft mcv = Minecraft.getInstance();
            if (mcv.player != null && !ClientState.HOLES.isEmpty()) {
                float best = 0f;
                for (ClientState.Hole hh : ClientState.HOLES) {
                    double dx = hh.x - mcv.player.getX(), dy = hh.y - mcv.player.getEyeY(), dz = hh.z - mcv.player.getZ();
                    float near = 1f - Fx.clamp01((float) (Math.sqrt(dx * dx + dy * dy + dz * dz) - 2f) / 12f);
                    float life = 1f - Fx.smooth((ClientState.tick - hh.start - 80f) / 20f);
                    best = Math.max(best, near * life);
                }
                if (best > 0.02f) {
                    int edge = Math.min(w, h) / 3;
                    int top = argb(0.55f * best, 0.25f, 0.02f, 0.4f);
                    g.fillGradient(0, 0, w, edge, top, 0x00000000);
                    g.fillGradient(0, h - edge, w, h, 0x00000000, top);
                }
            }

            // the Gate of Babylon: letterbox (and flashes, when the film grade is off)
            GateClient.overlay(g, w, h, pt);
        }
    }
}
