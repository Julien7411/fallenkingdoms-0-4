package fr.fk;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class FallenKingdoms extends JavaPlugin {
    private Game game;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadMapWorld(); // avant Game : les bases sont dans ce monde
        game = new Game(this);
        FkCommand cmd = new FkCommand(this, game);
        PluginCommand pc = getCommand("fk");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        getServer().getPluginManager().registerEvents(new FkListener(this, game), this);
        game.startTicker();
        game.applyBorder();
        getLogger().info("FallenKingdoms active.");
    }

    public World loadMapWorld() {
        String name = getConfig().getString("map.world", "");
        if (name == null || name.isBlank()) return null;
        World w = Bukkit.getWorld(name);
        if (w == null) {
            File dir = new File(Bukkit.getWorldContainer(), name);
            if (!dir.isDirectory()) {
                getLogger().warning("Map introuvable : dossier '" + name + "' absent a la racine du serveur.");
                return null;
            }
            WorldCreator wc = new WorldCreator(name);
            if (new File(dir, "fk_generated.txt").exists()) {
                wc.generator(new FkChunkGenerator()).biomeProvider(new FkBiomeProvider()).generateStructures(false);
            }
            w = wc.createWorld();
        }
        // dimensions de la map (ex. FK9_nether, FK9_the_end), si leurs dossiers sont présents
        loadDimension(name + "_nether", World.Environment.NETHER);
        loadDimension(name + "_the_end", World.Environment.THE_END);
        return w;
    }

    private void loadDimension(String name, World.Environment env) {
        if (Bukkit.getWorld(name) != null) return;
        File dir = new File(Bukkit.getWorldContainer(), name);
        if (!dir.isDirectory()) return;
        new WorldCreator(name).environment(env).createWorld();
        getLogger().info("Dimension de la map chargée : " + name);
    }

    /** Génère la map 500x500 (monde neuf) et enregistre bases, coeurs et coffres. Retourne un message d'erreur ou null. */
    public String generateMap(Game game, boolean castle) {
        String name = getConfig().getString("map.world", "");
        if (name == null || name.isBlank()) return "§cmap.world est vide dans config.yml.";
        File dir = new File(Bukkit.getWorldContainer(), name);
        if (Bukkit.getWorld(name) != null || dir.exists()) {
            return "§cUn monde ou dossier '" + name + "' existe déjà. Changez map.world dans config.yml ou supprimez ce dossier.";
        }
        World w = new WorldCreator(name)
                .generator(new FkChunkGenerator())
                .biomeProvider(new FkBiomeProvider())
                .generateStructures(false)
                .createWorld();
        if (w == null) return "§cImpossible de créer le monde.";
        try {
            Files.writeString(new File(w.getWorldFolder(), "fk_generated.txt").toPath(), "fk map v1");
        } catch (IOException e) {
            getLogger().warning("Marqueur de map non écrit : " + e.getMessage());
        }
        new MapBuilder(w, game).build(castle);
        game.setCenter(0, 0);
        game.applyBorder();
        return null;
    }

    /** Reconstruit bases/arène sur une map déjà générée par le plugin (ex. pour retirer les châteaux). */
    public String rebuildMap(Game game, boolean castle) {
        World w = game.mapWorld();
        if (w == null) return "§cLa map n'est pas chargée.";
        if (!new File(w.getWorldFolder(), "fk_generated.txt").exists()) {
            return "§cCette map n'a pas été générée par le plugin : reconstruction refusée.";
        }
        new MapBuilder(w, game).build(castle);
        game.applyBorder();
        return null;
    }

    // ---------- sauvegarde / réinitialisation de la map ----------
    private File backupRoot() {
        return new File(getDataFolder(), "backups/" + getConfig().getString("map.world", "map"));
    }

    public boolean hasBackup() {
        String[] content = backupRoot().list();
        return content != null && content.length > 0;
    }

    private List<String> mapFolders() {
        String name = getConfig().getString("map.world", "");
        List<String> out = new ArrayList<>();
        if (name == null || name.isBlank()) return out;
        for (String n : new String[]{name, name + "_nether", name + "_the_end"}) {
            if (new File(Bukkit.getWorldContainer(), n).isDirectory()) out.add(n);
        }
        return out;
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (Stream<Path> st = Files.walk(root)) {
            List<Path> all = st.sorted(Comparator.reverseOrder()).toList();
            for (Path p : all) Files.delete(p);
        }
    }

    private static void copyTree(Path src, Path dst) throws IOException {
        try (Stream<Path> st = Files.walk(src)) {
            for (Path p : (Iterable<Path>) st::iterator) {
                if (p.getFileName() != null && p.getFileName().toString().equals("session.lock")) continue;
                Path target = dst.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    /** Copie la map (monde + Nether + End) dans plugins/FallenKingdoms/backups. Retourne une erreur ou null. */
    public String backupMap() {
        List<String> folders = mapFolders();
        if (folders.isEmpty()) return "§cAucun dossier de map à sauvegarder (vérifiez map.world dans config.yml).";
        for (String n : folders) {
            World w = Bukkit.getWorld(n);
            if (w != null) w.save();
        }
        try {
            Path root = backupRoot().toPath();
            deleteTree(root);
            for (String n : folders) copyTree(new File(Bukkit.getWorldContainer(), n).toPath(), root.resolve(n));
        } catch (IOException | RuntimeException e) {
            return "§cSauvegarde impossible : " + e.getMessage();
        }
        return null;
    }

    /** Sauvegarde automatique au premier /fk start : c'est l'état "du début" auquel /fk reset revient. */
    public void ensureBackup() {
        if (hasBackup() || mapFolders().isEmpty()) return;
        Bukkit.broadcast(Game.c("§eSauvegarde de la map (une seule fois, avant la première partie)..."));
        String err = backupMap();
        if (err != null) getLogger().warning("Sauvegarde automatique échouée : " + err);
    }

    /** Remet la partie à zéro et, si withMap, restaure la map depuis la sauvegarde. Retourne une erreur ou null. */
    public String resetMap(Game game, boolean withMap) {
        if (!withMap) {
            game.resetGame();
            return null;
        }
        if (!hasBackup()) {
            return "§cAucune sauvegarde de la map. Faites /fk backup quand la map est intacte (hors partie), ou /fk reset confirm sansmap pour ne remettre à zéro que la partie.";
        }
        String name = getConfig().getString("map.world", "");
        File root = backupRoot();
        List<String> names = new ArrayList<>();
        for (String n : new String[]{name, name + "_nether", name + "_the_end"}) {
            if (new File(root, n).isDirectory()) names.add(n);
        }
        // 1) sortir tous les joueurs des mondes de la map
        Location out = (game.hub != null && game.hub.getWorld() != null && !names.contains(game.hub.getWorld().getName()))
                ? game.hub : Bukkit.getWorlds().get(0).getSpawnLocation();
        for (String n : names) {
            World w = Bukkit.getWorld(n);
            if (w == null) continue;
            for (Player p : new ArrayList<>(w.getPlayers())) p.teleport(out);
        }
        game.resetGame(); // enregistre l'état (équipes, bases) tant que les mondes sont encore chargés
        // 2) décharger, supprimer, restaurer
        for (String n : names) {
            World w = Bukkit.getWorld(n);
            if (w != null && !Bukkit.unloadWorld(w, false)) {
                return "§cImpossible de décharger le monde " + n + " (un joueur est-il encore dedans ?).";
            }
        }
        try {
            for (String n : names) {
                Path dst = new File(Bukkit.getWorldContainer(), n).toPath();
                deleteTree(dst);
                copyTree(new File(root, n).toPath(), dst);
            }
        } catch (IOException | RuntimeException e) {
            return "§cRestauration impossible : " + e.getMessage();
        }
        // 3) recharger les mondes et les positions (bases, hub...) avec les nouveaux mondes
        loadMapWorld();
        game.reloadData();
        game.applyBorder();
        return null;
    }

    @Override
    public void onDisable() {
        if (game != null) {
            game.stopTicker();
            game.save();
        }
    }
}
