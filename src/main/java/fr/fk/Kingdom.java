package fr.fk;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Kingdom {
    public final String id;
    public final String name;
    public final NamedTextColor color;
    public final String code;
    public Location spawn;
    public Location heart;
    public int hp;
    public boolean playing;
    public boolean alive;
    public final Set<UUID> members = new HashSet<>();
    public Team team;
    public final List<Location> chests = new ArrayList<>();
    public final List<Location> brokenChests = new ArrayList<>();

    public Kingdom(String id, String name, NamedTextColor color, String code) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.code = code;
    }

    public String colored() {
        return code + name + "§r";
    }
}
