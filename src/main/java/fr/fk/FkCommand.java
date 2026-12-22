package fr.fk;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class FkCommand implements CommandExecutor, TabCompleter {
    private final FallenKingdoms plugin;
    private final Game game;

    private static final List<String> PLAYER_CMDS = List.of("join", "leave", "status", "spawn", "hub", "help");
    private static final List<String> ADMIN_CMDS = List.of("start", "stop", "setbase", "setheart",
            "random", "add", "kick", "skipday", "reload", "mode", "addchest", "clearchests", "map", "portal", "reset", "backup");

    public FkCommand(FallenKingdoms plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    private void msg(CommandSender s, String m) {
        s.sendMessage(Game.c(m));
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("fk.admin")) return true;
        msg(s, "§cVous n'avez pas la permission.");
        return false;
    }

    private Kingdom kingdom(CommandSender s, String id) {
        Kingdom k = game.kingdoms.get(id.toLowerCase());
        if (k == null) msg(s, "§cRoyaume inconnu. Choix : rouge, bleu, vert, jaune.");
        return k;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "help" -> help(sender);
            case "join" -> {
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                if (args.length < 2) { msg(sender, "§e/fk join <rouge|bleu|vert|jaune>"); return true; }
                if (game.state != Game.State.LOBBY && !sender.hasPermission("fk.admin")) {
                    msg(sender, "§cLa partie a déjà commencé.");
                    return true;
                }
                Kingdom k = kingdom(sender, args[1]);
                if (k == null) return true;
                game.assign(p, k);
                msg(sender, "§aVous avez rejoint le royaume " + k.colored() + "§a.");
            }
            case "leave" -> {
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                if (game.state != Game.State.LOBBY && !sender.hasPermission("fk.admin")) {
                    msg(sender, "§cImpossible de quitter en pleine partie.");
                    return true;
                }
                game.unassign(p);
                msg(sender, "§eVous avez quitté votre royaume.");
            }
            case "status" -> status(sender);
            case "start" -> {
                if (!admin(sender)) return true;
                if (args.length >= 2 && (game.state == Game.State.LOBBY || game.state == Game.State.ENDED) && !game.setMode(args[1])) {
                    msg(sender, "§cMode inconnu. Choix : normal, rapide.");
                    return true;
                }
                String err = game.start();
                if (err != null) msg(sender, err);
            }
            case "stop" -> {
                if (!admin(sender)) return true;
                String err = game.stop();
                if (err != null) msg(sender, err);
            }
            case "setbase" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                if (args.length < 2) { msg(sender, "§e/fk setbase <royaume>"); return true; }
                Kingdom k = kingdom(sender, args[1]);
                if (k == null) return true;
                k.spawn = p.getLocation();
                game.save();
                msg(sender, "§aBase de " + k.colored() + " §adéfinie ici (zone de " + game.cfg("base-size", 30) + " x " + game.cfg("base-size", 30) + " blocs, centrée sur vous ; contour affiché en particules).");
            }
            case "setheart" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                if (args.length < 2) { msg(sender, "§e/fk setheart <royaume> (regardez le bloc cœur)"); return true; }
                Kingdom k = kingdom(sender, args[1]);
                if (k == null) return true;
                Block b = p.getTargetBlockExact(6);
                if (b == null || b.getType().isAir()) { msg(sender, "§cRegardez un bloc (à moins de 6 blocs)."); return true; }
                k.heart = b.getLocation();
                game.save();
                msg(sender, "§aCœur de " + k.colored() + " §adéfini sur " + b.getType().name() + ".");
            }
            case "addchest" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                if (args.length < 2) { msg(sender, "§e/fk addchest <royaume> (regardez un coffre)"); return true; }
                Kingdom k = kingdom(sender, args[1]);
                if (k == null) return true;
                Block b = p.getTargetBlockExact(6);
                if (b == null || !(b.getType() == Material.CHEST || b.getType() == Material.TRAPPED_CHEST
                        || b.getType() == Material.BARREL)) {
                    msg(sender, "§cRegardez un coffre ou un tonneau (à moins de 6 blocs).");
                    return true;
                }
                int n = game.addChest(k, b);
                if (n > 0) msg(sender, "§a" + n + " coffre(s) ajouté(s) à la salle des coffres de " + k.colored() + " §a(total : " + k.chests.size() + ").");
                else msg(sender, "§cCe coffre est déjà enregistré.");
            }
            case "clearchests" -> {
                if (!admin(sender)) return true;
                if (args.length < 2) { msg(sender, "§e/fk clearchests <royaume>"); return true; }
                Kingdom k = kingdom(sender, args[1]);
                if (k == null) return true;
                k.chests.clear();
                k.brokenChests.clear();
                game.save();
                msg(sender, "§eSalle des coffres de " + k.colored() + " §evidée.");
            }
            case "backup" -> {
                if (!admin(sender)) return true;
                if (game.state != Game.State.LOBBY) { msg(sender, "§cSauvegarde possible seulement hors partie (état « salon »)."); return true; }
                msg(sender, "§eSauvegarde de la map en cours...");
                String err = plugin.backupMap();
                msg(sender, err != null ? err : "§aSauvegarde faite : /fk reset confirm remettra la map exactement dans cet état.");
            }
            case "reset" -> {
                if (!admin(sender)) return true;
                boolean confirm = args.length >= 2 && args[1].equalsIgnoreCase("confirm");
                boolean withMap = !(args.length >= 3 && args[2].equalsIgnoreCase("sansmap"));
                if (!confirm) {
                    msg(sender, "§c⚠ /fk reset efface la partie ET remet la map dans l'état de la sauvegarde (constructions perdues).");
                    msg(sender, "§eConfirmez avec §f/fk reset confirm §e(ou §f/fk reset confirm sansmap §epour ne remettre à zéro que la partie).");
                    return true;
                }
                msg(sender, "§eRéinitialisation en cours, le serveur peut ramer...");
                String err = plugin.resetMap(game, withMap);
                msg(sender, err != null ? err : "§aTerminé : partie remise à zéro" + (withMap ? " et map restaurée" : "") + ". Faites /fk random puis /fk start pour recommencer.");
            }
            case "spawn" -> {
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                String err = game.goSpawn(p);
                if (err != null) msg(sender, err);
            }
            case "hub" -> {
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                String err = game.goHub(p);
                if (err != null) msg(sender, err);
            }
            case "portal" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                String sub = args.length >= 2 ? args[1].toLowerCase() : "";
                switch (sub) {
                    case "set" -> {
                        String err = game.buildPortal(p);
                        if (err != null) msg(sender, err);
                        else msg(sender, "§aPortail créé 4 blocs devant vous. Il téléporte au spawn de la map FK. Retour : /fk hub (vous ramène ici).");
                    }
                    case "remove" -> {
                        game.removePortal();
                        msg(sender, "§ePortail retiré.");
                    }
                    default -> msg(sender, "§e/fk portal <set|remove> §7(set : placez-vous 4 blocs devant l'emplacement voulu, face à lui)");
                }
            }
            case "map" -> {
                if (!admin(sender)) return true;
                String sub = args.length >= 2 ? args[1].toLowerCase() : "status";
                World w = game.mapWorld();
                switch (sub) {
                    case "generate", "rebuild" -> {
                        if (game.state == Game.State.RUNNING || game.state == Game.State.PAUSED) { msg(sender, "§cImpossible pendant une partie (/fk reset confirm pour recommencer)."); return true; }
                        boolean castle = args.length >= 3 && args[2].toLowerCase().startsWith("ch");
                        msg(sender, "§eConstruction en cours (~30 s), le serveur peut ramer...");
                        String err = sub.equals("generate") ? plugin.generateMap(game, castle) : plugin.rebuildMap(game, castle);
                        if (err != null) { msg(sender, err); return true; }
                        msg(sender, "§aTerminé : bases 25 x 25 " + (castle ? "avec château et cœur" : "simplement délimitées (sans château)")
                                + ", salles des coffres, cœurs et arène enregistrés.");
                        msg(sender, "§7Faites /fk map tp puis /fk random et /fk start.");
                    }
                    case "caves" -> {
                        msg(sender, "§6Une seule caverne immense s'étend sous toute la map, sans aucune entrée en surface : creusez vers le bas (ou TNT).");
                        if (sender instanceof Player p) {
                            int[] b = FkCaves.band(p.getLocation().getBlockX(), p.getLocation().getBlockZ());
                            if (b != null && b[2] == 0) msg(sender, "§7Sous vos pieds : caverne de y=" + (b[0] + 1) + " à y=" + b[1] + ".");
                            else msg(sender, "§7Ici : roche pleine (pilier, masse rocheuse ou bord de map).");
                        }
                    }
                    case "tp" -> {
                        if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                        if (w == null) { msg(sender, "§cMap non chargée (voir /fk map)."); return true; }
                        p.teleport(w.getSpawnLocation());
                        msg(sender, "§aTéléporté sur la map §f" + w.getName() + "§a.");
                    }
                    case "border" -> {
                        if (game.applyBorder()) msg(sender, "§aBordure appliquée : " + plugin.getConfig().getInt("map.size", 500) + " x " + plugin.getConfig().getInt("map.size", 500) + " blocs.");
                        else msg(sender, "§cMap non chargée.");
                    }
                    case "center" -> {
                        if (!(sender instanceof Player p)) { msg(sender, "§cJoueur uniquement."); return true; }
                        if (w == null || !p.getWorld().equals(w)) { msg(sender, "§cPlacez-vous au centre de la map (monde " + plugin.getConfig().getString("map.world", "?") + ")."); return true; }
                        game.setCenter(p.getLocation().getX(), p.getLocation().getZ());
                        game.applyBorder();
                        msg(sender, "§aCentre de la bordure défini ici et bordure appliquée.");
                    }
                    default -> {
                        String name = plugin.getConfig().getString("map.world", "(aucune)");
                        int size = plugin.getConfig().getInt("map.size", 500);
                        msg(sender, "§6Map : §f" + name + " §7- " + (w != null ? "§achargée" : "§cnon chargée (dossier absent ?)")
                                + " §7- bordure " + size + " x " + size
                                + " §7- centre §f" + (int) game.centerX() + ", " + (int) game.centerZ());
                        msg(sender, "§7/fk map tp | border | center");
                    }
                }
            }
            case "random" -> {
                if (!admin(sender)) return true;
                if (game.state != Game.State.LOBBY) { msg(sender, "§cUniquement avant la partie."); return true; }
                int n = 4;
                if (args.length >= 2) {
                    try { n = Math.max(2, Math.min(4, Integer.parseInt(args[1]))); } catch (NumberFormatException ignored) { }
                }
                List<Kingdom> pool = new ArrayList<>(game.kingdoms.values()).subList(0, n);
                List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
                players.removeIf(p -> game.getKingdom(p) != null);
                Collections.shuffle(players);
                for (Player p : players) {
                    Kingdom smallest = pool.get(0);
                    for (Kingdom k : pool) if (k.members.size() < smallest.members.size()) smallest = k;
                    game.assign(p, smallest);
                    p.sendMessage(Game.c("§aVous êtes dans le royaume " + smallest.colored() + "§a !"));
                }
                msg(sender, "§aJoueurs répartis dans " + n + " royaumes.");
            }
            case "add" -> {
                if (!admin(sender)) return true;
                if (args.length < 3) { msg(sender, "§e/fk add <joueur> <royaume>"); return true; }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) { msg(sender, "§cJoueur introuvable."); return true; }
                Kingdom k = kingdom(sender, args[2]);
                if (k == null) return true;
                game.assign(t, k);
                msg(sender, "§a" + t.getName() + " ajouté à " + k.colored() + "§a.");
            }
            case "kick" -> {
                if (!admin(sender)) return true;
                if (args.length < 2) { msg(sender, "§e/fk kick <joueur>"); return true; }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) { msg(sender, "§cJoueur introuvable."); return true; }
                game.unassign(t);
                msg(sender, "§e" + t.getName() + " retiré de son royaume.");
            }
            case "mode" -> {
                if (args.length < 2) {
                    msg(sender, "§7Mode actuel : §f" + game.modeName() + " §7(/fk mode <normal|rapide>)");
                    return true;
                }
                if (!admin(sender)) return true;
                if (game.state == Game.State.RUNNING || game.state == Game.State.PAUSED) { msg(sender, "§cImpossible de changer de mode pendant une partie (/fk reset confirm pour recommencer)."); return true; }
                if (!game.setMode(args[1])) { msg(sender, "§cMode inconnu. Choix : normal, rapide."); return true; }
                msg(sender, "§aMode défini : §f" + game.modeName() + " §7(PvP jour " + game.cfg("pvp-day", 2)
                        + ", Nether jour " + game.cfg("nether-day", 3) + ", assauts jour " + game.cfg("assault-day", 4)
                        + ", End jour " + game.cfg("end-day", 6) + ", " + game.cfg("day-length-minutes", 20) + " min/jour)");
            }
            case "skipday" -> {
                if (!admin(sender)) return true;
                if (game.state != Game.State.RUNNING) { msg(sender, "§cAucune partie en cours."); return true; }
                game.skipDay();
                msg(sender, "§aJour suivant dans quelques secondes.");
            }
            case "reload" -> {
                if (!admin(sender)) return true;
                plugin.reloadConfig();
                msg(sender, "§aConfig rechargée.");
            }
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender s) {
        msg(s, "§6§l-- Fallen Kingdoms --");
        msg(s, "§e/fk join <royaume> §7- rejoindre un royaume");
        msg(s, "§e/fk leave §7- quitter son royaume");
        msg(s, "§e/fk status §7- état de la partie");
        msg(s, "§e/fk spawn §7- aller au spawn de la map FK (sans portail)");
        msg(s, "§e/fk hub §7- retour au spawn du portail");
        if (s.hasPermission("fk.admin")) {
            msg(s, "§c/fk setbase <royaume> §7- spawn/base à votre position");
            msg(s, "§c/fk setheart <royaume> §7- (mode rapide) cœur = bloc que vous regardez");
            msg(s, "§c/fk addchest <royaume> §7- (mode normal) ajoute un coffre : la salle des coffres est détectée autour");
            msg(s, "§c/fk clearchests <royaume> §7- vide la salle des coffres");
            msg(s, "§c/fk random [2-4] §7- répartir les joueurs au hasard");
            msg(s, "§c/fk add <joueur> <royaume> | kick <joueur>");
            msg(s, "§c/fk mode <normal|rapide> §7- choisir le mode");
            msg(s, "§c/fk map [generate|rebuild] [zone|chateau] | tp | border | center §7- map 500x500");
            msg(s, "§c/fk portal <set|remove> §7- portail vers la map FK (là où vous êtes)");
            msg(s, "§c/fk start [mode] §7- lancer, ou reprendre après une pause");
            msg(s, "§c/fk stop §7- met la partie en pause (reprise : /fk start)");
            msg(s, "§c/fk backup | reset confirm §7- sauvegarder la map / tout recommencer (map restaurée)");
            msg(s, "§c/fk skipday | reload");
        }
    }

    private void status(CommandSender s) {
        msg(s, "§6§l-- Statut --");
        msg(s, "§7Mode : §f" + game.modeName());
        msg(s, "§7État : §f" + game.state + (game.state == Game.State.LOBBY ? "" : " §7- Jour §f" + game.day()));
        for (Kingdom k : game.kingdoms.values()) {
            String info = k.colored() + " §7: §f" + k.members.size() + " joueur(s)";
            if (game.state == Game.State.LOBBY || !k.playing) {
                info += " §7| base " + (k.spawn != null ? "§a✔" : "§c✘") + " §7cœur " + (k.heart != null ? "§a✔" : "§c✘") + " §7coffres §f" + k.chests.size();
            } else {
                info += k.alive ? (game.chestsMode() ? " §7| §6salle §f" + game.captureProgress(k) + "/" + game.captureSeconds() + " s" : " §7| §c❤ §f" + k.hp) : " §7| §8éliminé";
            }
            msg(s, info);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(PLAYER_CMDS);
            if (sender.hasPermission("fk.admin")) out.addAll(ADMIN_CMDS);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "join", "setbase", "setheart", "addchest", "clearchests" -> out.addAll(game.kingdoms.keySet());
                case "random" -> out.addAll(List.of("2", "3", "4"));
                case "mode", "start" -> out.addAll(List.of("normal", "rapide"));
                case "map" -> out.addAll(List.of("generate", "rebuild", "caves", "tp", "border", "center", "status"));
                case "portal" -> out.addAll(List.of("set", "remove"));
                case "reset" -> out.addAll(List.of("confirm"));
                case "add", "kick" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                default -> { }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("add")) {
            out.addAll(game.kingdoms.keySet());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("map")
                && (args[1].equalsIgnoreCase("generate") || args[1].equalsIgnoreCase("rebuild"))) {
            out.addAll(List.of("zone", "chateau"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("reset")) {
            out.add("sansmap");
        }
        String last = args[args.length - 1].toLowerCase();
        out.removeIf(s -> !s.toLowerCase().startsWith(last));
        return out;
    }
}
