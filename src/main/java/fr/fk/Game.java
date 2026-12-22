package fr.fk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Orientable;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Game {
    public enum State { LOBBY, RUNNING, PAUSED, ENDED }

    private final FallenKingdoms plugin;
    public final Map<String, Kingdom> kingdoms = new LinkedHashMap<>();
    public State state = State.LOBBY;
    public int elapsed = 0;
    public String mode = "normal";
    public Double centerX;
    public Double centerZ;
    public Location portal;
    public boolean portalAxisX = true;
    public Location hub;
    private BukkitTask portalTask;
    private BukkitTask outlineTask;
    private final Map<UUID, Long> portalCd = new HashMap<>();

    private BukkitTask task;
    private final Scoreboard board;
    private final Objective objective;
    private final List<String> lastLines = new ArrayList<>();
    private int lastDay = 0;
    private final File dataFile;
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private final Map<String, Long> lastAlert = new HashMap<>();

    public Game(FallenKingdoms plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.board = Bukkit.getScoreboardManager().getNewScoreboard();

        addKingdom("rouge", "Rouge", NamedTextColor.RED, "§c");
        addKingdom("bleu", "Bleu", NamedTextColor.BLUE, "§9");
        addKingdom("vert", "Vert", NamedTextColor.GREEN, "§a");
        addKingdom("jaune", "Jaune", NamedTextColor.YELLOW, "§e");

        this.objective = board.registerNewObjective("fk", Criteria.DUMMY,
                Component.text("Fallen Kingdoms", NamedTextColor.GOLD));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        load();
        for (Kingdom k : kingdoms.values()) {
            for (UUID u : k.members) {
                String n = Bukkit.getOfflinePlayer(u).getName();
                if (n != null) k.team.addEntry(n);
            }
        }
    }

    // ---------- utilitaires ----------
    public static Component c(String s) {
        return LegacyComponentSerializer.legacySection().deserialize(s);
    }

    public Scoreboard board() {
        return board;
    }

    private void addKingdom(String id, String name, NamedTextColor color, String code) {
        Kingdom k = new Kingdom(id, name, color, code);
        Team t = board.registerNewTeam(id);
        t.color(color);
        t.prefix(Component.text("[" + name + "] ", color));
        t.setAllowFriendlyFire(false);
        t.setCanSeeFriendlyInvisibles(true);
        k.team = t;
        kingdoms.put(id, k);
    }

    public void broadcast(String s) {
        Bukkit.broadcast(c(s));
    }

    private void soundAll(Sound sound) {
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), sound, 1f, 1f);
    }

    private void titleAll(String main, String sub) {
        Title t = Title.title(c(main), c(sub),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600)));
        for (Player p : Bukkit.getOnlinePlayers()) p.showTitle(t);
    }

    public int cfg(String key, int def) {
        String path = "modes." + mode + "." + key;
        if (plugin.getConfig().contains(path)) return plugin.getConfig().getInt(path, def);
        return plugin.getConfig().getInt(key, def);
    }

    public boolean setMode(String m) {
        m = m.toLowerCase();
        if (!m.equals("normal") && !m.equals("rapide")) return false;
        this.mode = m;
        save();
        return true;
    }

    public String cfgStr(String key, String def) {
        return plugin.getConfig().getString("modes." + mode + "." + key, def);
    }

    public boolean chestsMode() {
        String o = cfgStr("objective", "heart");
        return o.equalsIgnoreCase("chestroom") || o.equalsIgnoreCase("chests");
    }

    public boolean heartMode() {
        return !chestsMode();
    }

    public double centerX() {
        return centerX != null ? centerX : plugin.getConfig().getDouble("map.center-x", 0);
    }

    public double centerZ() {
        return centerZ != null ? centerZ : plugin.getConfig().getDouble("map.center-z", 0);
    }

    public void setCenter(double x, double z) {
        centerX = x;
        centerZ = z;
        save();
    }

    public World mapWorld() {
        String name = plugin.getConfig().getString("map.world", "");
        return (name == null || name.isBlank()) ? null : Bukkit.getWorld(name);
    }

    public boolean applyBorder() {
        World w = mapWorld();
        if (w == null) return false;
        WorldBorder b = w.getWorldBorder();
        b.setCenter(centerX(), centerZ());
        b.setSize(plugin.getConfig().getInt("map.size", 500));
        return true;
    }

    public String modeName() {
        return mode.equals("rapide") ? "FK Rapide" : "FK Normal";
    }

    // ---------- phases ----------
    public int dayLenSeconds() {
        return Math.max(10, cfg("day-length-minutes", 20) * 60);
    }

    public int day() {
        return state == State.LOBBY ? 0 : elapsed / dayLenSeconds() + 1;
    }

    public boolean pvp() { return day() >= cfg("pvp-day", 2); }
    public boolean nether() { return day() >= cfg("nether-day", 3); }
    public boolean assault() { return day() >= cfg("assault-day", 4); }
    public boolean end() { return day() >= cfg("end-day", 6); }

    public void skipDay() {
        int len = dayLenSeconds();
        elapsed = (elapsed / len + 1) * len;
    }

    // ---------- royaumes & joueurs ----------
    public Kingdom getKingdom(Player p) {
        for (Kingdom k : kingdoms.values()) if (k.members.contains(p.getUniqueId())) return k;
        return null;
    }

    public Kingdom getKingdom(UUID u) {
        for (Kingdom k : kingdoms.values()) if (k.members.contains(u)) return k;
        return null;
    }

    public void assign(Player p, Kingdom k) {
        unassign(p);
        k.members.add(p.getUniqueId());
        k.team.addEntry(p.getName());
        p.displayName(c(k.code + p.getName()));
        save();
    }

    public void unassign(Player p) {
        for (Kingdom k : kingdoms.values()) {
            if (k.members.remove(p.getUniqueId())) {
                k.team.removeEntry(p.getName());
            }
        }
        p.displayName(null);
        save();
    }

    private static boolean sameBlock(Location a, Location b) {
        return a.getWorld() != null && a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    public Kingdom heartAt(Location l) {
        for (Kingdom k : kingdoms.values()) {
            if (k.heart != null && sameBlock(k.heart, l)) return k;
        }
        return null;
    }

    /** Base = carré (25 x 25 par défaut) centré sur le spawn du royaume, sur toute la hauteur. */
    public Kingdom atBase(Location l) {
        int size = Math.max(2, cfg("base-size", 30));
        int lo = size / 2;          // 30 -> 15 blocs avant le centre
        int hi = (size - 1) / 2;    // 30 -> 14 blocs après (30 blocs au total)
        for (Kingdom k : kingdoms.values()) {
            if (k.spawn == null || k.spawn.getWorld() == null) continue;
            if (!k.spawn.getWorld().equals(l.getWorld())) continue;
            int dx = l.getBlockX() - k.spawn.getBlockX();
            int dz = l.getBlockZ() - k.spawn.getBlockZ();
            if (dx >= -lo && dx <= hi && dz >= -lo && dz <= hi) return k;
        }
        return null;
    }

    // ---------- cycle de partie ----------
    public String start() {
        if (state == State.RUNNING) return "§cUne partie est déjà en cours.";
        if (state == State.PAUSED) {
            state = State.RUNNING;
            lastDay = day();
            broadcast("§a▶ La partie reprend (jour " + day() + ") !");
            soundAll(Sound.EVENT_RAID_HORN);
            save();
            return null;
        }
        List<Kingdom> active = new ArrayList<>();
        for (Kingdom k : kingdoms.values()) if (!k.members.isEmpty()) active.add(k);
        if (active.size() < 2) return "§cIl faut au moins 2 royaumes avec des joueurs (/fk join, /fk random).";
        for (Kingdom k : active) {
            if (k.spawn == null) return "§cLe royaume " + k.colored() + " §cn'a pas de base (/fk setbase " + k.id + ").";
            if (chestsMode()) {
                int maxDepth = cfg("chest-room-max-depth", 20);
                for (Location c : k.chests) {
                    int depth = k.spawn.getBlockY() - c.getBlockY();
                    if (depth < 1 || depth > maxDepth) {
                        return "§cLa salle des coffres de " + k.colored() + " §cdoit être enterrée : de 1 à " + maxDepth + " blocs sous le spawn (règle FK).";
                    }
                }
            } else if (k.heart == null) {
                return "§cLe royaume " + k.colored() + " §cn'a pas de cœur (/fk setheart " + k.id + ").";
            }
        }
        plugin.ensureBackup();
        applyBorder();
        int maxHp = cfg("heart-hp", 100);
        for (Kingdom k : kingdoms.values()) {
            k.playing = active.contains(k);
            k.alive = k.playing;
            k.hp = maxHp;
            k.brokenChests.clear();
        }
        elapsed = 0;
        lastDay = 0;
        state = State.RUNNING;
        capProgress.clear();
        capBy.clear();
        boolean clear = plugin.getConfig().getBoolean("clear-inventory-on-start", true);
        for (Kingdom k : active) {
            for (UUID u : k.members) {
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                p.setGameMode(GameMode.SURVIVAL);
                if (clear) p.getInventory().clear();
                for (PotionEffect ef : p.getActivePotionEffects()) p.removePotionEffect(ef.getType());
                p.setHealth(20.0);
                p.setFoodLevel(20);
                p.setSaturation(20f);
                p.teleport(k.spawn);
            }
        }
        titleAll("§6§l" + modeName(), "§eQue la guerre commence !");
        broadcast("§6Mode : §f" + modeName() + " §7(PvP jour " + cfg("pvp-day", 2) + ", Nether jour " + cfg("nether-day", 3)
                + ", assauts jour " + cfg("assault-day", 4) + ", End jour " + cfg("end-day", 6) + ")");
        broadcast("§6Objectif : §f" + (chestsMode() ? "toute l'équipe dans la salle des coffres ennemie pendant " + captureSeconds() + " s (capture)" : "détruire le cœur ennemi"));
        soundAll(Sound.ENTITY_ENDER_DRAGON_GROWL);
        return null;
    }

    /** Met la partie en pause (reprise avec /fk start) ; après une partie terminée, retourne au salon. */
    public String stop() {
        if (state == State.RUNNING) {
            state = State.PAUSED;
            capProgress.clear();
            capBy.clear();
            save();
            broadcast("§e⏸ La partie est en pause (jour " + day() + "). Reprise avec §f/fk start§e.");
            return null;
        }
        if (state == State.PAUSED) {
            return "§eLa partie est déjà en pause : /fk start pour reprendre, /fk reset confirm pour tout recommencer.";
        }
        if (state == State.ENDED) {
            toLobby();
            broadcast("§eLa partie est terminée : retour au salon.");
            return null;
        }
        return "§cAucune partie en cours.";
    }

    /** Retour au salon : données de la partie effacées (équipes et bases conservées). */
    public void toLobby() {
        state = State.LOBBY;
        capProgress.clear();
        capBy.clear();
        elapsed = 0;
        lastDay = 0;
        for (Kingdom k : kingdoms.values()) {
            k.playing = false;
            k.alive = false;
            k.hp = 0;
            k.brokenChests.clear();
            for (UUID u : k.members) {
                Player p = Bukkit.getPlayer(u);
                if (p != null && p.getGameMode() == GameMode.SPECTATOR) p.setGameMode(GameMode.SURVIVAL);
            }
        }
        save();
    }

    /** Remise à zéro complète de la partie : les salles de coffres posées par les équipes sont aussi oubliées. */
    public void resetGame() {
        for (Kingdom k : kingdoms.values()) k.chests.clear();
        toLobby();
    }

    public void reloadData() {
        load();
    }

    private void announceDay(int d) {
        broadcast("§6§l══════ Jour " + d + " ══════");
        if (d == cfg("pvp-day", 2)) { broadcast("§c⚔ Le PvP est activé !"); soundAll(Sound.EVENT_RAID_HORN); }
        if (d == cfg("nether-day", 3)) broadcast("§5Le Nether est maintenant ouvert.");
        if (d == cfg("assault-day", 4)) {
            if (chestsMode()) {
                broadcast("§4§lLes assauts commencent ! §cCapturez la salle des coffres ennemie : toute votre équipe dedans pendant " + captureSeconds() + " s !");
                for (Kingdom k : kingdoms.values()) {
                    if (k.playing && k.alive && k.chests.isEmpty()) {
                        broadcast("§e⚠ " + k.colored() + " §en'a pas de salle des coffres : elle sera capturée sur son spawn !");
                    }
                }
                titleAll("§4Assauts !", "§cLes salles des coffres sont vulnérables");
            } else {
                broadcast("§4§lLes assauts commencent ! §cFrappez le cœur ennemi (clic gauche) !");
                titleAll("§4Assauts !", "§cLes cœurs sont vulnérables");
            }
            soundAll(Sound.ENTITY_WITHER_SPAWN);
        }
        if (d == cfg("end-day", 6)) broadcast("§dL'End est maintenant ouvert.");
    }

    // ---------- contour des bases (particules) ----------
    private Color dustColor(Kingdom k) {
        switch (k.id) {
            case "rouge": return Color.fromRGB(230, 40, 40);
            case "bleu": return Color.fromRGB(60, 90, 255);
            case "vert": return Color.fromRGB(40, 200, 70);
            default: return Color.fromRGB(240, 220, 40);
        }
    }

    private void outlineTick() {
        if (!plugin.getConfig().getBoolean("base-outline", true)) return;
        int size = Math.max(2, cfg("base-size", 30));
        int lo = size / 2;
        int hi = (size - 1) / 2;
        for (Kingdom k : kingdoms.values()) {
            if (k.spawn == null || k.spawn.getWorld() == null) continue;
            World w = k.spawn.getWorld();
            List<Player> near = new ArrayList<>();
            for (Player p : w.getPlayers()) {
                if (Math.abs(p.getLocation().getX() - k.spawn.getX()) < 70
                        && Math.abs(p.getLocation().getZ() - k.spawn.getZ()) < 70) near.add(p);
            }
            if (near.isEmpty()) continue;
            Particle.DustOptions dust = new Particle.DustOptions(dustColor(k), 1.6f);
            int cx = k.spawn.getBlockX();
            int cz = k.spawn.getBlockZ();
            for (int i = -lo; i <= hi; i += 2) {
                outlinePoint(w, near, dust, cx + i, cz - lo);
                outlinePoint(w, near, dust, cx + i, cz + hi);
                outlinePoint(w, near, dust, cx - lo, cz + i);
                outlinePoint(w, near, dust, cx + hi, cz + i);
            }
        }
    }

    private void outlinePoint(World w, List<Player> near, Particle.DustOptions dust, int x, int z) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return;
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        double[] heights = {1.3, 2.4};
        for (double dy : heights) {
            Location loc = new Location(w, x + 0.5, y + dy, z + 0.5);
            for (Player p : near) p.spawnParticle(Particle.DUST, loc, 1, 0, 0, 0, 0, dust);
        }
    }

    // ---------- monde FK / portail ----------
    /** Les règles et le scoreboard FK ne s'appliquent que dans le monde de la map (si map.world est défini). */
    public boolean inFkWorld(World w) {
        String name = plugin.getConfig().getString("map.world", "");
        if (name == null || name.isBlank()) return true;
        return w != null && (w.getName().equals(name)
                || w.getName().equals(name + "_nether") || w.getName().equals(name + "_the_end"));
    }

    private Block pb(World w, boolean axisX, int bx, int bz, int o, int d, int y) {
        return w.getBlockAt(axisX ? bx + o : bx + d, y, axisX ? bz + d : bz + o);
    }

    public String buildPortal(Player p) {
        if (mapWorld() == null) return "§cLa map FK n'est pas chargée : faites d'abord /fk map generate.";
        BlockFace f = p.getFacing();
        boolean axisX = f == BlockFace.NORTH || f == BlockFace.SOUTH;
        World pw = p.getWorld();
        int bx = p.getLocation().getBlockX() + f.getModX() * 4;
        int bz = p.getLocation().getBlockZ() + f.getModZ() * 4;
        int y0 = p.getLocation().getBlockY();

        for (int o = -3; o <= 3; o++) {
            for (int d = -3; d <= 3; d++) {
                pb(pw, axisX, bx, bz, o, d, y0 - 1).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                for (int y = y0; y <= y0 + 6; y++) pb(pw, axisX, bx, bz, o, d, y).setType(Material.AIR, false);
            }
        }
        for (int o = -2; o <= 2; o++) {
            for (int y = y0 - 1; y <= y0 + 4; y++) {
                boolean edge = Math.abs(o) == 2 || y == y0 - 1 || y == y0 + 4;
                if (edge) pb(pw, axisX, bx, bz, o, 0, y).setType(Material.CRYING_OBSIDIAN, false);
            }
        }
        for (int o = -1; o <= 1; o++) {
            for (int y = y0; y <= y0 + 3; y++) {
                pb(pw, axisX, bx, bz, o, 0, y).setType(Material.AIR, false); // intérieur vide : effet de particules, pas de portail du Nether
            }
        }
        int[] sides = {-3, 3};
        for (int s : sides) {
            for (int y = y0; y <= y0 + 3; y++) pb(pw, axisX, bx, bz, s, 0, y).setType(Material.PURPUR_PILLAR, false);
            pb(pw, axisX, bx, bz, s, 0, y0 + 4).setType(Material.SEA_LANTERN, false);
        }
        portal = new Location(pw, bx, y0, bz);
        portalAxisX = axisX;
        hub = p.getLocation().clone();
        save();
        return null;
    }

    public void removePortal() {
        if (portal == null || portal.getWorld() == null) {
            portal = null;
            return;
        }
        World pw = portal.getWorld();
        int bx = portal.getBlockX();
        int bz = portal.getBlockZ();
        int y0 = portal.getBlockY();
        for (int o = -1; o <= 1; o++) {
            for (int y = y0; y <= y0 + 3; y++) pb(pw, portalAxisX, bx, bz, o, 0, y).setType(Material.AIR, false);
        }
        portal = null;
        save();
    }

    public boolean nearPortal(Location l) {
        return portal != null && l.getWorld() != null && l.getWorld().equals(portal.getWorld())
                && l.distanceSquared(portal) < 36;
    }

    private boolean inPortal(Location l) {
        if (portal == null || l.getWorld() == null || !l.getWorld().equals(portal.getWorld())) return false;
        double dx = l.getX() - (portal.getBlockX() + 0.5);
        double dz = l.getZ() - (portal.getBlockZ() + 0.5);
        double dy = l.getY() - portal.getBlockY();
        double along = portalAxisX ? dx : dz;
        double depth = portalAxisX ? dz : dx;
        return Math.abs(along) <= 1.8 && Math.abs(depth) <= 0.75 && dy >= -0.5 && dy <= 4;
    }

    private void portalTick() {
        if (portal == null || portal.getWorld() == null) return;
        if (!portal.getWorld().getPlayers().isEmpty()) {
            double ox = portalAxisX ? 1.0 : 0.1;
            double oz = portalAxisX ? 0.1 : 1.0;
            Location c = portal.clone().add(0.5, 2.0, 0.5);
            portal.getWorld().spawnParticle(Particle.PORTAL, c, 30, ox, 1.4, oz, 0.3);
            portal.getWorld().spawnParticle(Particle.REVERSE_PORTAL, c, 8, ox, 1.4, oz, 0.05);
        }
        World fk = mapWorld();
        for (Player p : portal.getWorld().getPlayers()) {
            if (!inPortal(p.getLocation())) continue;
            long now = System.currentTimeMillis();
            Long last = portalCd.get(p.getUniqueId());
            if (last != null && now - last < 3000) continue;
            portalCd.put(p.getUniqueId(), now);
            if (fk == null) {
                p.sendActionBar(c("§cLa map Fallen Kingdoms n'est pas chargée."));
                continue;
            }
            if (state == State.RUNNING && !p.hasPermission("fk.admin")) {
                p.sendActionBar(c("§cUne partie de Fallen Kingdoms est en cours."));
                continue;
            }
            Location dest = fk.getSpawnLocation().clone().add(0.5, 0, 0.5);
            p.teleport(dest);
            p.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.showTitle(Title.title(c("§5§lFallen Kingdoms"), c("§dBienvenue sur la map"),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(500))));
        }
    }

    /** Téléportation directe au spawn de la map FK (sans portail). */
    public String goSpawn(Player p) {
        World fk = mapWorld();
        if (fk == null) return "§cLa map Fallen Kingdoms n'est pas chargée.";
        if (state == State.RUNNING && !p.hasPermission("fk.admin")) return "§cUne partie de Fallen Kingdoms est en cours.";
        p.teleport(fk.getSpawnLocation().clone().add(0.5, 0, 0.5));
        return null;
    }

    public String goHub(Player p) {
        if (hub == null || hub.getWorld() == null) return "§cAucun hub défini (un admin doit faire /fk portal set).";
        Kingdom k = getKingdom(p);
        if (state == State.RUNNING && k != null && k.alive && !p.hasPermission("fk.admin")) {
            return "§cImpossible de quitter en pleine partie.";
        }
        p.teleport(hub);
        return null;
    }

    // ---------- capture de la salle des coffres (règle FK de Siphano) ----------
    private final Map<String, Integer> capProgress = new HashMap<>();
    private final Map<String, String> capBy = new HashMap<>();

    public int captureSeconds() {
        return Math.max(5, cfg("capture-seconds", 60));
    }

    public int captureProgress(Kingdom k) {
        return capProgress.getOrDefault(k.id, 0);
    }

    /** La salle est détectée automatiquement : boîte englobant les coffres enregistrés + une marge. */
    public boolean inChestRoom(Kingdom k, Location l) {
        if (l.getWorld() == null) return false;
        if (k.chests.isEmpty()) {
            // pas de salle construite : la capture se fait autour du spawn du royaume
            if (k.spawn == null || !l.getWorld().equals(k.spawn.getWorld())) return false;
            return Math.abs(l.getBlockX() - k.spawn.getBlockX()) <= 3
                    && Math.abs(l.getBlockZ() - k.spawn.getBlockZ()) <= 3
                    && l.getBlockY() >= k.spawn.getBlockY() - 1 && l.getBlockY() <= k.spawn.getBlockY() + 4;
        }
        int m = cfg("chest-room-margin", 2);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Location c : k.chests) {
            if (!l.getWorld().equals(c.getWorld())) return false;
            minX = Math.min(minX, c.getBlockX());
            minY = Math.min(minY, c.getBlockY());
            minZ = Math.min(minZ, c.getBlockZ());
            maxX = Math.max(maxX, c.getBlockX());
            maxY = Math.max(maxY, c.getBlockY());
            maxZ = Math.max(maxZ, c.getBlockZ());
        }
        return l.getBlockX() >= minX - m && l.getBlockX() <= maxX + m
                && l.getBlockZ() >= minZ - m && l.getBlockZ() <= maxZ + m
                && l.getBlockY() >= minY - 1 && l.getBlockY() <= maxY + 5;
    }

    private void captureTick() {
        if (!chestsMode() || !assault()) {
            capProgress.clear();
            capBy.clear();
            return;
        }
        int need = captureSeconds();
        boolean noDef = plugin.getConfig().getBoolean("capture-require-no-defenders", true);
        for (Kingdom d : kingdoms.values()) {
            if (!d.playing || !d.alive) continue;
            Map<String, Integer> inside = new HashMap<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getGameMode() != GameMode.SURVIVAL) continue;
                Kingdom pk = getKingdom(p);
                if (pk == null || !pk.alive) continue;
                if (inChestRoom(d, p.getLocation())) inside.merge(pk.id, 1, Integer::sum);
            }
            int defIn = inside.getOrDefault(d.id, 0);
            Kingdom winner = null;
            int cands = 0;
            for (Kingdom a : kingdoms.values()) {
                if (a == d || !a.playing || !a.alive) continue;
                int aliveOnline = 0;
                for (UUID u : a.members) {
                    Player ap = Bukkit.getPlayer(u);
                    if (ap != null && ap.getGameMode() == GameMode.SURVIVAL) aliveOnline++;
                }
                int in = inside.getOrDefault(a.id, 0);
                if (aliveOnline > 0 && in == aliveOnline && !(noDef && defIn > 0)) {
                    winner = a;
                    cands++;
                }
            }
            String prev = capBy.get(d.id);
            if (cands == 1) {
                if (!winner.id.equals(prev)) {
                    capBy.put(d.id, winner.id);
                    capProgress.put(d.id, 0);
                    broadcast("§c⚠ " + winner.colored() + " §ccapture la salle des coffres de " + d.colored() + " §c! Défendez-la !");
                }
                int prog = capProgress.getOrDefault(d.id, 0) + 1;
                capProgress.put(d.id, prog);
                Component bar = c("§c⚔ Capture de la salle de " + d.colored() + " §f" + prog + "/" + need + " s");
                Player any = null;
                for (UUID u : winner.members) {
                    Player ap = Bukkit.getPlayer(u);
                    if (ap != null) {
                        ap.sendActionBar(bar);
                        if (any == null) any = ap;
                    }
                }
                for (UUID u : d.members) {
                    Player dp = Bukkit.getPlayer(u);
                    if (dp != null) dp.sendActionBar(bar);
                }
                if (prog >= need) {
                    capProgress.remove(d.id);
                    capBy.remove(d.id);
                    destroy(d, winner, any, d.chests.isEmpty() ? d.spawn : d.chests.get(0));
                }
            } else if (prev != null) {
                broadcast("§aLa capture de la salle des coffres de " + d.colored() + " §aa été interrompue !");
                capBy.remove(d.id);
                capProgress.remove(d.id);
            }
        }
    }

    // ---------- salle des coffres ----------
    private boolean isBroken(Kingdom k, Location c) {
        for (Location b : k.brokenChests) if (sameBlock(b, c)) return true;
        return false;
    }

    public int chestsLeft(Kingdom k) {
        int n = 0;
        for (Location c : k.chests) if (!isBroken(k, c)) n++;
        return n;
    }

    public Kingdom chestAt(Location l) {
        if (!chestsMode()) return null;
        for (Kingdom k : kingdoms.values()) {
            for (Location c : k.chests) {
                if (sameBlock(c, l) && !isBroken(k, c)) return k;
            }
        }
        return null;
    }

    public int addChest(Kingdom k, Block b) {
        List<Block> list = new ArrayList<>();
        list.add(b);
        Material t = b.getType();
        if (t == Material.CHEST || t == Material.TRAPPED_CHEST) {
            BlockFace[] faces = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
            for (BlockFace f : faces) {
                Block r = b.getRelative(f);
                if (r.getType() == t) list.add(r);
            }
        }
        int added = 0;
        for (Block x : list) {
            boolean exists = false;
            for (Kingdom o : kingdoms.values()) {
                for (Location c : o.chests) if (sameBlock(c, x.getLocation())) exists = true;
            }
            if (exists) continue;
            k.chests.add(x.getLocation());
            added++;
        }
        save();
        return added;
    }

    public void removeChest(Kingdom k, Location l) {
        k.chests.removeIf(c -> sameBlock(c, l));
        save();
    }

    public void chestDestroyed(Kingdom k, Location at, Player by) {
        k.brokenChests.add(at.getBlock().getLocation());
        int left = chestsLeft(k);
        Kingdom killer = getKingdom(by);
        broadcast("§6▣ Un coffre du royaume " + k.colored() + " §6a été détruit ! §7(restants : §f" + left + "§7)");
        for (UUID u : k.members) {
            Player d = Bukkit.getPlayer(u);
            if (d != null) d.playSound(d.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
        }
        if (left <= 0) destroy(k, killer, by, at);
    }

    // ---------- coeur ----------
    public void hitHeart(Player p, Kingdom target) {
        if (state != State.RUNNING) {
            p.sendActionBar(c("§cLa partie n'est pas en cours."));
            return;
        }
        Kingdom own = getKingdom(p);
        if (own == null || !own.alive) return;
        if (own == target) {
            p.sendActionBar(c("§cC'est votre propre cœur !"));
            return;
        }
        if (!target.alive) return;
        if (!assault()) {
            p.sendActionBar(c("§cAssauts interdits avant le jour " + cfg("assault-day", 4) + " (jour actuel : " + day() + ")"));
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastHit.get(p.getUniqueId());
        if (last != null && now - last < 250) return;
        lastHit.put(p.getUniqueId(), now);

        target.hp--;
        Location loc = target.heart.clone().add(0.5, 0.5, 0.5);
        loc.getWorld().playSound(loc, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.5f);
        loc.getWorld().spawnParticle(Particle.CRIT, loc, 15, 0.4, 0.4, 0.4, 0.2);
        p.sendActionBar(c(target.colored() + " §c❤ §f" + target.hp));

        long a = lastAlert.getOrDefault(target.id, 0L);
        if (now - a > 15000) {
            lastAlert.put(target.id, now);
            Title t = Title.title(c("§c⚠ Votre cœur est attaqué !"), c(own.colored() + " §eattaque votre base"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400)));
            for (UUID u : target.members) {
                Player d = Bukkit.getPlayer(u);
                if (d != null) {
                    d.showTitle(t);
                    d.playSound(d.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
                }
            }
        }
        if (target.hp <= 0) destroy(target, own, p, null);
    }

    private void destroy(Kingdom k, Kingdom killer, Player by, Location at) {
        k.alive = false;
        k.hp = 0;
        Location loc = (at != null ? at : k.heart).clone().add(0.5, 0.5, 0.5);
        loc.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, loc, 3);
        loc.getWorld().playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
        if (heartMode() && k.heart != null) k.heart.getBlock().setType(Material.AIR);
        String who = (killer != null ? killer.colored() : "§7un admin") + (by != null ? " §c(" + by.getName() + ")" : "");
        broadcast("§4☠ §cLe royaume " + k.colored() + " §cest tombé, détruit par " + who + " §c!");
        for (UUID u : k.members) {
            Player m = Bukkit.getPlayer(u);
            if (m != null) {
                m.setGameMode(GameMode.SPECTATOR);
                m.sendMessage(c("§cVotre cœur a été détruit. Vous êtes éliminé."));
            }
        }
        checkWin();
    }

    private void checkWin() {
        List<Kingdom> alive = new ArrayList<>();
        for (Kingdom k : kingdoms.values()) if (k.playing && k.alive) alive.add(k);
        if (alive.size() > 1) return;
        state = State.ENDED;
        save();
        if (alive.size() == 1) {
            Kingdom w = alive.get(0);
            broadcast("§6§l★ Le royaume " + w.colored() + " §6§lremporte la partie ! ★");
            titleAll("§6§lVictoire !", w.colored());
            soundAll(Sound.UI_TOAST_CHALLENGE_COMPLETE);
        } else {
            broadcast("§eAucun royaume ne survit. Partie terminée.");
        }
    }

    // ---------- scoreboard ----------
    public void startTicker() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        portalTask = Bukkit.getScheduler().runTaskTimer(plugin, this::portalTick, 10L, 5L);
        outlineTask = Bukkit.getScheduler().runTaskTimer(plugin, this::outlineTick, 40L, 20L);
    }

    public void stopTicker() {
        if (task != null) task.cancel();
        if (portalTask != null) portalTask.cancel();
        if (outlineTask != null) outlineTask.cancel();
    }

    private void tick() {
        if (state == State.RUNNING) {
            elapsed++;
            int d = day();
            if (d != lastDay) {
                lastDay = d;
                announceDay(d);
            }
            captureTick();
            if (elapsed % 30 == 0) save();
        }
        updateBoard();
    }

    private String flag(boolean on, int day) {
        return on ? "§aON" : "§cJour " + day;
    }

    private void updateBoard() {
        for (String s : lastLines) board.resetScores(s);
        lastLines.clear();
        List<String> l = new ArrayList<>();
        if (state == State.LOBBY) {
            l.add("§eEn attente...");
            l.add("§7Mode : §f" + modeName());
            l.add(" ");
            for (Kingdom k : kingdoms.values()) l.add(k.code + "■ " + k.name + " §7: §f" + k.members.size());
            l.add(" ");
            l.add("§7PvP : §fjour " + cfg("pvp-day", 2));
            l.add("§7Nether : §fjour " + cfg("nether-day", 3));
            l.add("§7Assauts : §fjour " + cfg("assault-day", 4));
            l.add("§7End : §fjour " + cfg("end-day", 6));
            l.add(" ");
            l.add("§7/fk join <royaume>");
        } else {
            int sec = elapsed % dayLenSeconds();
            l.add("§6" + modeName() + (state == State.PAUSED ? " §e⏸ PAUSE" : ""));
            l.add("§7Jour §f" + day() + " §7- §f" + String.format("%02d:%02d", sec / 60, sec % 60));
            l.add(" ");
            for (Kingdom k : kingdoms.values()) {
                if (!k.playing) continue;
                if (k.alive) l.add(k.code + "■ " + k.name + (chestsMode() ? (captureProgress(k) > 0 ? " §c⚔ §f" + captureProgress(k) + "s" : " §6▣") : " §c❤ §f" + k.hp));
                else l.add("§8§m" + k.name);
            }
            l.add(" ");
            l.add("§7PvP : " + flag(pvp(), cfg("pvp-day", 2)));
            l.add("§7Nether : " + flag(nether(), cfg("nether-day", 3)));
            l.add("§7Assauts : " + flag(assault(), cfg("assault-day", 4)));
            l.add("§7End : " + flag(end(), cfg("end-day", 6)));
            if (state == State.ENDED) {
                l.add(" ");
                l.add("§6Partie terminée");
            }
        }
        int n = l.size();
        for (int i = 0; i < n; i++) {
            String line = l.get(i) + "§r".repeat(i);
            lastLines.add(line);
            objective.getScore(line).setScore(n - i);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (inFkWorld(p.getWorld())) {
                if (p.getScoreboard() != board) p.setScoreboard(board);
            } else if (p.getScoreboard() == board) {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
        }
    }

    // ---------- sauvegarde ----------
    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("mode", mode);
        y.set("game.state", state == State.RUNNING ? "PAUSED" : state.name());
        y.set("game.elapsed", elapsed);
        y.set("map.center-x", centerX);
        y.set("map.center-z", centerZ);
        y.set("portal.loc", portal);
        y.set("portal.axis", portalAxisX ? "x" : "z");
        y.set("portal.hub", hub);
        for (Kingdom k : kingdoms.values()) {
            String p = "kingdoms." + k.id;
            y.set(p + ".spawn", k.spawn);
            y.set(p + ".heart", k.heart);
            y.set(p + ".chests", k.chests);
            y.set(p + ".playing", k.playing);
            y.set(p + ".alive", k.alive);
            y.set(p + ".hp", k.hp);
            y.set(p + ".broken", k.brokenChests);
            List<String> m = new ArrayList<>();
            for (UUID u : k.members) m.add(u.toString());
            y.set(p + ".members", m);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Impossible de sauvegarder data.yml : " + e.getMessage());
        }
    }

    private void load() {
        if (!dataFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        String m = y.getString("mode", "normal");
        this.mode = m.equals("rapide") ? "rapide" : "normal";
        if (y.contains("map.center-x")) this.centerX = y.getDouble("map.center-x");
        if (y.contains("map.center-z")) this.centerZ = y.getDouble("map.center-z");
        this.portal = y.getLocation("portal.loc");
        this.portalAxisX = !"z".equals(y.getString("portal.axis", "x"));
        this.hub = y.getLocation("portal.hub");
        if ("PAUSED".equals(y.getString("game.state", "LOBBY"))) {
            this.state = State.PAUSED; // une partie interrompue reprend avec /fk start
            this.elapsed = y.getInt("game.elapsed", 0);
            this.lastDay = day();
        } else {
            this.state = State.LOBBY;
            this.elapsed = 0;
        }
        for (Kingdom k : kingdoms.values()) {
            String p = "kingdoms." + k.id;
            k.spawn = y.getLocation(p + ".spawn");
            k.heart = y.getLocation(p + ".heart");
            k.chests.clear();
            for (Object o : y.getList(p + ".chests", new ArrayList<>())) {
                if (o instanceof Location lo) k.chests.add(lo);
            }
            if (state == State.PAUSED) {
                k.playing = y.getBoolean(p + ".playing");
                k.alive = y.getBoolean(p + ".alive");
                k.hp = y.getInt(p + ".hp");
                k.brokenChests.clear();
                for (Object o : y.getList(p + ".broken", new ArrayList<>())) {
                    if (o instanceof Location lo) k.brokenChests.add(lo);
                }
            }
            for (String s : y.getStringList(p + ".members")) {
                try {
                    k.members.add(UUID.fromString(s));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }
}
