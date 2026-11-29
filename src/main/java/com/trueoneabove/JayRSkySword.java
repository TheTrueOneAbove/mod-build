package com.trueoneabove;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/** Flarial / Atlas sword. With JayRSky armor on: hold use to draw back, release to cut the universe in half. */
public class JayRSkySword extends SwordItem {
    public static final int CHARGE = 8;
    public final int kind;

    public JayRSkySword(int kind) {
        // netherite sword plus 2%: 8.16 damage, 1.632 attack speed, 2072 uses
        super(JayRSkyGear.tier(kind), 3, JayRSkyGear.speed(-2.4F), new Properties().rarity(Rarity.EPIC).fireResistant());
        this.kind = kind;
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override public int getUseDuration(ItemStack stack) { return 72000; }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!UniverseCut.canCut(player) || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1,
                    SoundSource.PLAYERS, 0.8F, 1.6F);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int t = getUseDuration(stack) - remaining;
        if (level.isClientSide) {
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
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (level.isClientSide || !(user instanceof ServerPlayer sp)) return;
        if (getUseDuration(stack) - timeLeft < CHARGE) return;
        UniverseCut.perform(sp, kind, user.getUsedItemHand());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(kind == 0 ? "§cForged from Flarial" : "§9Forged from Atlas"));
        tip.add(Component.literal("§7Netherite, §a+2%§7 damage, speed and durability"));
        tip.add(Component.literal("§7With any Flarial / Atlas armor on:"));
        tip.add(Component.literal("§fHold use, then release to cut the universe in half."));
        tip.add(Component.literal("§8(Right Shift works too.) More armor, longer cut."));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(com.trueoneabove.client.SwordClient.EXTENSIONS);
    }
}
