package com.trueoneabove.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class BlockEvent extends Ev {
    public static class BreakEvent extends BlockEvent {
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;
        private final Player player;
        public BreakEvent(Level l, BlockPos p, BlockState s, Player pl) { level = l; pos = p; state = s; player = pl; }
        public Level getLevel() { return level; }
        public BlockPos getPos() { return pos; }
        public BlockState getState() { return state; }
        public Player getPlayer() { return player; }
    }
}
