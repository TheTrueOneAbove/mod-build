package com.trueoneabove;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/** Flarial / Atlas: hold use to channel, then hold the Power of JayRSky for one minute. */
public class PowerItem extends Item {
    public static final int FLARIAL = 0, ATLAS = 1;
    public static final int USE_TICKS = 32;
    public final int kind;

    public PowerItem(int kind) {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
        this.kind = kind;
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override public int getUseDuration(ItemStack stack) { return USE_TICKS; }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.PLAYERS, 1.2F, kind == FLARIAL ? 1.3F : 0.9F);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int t = USE_TICKS - remaining;
        if (level.isClientSide) {
            RandomSource r = user.getRandom();
            ParticleOptions accent = kind == FLARIAL ? ParticleTypes.SMALL_FLAME : ParticleTypes.ELECTRIC_SPARK;
            double cx = user.getX(), cy = user.getY() + user.getBbHeight() + 0.4, cz = user.getZ();
            int n = 1 + t / 10;
            for (int i = 0; i < n; i++) {
                double ax = r.nextGaussian(), ay = r.nextGaussian() * 0.6, az = r.nextGaussian();
                double len = Math.sqrt(ax * ax + ay * ay + az * az) + 1e-6;
                double d = 2.2 + r.nextDouble();
                ax /= len; ay /= len; az /= len;
                level.addParticle(i == 0 ? accent : ParticleTypes.END_ROD,
                        cx + ax * d, cy + ay * d, cz + az * d, -ax * 0.2, -ay * 0.2, -az * 0.2);
            }
        } else if (t % 4 == 0) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 1.0F, 0.6F + 1.2F * t / USE_TICKS);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide && user instanceof ServerPlayer sp) {
            Powers.grant(sp, kind);
            sp.awardStat(Stats.ITEM_USED.get(this));
            if (!sp.getAbilities().instabuild) stack.shrink(1);
            sp.getCooldowns().addCooldown(ModContent.FLARIAL.get(), 100);
            sp.getCooldowns().addCooldown(ModContent.ATLAS.get(), 100);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(kind == FLARIAL ? "§cA shard of Flarial" : "§9The weight of Atlas"));
        tip.add(Component.literal("§7Hold use to channel it. Grants the §bPower of JayRSky§7"));
        tip.add(Component.literal("§7for §e1 minute§7: a lesser TheTrueOneAbove."));
        tip.add(Component.literal("§8Jump + Right Shift: The Will of JayRSky (1 chunk)"));
        tip.add(Component.literal("§8Strength II · Resistance II · Speed · Regeneration · Jump"));
        tip.add(Component.literal("§8Craft its armor and sword to cut the universe in half."));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(com.trueoneabove.client.PowerItemClient.EXTENSIONS);
    }
}
