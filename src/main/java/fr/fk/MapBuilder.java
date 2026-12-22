package fr.fk;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Ladder;

/** Construit 4 chateaux (avec salle des coffres + coeur), une arene centrale et des chemins. */
public class MapBuilder {
    private static final int G = FkTerrain.PLATEAU;

    private final World w;
    private final Game game;

    public MapBuilder(World w, Game game) {
        this.w = w;
        this.game = game;
    }

    private void set(int x, int y, int z, Material m) {
        w.getBlockAt(x, y, z).setType(m, false);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    set(x, y, z, m);
                }
            }
        }
    }

    private void ring(int cx, int cz, int r, int y, Material m) {
        for (int i = -r; i <= r; i++) {
            set(cx + i, y, cz - r, m);
            set(cx + i, y, cz + r, m);
            set(cx - r, y, cz + i, m);
            set(cx + r, y, cz + i, m);
        }
    }

    /** castle = true : châteaux + cœur ; false : bases simplement délimitées (25 x 25). */
    public void build(boolean castle) {
        String[] ids = {"rouge", "bleu", "vert", "jaune"};
        Material[] colors = {Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE};
        for (int i = 0; i < 4; i++) {
            int[] s = FkTerrain.SITES[i];
            if (castle) buildCastle(game.kingdoms.get(ids[i]), s[0], s[1], colors[i]);
            else buildZone(game.kingdoms.get(ids[i]), s[0], s[1], colors[i]);
        }
        buildArena();
        for (int i = 0; i < 4; i++) {
            int[] s = FkTerrain.SITES[i];
            int sx = s[0] < 0 ? 1 : -1;
            int gx = s[0] + sx * (castle ? 10 : 16);
            pathX(gx + sx, 0, s[1]);
            pathZ(s[1], 0, 0);
        }
        w.setSpawnLocation(0, G + 1, 18);
        game.save();
    }

    private void buildCastle(Kingdom k, int cx, int cz, Material team) {
        // dégager la zone puis poser le sol
        fill(cx - 14, G + 1, cz - 14, cx + 14, G + 20, cz + 14, Material.AIR);
        fill(cx - 10, G, cz - 10, cx + 10, G, cz + 10, Material.STONE_BRICKS);

        // remparts
        for (int y = G + 1; y <= G + 7; y++) ring(cx, cz, 10, y, Material.STONE_BRICKS);
        ring(cx, cz, 10, G + 5, team);
        for (int i = -10; i <= 10; i += 2) {
            set(cx + i, G + 8, cz - 10, Material.STONE_BRICKS);
            set(cx + i, G + 8, cz + 10, Material.STONE_BRICKS);
            set(cx - 10, G + 8, cz + i, Material.STONE_BRICKS);
            set(cx + 10, G + 8, cz + i, Material.STONE_BRICKS);
        }

        // tours d'angle
        int[][] corners = {{-10, -10}, {10, -10}, {-10, 10}, {10, 10}};
        for (int[] c : corners) tower(cx + c[0], cz + c[1], team);

        // porte (côté centre de la map)
        int sx = cx < 0 ? 1 : -1;
        int gx = cx + sx * 10;
        fill(gx, G + 1, cz - 1, gx, G + 4, cz + 1, Material.AIR);

        // piliers + lanternes
        int[] off = {-6, 6};
        for (int dx : off) {
            for (int dz : off) {
                fill(cx + dx, G + 1, cz + dz, cx + dx, G + 4, cz + dz, Material.PURPUR_PILLAR);
                set(cx + dx, G + 5, cz + dz, Material.LANTERN);
            }
        }

        // piédestal + coeur
        fill(cx - 1, G + 1, cz - 1, cx + 1, G + 1, cz + 1, team);
        set(cx, G + 2, cz, Material.CRYING_OBSIDIAN);

        // pas de salle des coffres préconstruite : chaque équipe construit la sienne (coffres posés sous terre dans sa base)
        k.chests.clear();
        k.brokenChests.clear();

        // enregistrement dans la partie
        k.spawn = new Location(w, cx + 0.5, G + 1, cz + 6.5);
        k.heart = new Location(w, cx, G + 2, cz);
    }

    /** Base "vrai FK" : juste délimitée (25 x 25), un petit socle pour le cœur, salle des coffres scellée dessous. */
    private void buildZone(Kingdom k, int cx, int cz, Material team) {
        int size = Math.max(2, game.cfg("base-size", 30));
        int lo = size / 2;
        int hi = (size - 1) / 2;
        int clr = lo + 2;
        // nettoyer d'éventuels restes (ancien château) et remettre un sol d'herbe
        fill(cx - clr, G + 1, cz - clr, cx + clr, G + 20, cz + clr, Material.AIR);
        fill(cx - clr, G, cz - clr, cx + clr, G, cz + clr, Material.GRASS_BLOCK);
        fill(cx - clr, G - 3, cz - clr, cx + clr, G - 1, cz + clr, Material.DIRT);

        // délimitation (30 x 30) : ligne pointillée de la couleur du royaume + 4 bornes d'angle
        for (int i = -lo; i <= hi; i += 2) {
            set(cx + i, G, cz - lo, team);
            set(cx + i, G, cz + hi, team);
            set(cx - lo, G, cz + i, team);
            set(cx + hi, G, cz + i, team);
        }
        int[][] corners = {{-lo, -lo}, {hi, -lo}, {-lo, hi}, {hi, hi}};
        for (int[] c : corners) {
            fill(cx + c[0], G + 1, cz + c[1], cx + c[0], G + 4, cz + c[1], team);
            set(cx + c[0], G + 5, cz + c[1], Material.SEA_LANTERN);
        }

        // cœur : petit socle + bloc
        fill(cx - 1, G, cz - 1, cx + 1, G, cz + 1, team);
        set(cx, G + 1, cz, Material.CRYING_OBSIDIAN);

        // pas de salle des coffres préconstruite : chaque équipe construit la sienne
        k.chests.clear();
        k.brokenChests.clear();

        k.spawn = new Location(w, cx + 0.5, G + 1, cz + 6.5);
        k.heart = new Location(w, cx, G + 1, cz);
    }

    private Location chest(int x, int y, int z, BlockFace f) {
        org.bukkit.block.data.type.Chest d = (org.bukkit.block.data.type.Chest) Material.CHEST.createBlockData();
        d.setFacing(f);
        w.getBlockAt(x, y, z).setBlockData(d, false);
        return new Location(w, x, y, z);
    }

    private void tower(int tx, int tz, Material team) {
        fill(tx - 2, G + 1, tz - 2, tx + 2, G + 12, tz + 2, Material.STONE_BRICKS);
        for (int i = 0; i < 4; i++) {
            fill(tx - 3 + i, G + 13 + i, tz - 3 + i, tx + 3 - i, G + 13 + i, tz + 3 - i, team);
        }
        set(tx, G + 17, tz, Material.END_ROD);
    }

    private void buildArena() {
        int r = 14;
        fill(-16, G + 1, -16, 16, G + 30, 16, Material.AIR);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r) continue;
                boolean accent = d >= 10 && d <= 11.5;
                set(x, G, z, accent ? Material.PURPLE_CONCRETE : Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            int px = (int) Math.round(12 * Math.cos(a));
            int pz = (int) Math.round(12 * Math.sin(a));
            fill(px, G + 1, pz, px, G + 8, pz, Material.PURPUR_PILLAR);
            set(px, G + 9, pz, Material.SEA_LANTERN);
        }
        fill(-1, G + 1, -1, 1, G + 6, 1, Material.PURPUR_PILLAR);
        fill(-1, G + 7, -1, 1, G + 7, 1, Material.AMETHYST_BLOCK);
        fill(0, G + 8, 0, 0, G + 10, 0, Material.AMETHYST_BLOCK);
        set(0, G + 11, 0, Material.END_ROD);
    }

    private void pathX(int xa, int xb, int z) {
        int step = xa <= xb ? 1 : -1;
        int n = 0;
        for (int x = xa; x != xb + step; x += step, n++) {
            for (int dz = -1; dz <= 1; dz++) pathBlock(x, z + dz, n % 6 == 0 && dz == 0);
        }
    }

    private void pathZ(int za, int zb, int x) {
        int step = za <= zb ? 1 : -1;
        int n = 0;
        for (int z = za; z != zb + step; z += step, n++) {
            for (int dx = -1; dx <= 1; dx++) pathBlock(x + dx, z, n % 6 == 0 && dx == 0);
        }
    }

    private void pathBlock(int x, int z, boolean accent) {
        if (Math.hypot(x, z) < 16) return;
        int y = Math.max(FkTerrain.height(x, z), FkTerrain.SEA);
        set(x, y, z, accent ? Material.PURPLE_CONCRETE : Material.POLISHED_BLACKSTONE_BRICKS);
        for (int i = 1; i <= 3; i++) set(x, y + i, z, Material.AIR);
    }
}
