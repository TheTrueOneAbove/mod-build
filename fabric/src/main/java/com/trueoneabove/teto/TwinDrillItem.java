package com.trueoneabove.teto;

import com.trueoneabove.ModContent;
import com.trueoneabove.Wonderland;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;


/** Teto's twin drills: use them to drill your way into YuyoUru, and again to drill back home. */
public class TwinDrillItem extends Item {
    public TwinDrillItem() { super(ModContent.props().rarity(Rarity.EPIC).stacksTo(1).fireResistant()); }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        ServerLevel here = sp.level();
        ServerLevel dest = ModContent.isYuyoUru(here) ? here.getServer().overworld() : here.getServer().getLevel(ModContent.YUYOURU);
        if (dest == null) {
            sp.sendSystemMessage(Component.literal("§cYuyoUru is missing from this world."));
            return InteractionResult.FAIL;
        }
        here.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.2F, 1.4F);
        here.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.25F, 1.6F);
        sp.getCooldowns().addCooldown(stack, 100);
        Wonderland.send(sp, dest);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext tipCtx, net.minecraft.world.item.component.TooltipDisplay tipDisplay, java.util.function.Consumer<Component> tip, TooltipFlag flag) {
        tip.accept(Component.literal("§dUse: drill into YuyoUru, Teto's own world."));
        tip.accept(Component.literal("§8Use it there to drill back home."));
    }
}
