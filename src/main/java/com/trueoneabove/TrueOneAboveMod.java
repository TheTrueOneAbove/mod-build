package com.trueoneabove;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.joml.Vector3f;

import java.util.function.Supplier;

@Mod(TrueOneAboveMod.MODID)
public class TrueOneAboveMod {
    public static final String MODID = "trueoneabove";
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel PACKET_HANDLER = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public TrueOneAboveMod() {
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
        PACKET_HANDLER.registerMessage(0, BlackFlashPacket.class,
                BlackFlashPacket::encode, BlackFlashPacket::decode, BlackFlashPacket::handle);
    }

    public static class BlackFlashPacket {
        public BlackFlashPacket() {}

        public static void encode(BlackFlashPacket msg, FriendlyByteBuf buffer) {}

        public static BlackFlashPacket decode(FriendlyByteBuf buffer) { return new BlackFlashPacket(); }

        public static void handle(BlackFlashPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;
                ServerLevel level = player.serverLevel();

                Vec3 eyePos = player.getEyePosition();
                Vec3 lookVec = player.getLookAngle().scale(8.0D);
                Vec3 endPos = eyePos.add(lookVec);
                AABB searchBox = player.getBoundingBox().expandTowards(lookVec).inflate(1.0D);

                EntityHitResult hitResult = ProjectileUtil.getEntityHitResult(
                        player, eyePos, endPos, searchBox,
                        entity -> !entity.isSpectator() && entity.isPickable() && entity != player, 64.0D
                );

                Vec3 effectPos;
                if (hitResult != null && hitResult.getEntity() instanceof LivingEntity target) {
                    effectPos = target.position().add(0, target.getBbHeight() / 2.0, 0);
                    target.hurt(level.damageSources().genericKill(), 10000.0F);
                    if (target.isAlive()) {
                        Vec3 kb = player.getLookAngle().scale(3.5D);
                        target.setDeltaMovement(kb.x, 0.8D, kb.z);
                        target.hurtMarked = true;
                    }
                } else {
                    effectPos = eyePos.add(player.getLookAngle().scale(3.0D));
                }

                DustParticleOptions blackDust = new DustParticleOptions(new Vector3f(0.0f, 0.0f, 0.0f), 3.0f);
                DustParticleOptions redDust = new DustParticleOptions(new Vector3f(0.9f, 0.0f, 0.1f), 3.0f);

                level.sendParticles(blackDust, effectPos.x, effectPos.y, effectPos.z, 100, 0.8, 0.8, 0.8, 0.1);
                level.sendParticles(redDust, effectPos.x, effectPos.y, effectPos.z, 80, 1.0, 1.0, 1.0, 0.2);
                level.sendParticles(ParticleTypes.FLASH, effectPos.x, effectPos.y, effectPos.z, 3, 0, 0, 0, 0);

                level.playSound(null, effectPos.x, effectPos.y, effectPos.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 2.0F, 0.5F);
                level.playSound(null, effectPos.x, effectPos.y, effectPos.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5F, 0.8F);
                level.playSound(null, effectPos.x, effectPos.y, effectPos.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.0F, 1.2F);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
