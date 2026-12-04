package com.trueoneabove.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class PlayerEvent extends Ev {
    private final Player player;
    public PlayerEvent(Player p) { player = p; }
    public Player getEntity() { return player; }

    public static class NameFormat extends PlayerEvent {
        private Component name;
        public NameFormat(Player p, Component n) { super(p); name = n; }
        public Component getDisplayname() { return name; }
        public void setDisplayname(Component n) { name = n; }
    }

    public static class TabListNameFormat extends PlayerEvent {
        private Component name;
        public TabListNameFormat(Player p, Component n) { super(p); name = n; }
        public Component getDisplayName() { return name; }
        public void setDisplayName(Component n) { name = n; }
    }

    public static class PlayerLoggedInEvent extends PlayerEvent { public PlayerLoggedInEvent(Player p) { super(p); } }
    public static class PlayerLoggedOutEvent extends PlayerEvent { public PlayerLoggedOutEvent(Player p) { super(p); } }

    public static class StartTracking extends PlayerEvent {
        private final Entity target;
        public StartTracking(Player p, Entity t) { super(p); target = t; }
        public Entity getTarget() { return target; }
    }
}
