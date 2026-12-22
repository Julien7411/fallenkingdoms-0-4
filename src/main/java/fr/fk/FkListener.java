package fr.fk;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.inventory.EquipmentSlot;

public class FkListener implements Listener {
    private final FallenKingdoms plugin;
    private final Game game;

    public FkListener(FallenKingdoms plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    private boolean bypass(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("fk.admin");
    }

    private boolean lightOrSign(Material m) {
        return m == Material.TORCH || m == Material.WALL_TORCH
                || m == Material.SOUL_TORCH || m == Material.SOUL_WALL_TORCH
                || m == Material.REDSTONE_TORCH || m == Material.REDSTONE_WALL_TORCH
                || Tag.SIGNS.isTagged(m);
    }

    /**
     * Règles de pose/casse façon FK de Siphano :
     * - hors partie : bases verrouillées pour tout le monde ;
     * - chez soi : on construit librement ;
     * - hors de toute base : seulement TNT, torches, panneaux, seaux d'eau/lave ;
     * - dans une base ennemie : jamais de casse à la main (explosifs uniquement) ;
     *   on n'y pose que torches, panneaux et TNT (TNT à partir du jour des assauts), pas d'eau/lave.
     */
    private boolean denyBuild(Player p, Location l, boolean placing, Material placed) {
        Kingdom base = game.atBase(l);
        if (base == null) {
            if (!placing || game.state != Game.State.RUNNING || !game.inFkWorld(l.getWorld())) return false;
            if (game.getKingdom(p) == null) return false;
            return !(placed == Material.TNT || lightOrSign(placed) || placed == Material.CRAFTING_TABLE
                    || placed == Material.WATER || placed == Material.LAVA);
        }
        if (game.state != Game.State.RUNNING) return true;
        if (game.getKingdom(p) == base) return false;
        if (placing) {
            if (placed == Material.TNT) return !game.assault();
            return !lightOrSign(placed);
        }
        return true;
    }

    private void denyMsg(Player p, boolean placing, Material placed) {
        int day = game.cfg("assault-day", 4);
        String m;
        if (game.state != Game.State.RUNNING) m = "§cLes bases sont protégées en dehors des parties.";
        else if (placing && game.atBase(p.getLocation()) == null) m = "§cHors de votre base, vous ne pouvez poser que : TNT, torches, panneaux, tables de craft, seaux d'eau/lave.";
        else if (placing && placed == Material.TNT) m = "§cLa TNT est autorisée à partir du jour " + day + ".";
        else if (placing) m = "§cDans une base ennemie, seules la TNT (assauts), les torches et les panneaux sont autorisés.";
        else m = "§cUne base ennemie ne se détruit qu'avec des explosifs (TNT, creepers) à partir du jour " + day + ".";
        p.sendActionBar(Game.c(m));
    }

    private boolean protectedBlock(Block b) {
        if (game.heartAt(b.getLocation()) != null || game.chestAt(b.getLocation()) != null) return true;
        return (game.state != Game.State.RUNNING || !game.assault()) && game.atBase(b.getLocation()) != null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) return;
        Block b = e.getBlock();
        Kingdom chest = game.chestAt(b.getLocation());
        if (chest != null) {
            boolean ownRoom = game.getKingdom(p) == chest;
            boolean editable = ownRoom && game.state != Game.State.ENDED
                    && !(game.state == Game.State.RUNNING && game.assault());
            if (editable) {
                // une équipe peut déplacer sa propre salle des coffres jusqu'aux assauts
                game.removeChest(chest, b.getLocation());
                p.sendActionBar(Game.c("§eCoffre retiré de votre salle des coffres."));
                return;
            }
            e.setCancelled(true);
            p.sendActionBar(Game.c("§cLes coffres ne se cassent pas : capturez la salle (toute l'équipe dedans)."));
            return;
        }
        if (game.heartMode() && game.heartAt(b.getLocation()) != null) {
            e.setCancelled(true);
            p.sendActionBar(Game.c("§cLe cœur s'attaque par clic gauche pendant les assauts."));
            return;
        }
        if (denyBuild(p, b.getLocation(), false, null)) {
            e.setCancelled(true);
            denyMsg(p, false, null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) return;
        Material placed = e.getBlockPlaced().getType();
        if (denyBuild(p, e.getBlock().getLocation(), true, placed)) {
            e.setCancelled(true);
            denyMsg(p, true, placed);
        }
    }

    /** Un coffre posé sous terre dans sa propre base rejoint automatiquement la salle des coffres du royaume. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChestPlaced(BlockPlaceEvent e) {
        if (!game.chestsMode()) return;
        Material m = e.getBlockPlaced().getType();
        if (m != Material.CHEST && m != Material.TRAPPED_CHEST && m != Material.BARREL) return;
        Player p = e.getPlayer();
        Kingdom own = game.getKingdom(p);
        if (own == null || own.spawn == null || game.state == Game.State.ENDED) return;
        Location l = e.getBlockPlaced().getLocation();
        if (game.atBase(l) != own) return;
        int max = game.cfg("chest-room-max-depth", 20);
        int depth = own.spawn.getBlockY() - l.getBlockY();
        if (depth < 1 || depth > max) {
            p.sendActionBar(Game.c("§eCe coffre n'est pas dans la salle des coffres : elle doit être sous terre (1 à " + max + " blocs sous le spawn)."));
            return;
        }
        if (game.state == Game.State.RUNNING && game.assault()) {
            p.sendActionBar(Game.c("§cLa salle des coffres ne peut plus être modifiée une fois les assauts commencés."));
            return;
        }
        int n = game.addChest(own, e.getBlockPlaced());
        if (n > 0) p.sendActionBar(Game.c("§a▣ Coffre ajouté à la salle des coffres de votre royaume (" + own.chests.size() + ")."));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) return;
        Material liquid = e.getBucket() == Material.LAVA_BUCKET ? Material.LAVA : Material.WATER;
        if (denyBuild(p, e.getBlock().getLocation(), true, liquid)) {
            e.setCancelled(true);
            denyMsg(p, true, liquid);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        Player p = e.getPlayer();
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            Kingdom ch = game.chestAt(b.getLocation());
            if (ch != null && game.state == Game.State.RUNNING && !game.assault()
                    && game.getKingdom(p) != ch && !bypass(p)) {
                e.setCancelled(true);
                p.sendActionBar(Game.c("§cCoffre protégé jusqu'au jour " + game.cfg("assault-day", 4) + "."));
            }
            return;
        }
        if (e.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!game.heartMode()) return;
        Kingdom k = game.heartAt(b.getLocation());
        if (k == null) return;
        if (bypass(p)) return;
        e.setCancelled(true);
        game.hitHeart(p, k);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        if (!game.inFkWorld(victim.getWorld())) return;
        Player damager = null;
        if (e.getDamager() instanceof Player pl) {
            damager = pl;
        } else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player shooter) {
            damager = shooter;
        }
        if (damager == null || damager.equals(victim)) return;
        if (game.state != Game.State.RUNNING) {
            e.setCancelled(true);
            return;
        }
        if (!game.pvp()) {
            e.setCancelled(true);
            damager.sendActionBar(Game.c("§cPvP activé au jour " + game.cfg("pvp-day", 2) + "."));
            return;
        }
        Kingdom a = game.getKingdom(damager);
        Kingdom b = game.getKingdom(victim);
        if (a != null && a == b) e.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(this::protectedBlock);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(this::protectedBlock);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Kingdom k = game.getKingdom(p);
        if (k == null || k.spawn == null || game.state == Game.State.LOBBY) return;
        e.setRespawnLocation(k.spawn);
        if ((game.state == Game.State.RUNNING || game.state == Game.State.PAUSED) && k.playing && !k.alive) {
            Bukkit.getScheduler().runTask(plugin, () -> p.setGameMode(GameMode.SPECTATOR));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (game.inFkWorld(p.getWorld())) p.setScoreboard(game.board());
        Kingdom k = game.getKingdom(p);
        if (k == null) return;
        k.team.addEntry(p.getName());
        p.displayName(Game.c(k.code + p.getName()));
        if ((game.state == Game.State.RUNNING || game.state == Game.State.PAUSED) && k.playing && !k.alive) {
            p.setGameMode(GameMode.SPECTATOR);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getCause() != TeleportCause.ENDER_PEARL) return;
        if (game.state != Game.State.RUNNING || e.getTo() == null) return;
        Player p = e.getPlayer();
        if (bypass(p)) return;
        Kingdom base = game.atBase(e.getTo());
        if (base != null && game.getKingdom(p) != base) {
            e.setCancelled(true);
            p.sendActionBar(Game.c("§cLes perles de l'Ender sont interdites pour entrer dans une base ennemie."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player p = e.getPlayer();
        if (game.nearPortal(p.getLocation())) {
            e.setCancelled(true);
            return;
        }
        if (!game.inFkWorld(p.getWorld())) return;
        TeleportCause c = e.getCause();
        if (game.state == Game.State.RUNNING) {
            if (c == TeleportCause.NETHER_PORTAL && !game.nether()) {
                e.setCancelled(true);
                p.sendActionBar(Game.c("§5Le Nether ouvre au jour " + game.cfg("nether-day", 3) + "."));
                return;
            }
            if (c == TeleportCause.END_PORTAL && !game.end()) {
                e.setCancelled(true);
                p.sendActionBar(Game.c("§dL'End ouvre au jour " + game.cfg("end-day", 6) + "."));
                return;
            }
        }
        // dimensions de la map (ex. FK9 / FK9_nether / FK9_the_end) : on relie les portails entre eux
        String base = plugin.getConfig().getString("map.world", "");
        if (base == null || base.isBlank()) return;
        World main = Bukkit.getWorld(base);
        World nether = Bukkit.getWorld(base + "_nether");
        World end = Bukkit.getWorld(base + "_the_end");
        World from = p.getWorld();
        Location f = e.getFrom();
        if (c == TeleportCause.NETHER_PORTAL) {
            if (from.equals(main) && nether != null) {
                e.setTo(new Location(nether, f.getX() / 8, f.getY(), f.getZ() / 8));
            } else if (from.equals(nether) && main != null) {
                e.setTo(new Location(main, f.getX() * 8, f.getY(), f.getZ() * 8));
            }
        } else if (c == TeleportCause.END_PORTAL && from.equals(main) && end != null) {
            makeEndPlatform(end);
            e.setTo(new Location(end, 100.5, 50, 0.5));
        }
    }

    private void makeEndPlatform(World end) {
        for (int x = 98; x <= 102; x++) {
            for (int z = -2; z <= 2; z++) {
                end.getBlockAt(x, 49, z).setType(Material.OBSIDIAN, false);
                for (int y = 50; y <= 52; y++) end.getBlockAt(x, y, z).setType(Material.AIR, false);
            }
        }
    }
}
