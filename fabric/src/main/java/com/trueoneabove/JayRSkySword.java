package com.trueoneabove;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Flarial / Atlas sword. With JayRSky armor on: hold use to draw back, release to cut the universe in half. */
public class JayRSkySword extends Item {
    public static final int CHARGE = 8;
    public final int kind;

    public JayRSkySword(int kind) {
        // netherite sword plus 2%: 8.16 damage, 1.632 attack speed, 2072 uses
        super(ModContent.props().sword(JayRSkyGear.tier(kind), 3, JayRSkyGear.speed(-2.4F)).rarity(Rarity.EPIC).fireResistant());
        this.kind = kind;
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override public int getUseDuration(ItemStack stack, LivingEntity useUser) { return 72000; }

    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.NONE; }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!UniverseCut.canCut(player) || player.getCooldowns().isOnCooldown(stack)) return InteractionResult.PASS;
        player.startUsingItem(hand);
        if (!level.isClientSide()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1.value(),
                    SoundSource.PLAYERS, 0.8F, 1.6F);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int t = getUseDuration(stack, user) - remaining;
        if (level.isClientSide()) {
            if (t > 40) return;
            RandomSource r = user.getRandom();
            Vec3 look = user.getLookAngle();
            Vec3 hand = user.getEyePosition().add(look.scale(0.6)).add(0, 0.2, 0);
            ParticleOptions p = t >= CHARGE ? ParticleTypes.END_ROD : (kind == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.ELECTRIC_SPARK);
            for (int i = 0; i < (t >= CHARGE ? 1 : 2); i++) {
                double ax = r.nextGaussian(), ay = r.nextGaussian(), az = r.nextGaussian();
                double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6, d = 1.2 + r.nextDouble();
                ax /= len; ay /= len; az /= len;
                level.addParticle(p, hand.x + ax * d, hand.y + ay * d, hand.z + az * d, -ax * 0.15, -ay * 0.15, -az * 0.15);
            }
        } else if (t == CHARGE) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 1.5F, 2.0F);
        }
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (level.isClientSide() || !(user instanceof ServerPlayer sp)) return false;
        if (getUseDuration(stack, user) - timeLeft < CHARGE) return false;
        UniverseCut.perform(sp, kind, user.getUsedItemHand());
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext tipCtx, net.minecraft.world.item.component.TooltipDisplay tipDisplay, java.util.function.Consumer<Component> tip, TooltipFlag flag) {
        tip.accept(Component.literal(kind == 0 ? "§cForged from Flarial" : "§9Forged from Atlas"));
        tip.accept(Component.literal("§7Netherite, §a+2%§7 damage, speed and durability"));
        tip.accept(Component.literal("§7With any Flarial / Atlas armor on:"));
        tip.accept(Component.literal("§fHold use, then release to cut the universe in half."));
        tip.accept(Component.literal("§8(Right Shift works too.) More armor, longer cut."));
    }

}
