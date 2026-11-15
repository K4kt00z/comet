package dev.comet.client.config;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

public class FriendManager {
    private final Set<String> friends = new TreeSet<>();

    public boolean add(String name) { return friends.add(name.toLowerCase(Locale.ROOT)); }
    public boolean remove(String name) { return friends.remove(name.toLowerCase(Locale.ROOT)); }
    public void clear() { friends.clear(); }
    public boolean isFriend(String name) { return friends.contains(name.toLowerCase(Locale.ROOT)); }

    public boolean isFriend(Entity entity) {
        return entity instanceof Player p && isFriend(p.getGameProfile().getName());
    }

    public Set<String> getAll() { return Collections.unmodifiableSet(friends); }
}
