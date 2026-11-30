package com.trueoneabove;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Mini Flarial / Atlas shard, found in chests. Crush it for one minute of the Protection of JayRSky:
 * 80% less damage, no fall, fire or drowning damage. No powers.
 */
public class ShardItem extends Item {
    public static final int DURATION = 1200;
    public final int kind;

    public ShardItem(int kind) {
        super(new Properties().rarity(Rarity.RARE).stacksTo(16));
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            player.addEffect(new MobEffectInstance(ModContent.PROTECTION.get(), DURATION, 0, false, true, true));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK,
                    SoundSource.PLAYERS, 1.2F, kind == 0 ? 1.3F : 0.9F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.PLAYERS, 0.8F, 1.6F);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            player.getCooldowns().addCooldown(this, 40);
            player.sendSystemMessage(Component.literal(kind == 0
                    ? "§c§oThe shard breaks: JayRSky shields you for one minute."
                    : "§9§oThe shard breaks: JayRSky shields you for one minute."));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(kind == 0 ? "§cA splinter of Flarial" : "§9A splinter of Atlas"));
        tip.add(Component.literal("§7Use: §bProtection of JayRSky§7 for 1 minute"));
        tip.add(Component.literal("§880% less damage, no fall / fire / drowning damage. No powers."));
    }
}
