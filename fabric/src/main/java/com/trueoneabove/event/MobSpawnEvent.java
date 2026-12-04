package com.trueoneabove.event;

import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ServerLevelAccessor;

public class MobSpawnEvent extends Ev {
    public static class FinalizeSpawn extends MobSpawnEvent {
        private final Mob mob;
        private final ServerLevelAccessor level;
        private final EntitySpawnReason reason;
        public FinalizeSpawn(Mob m, ServerLevelAccessor l, EntitySpawnReason r) { mob = m; level = l; reason = r; }
        public Mob getEntity() { return mob; }
        public ServerLevelAccessor getLevel() { return level; }
        public EntitySpawnReason getSpawnType() { return reason; }
    }
}
