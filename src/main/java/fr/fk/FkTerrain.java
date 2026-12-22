package fr.fk;

import org.bukkit.Material;

/** Fonctions de terrain deterministes (meme resultat a chaque chargement). */
public final class FkTerrain {
    public static final int SEA = 62;
    public static final int PLATEAU = 70;
    public static final int HALF = 250;
    private static final long SEED = 1987654321L;

    /** {x, z, rayon plat} : rouge NO, bleu NE, vert SE, jaune SO, arene centrale. */
    public static final int[][] SITES = {
            {-150, -150, 24}, {150, -150, 24}, {150, 150, 24}, {-150, 150, 24}, {0, 0, 32}
    };

    private FkTerrain() { }

    private static int hash(int x, int z) {
        long h = x * 374761393L + z * 668265263L + SEED;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h = h ^ (h >>> 16);
        return (int) h;
    }

    private static double rnd(int x, int z) {
        return (hash(x, z) & 0xFFFFFF) / (double) 0x1000000;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double vnoise(double x, double z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        double fx = smooth(x - xi);
        double fz = smooth(z - zi);
        double a = rnd(xi, zi);
        double b = rnd(xi + 1, zi);
        double c = rnd(xi, zi + 1);
        double d = rnd(xi + 1, zi + 1);
        double top = a + (b - a) * fx;
        double bot = c + (d - c) * fx;
        return top + (bot - top) * fz;
    }

    public static int height(int x, int z) {
        double n = vnoise(x / 90.0, z / 90.0) * 0.6
                + vnoise(x / 40.0 + 100, z / 40.0 + 100) * 0.3
                + vnoise(x / 16.0 + 300, z / 16.0 + 300) * 0.1;
        double h = 66 + (n - 0.5) * 50;
        double d = Math.min(1.25, Math.max(Math.abs(x), Math.abs(z)) / (double) HALF);
        if (d > 0.82) h -= (d - 0.82) / 0.18 * 20;
        for (int[] s : SITES) {
            double dist = Math.hypot(x - s[0], z - s[1]);
            double reach = s[2] + 22;
            if (dist < reach) {
                double t = smooth(Math.min(1.0, (reach - dist) / 22.0));
                h += (PLATEAU - h) * t;
            }
        }
        return (int) Math.round(h);
    }

    public static boolean nearSite(int x, int z, int margin) {
        for (int[] s : SITES) {
            if (Math.hypot(x - s[0], z - s[1]) < s[2] + margin) return true;
        }
        return false;
    }

    public static Material rock(int x, int y, int z) {
        return rock(x, y, z, false);
    }

    /** Roche + minerais. rich = roche proche d'une grotte : beaucoup plus de minerais (dont cuivre et émeraude). */
    public static Material rock(int x, int y, int z, boolean rich) {
        boolean deep = y < 0;
        double r = rnd(x * 31 + y * 7919, z + y * 104729);
        if (rich) {
            if (r < 0.040) return deep ? Material.DEEPSLATE_COAL_ORE : Material.COAL_ORE;
            if (r < 0.075) return deep ? Material.DEEPSLATE_IRON_ORE : Material.IRON_ORE;
            if (r < 0.090) return deep ? Material.DEEPSLATE_COPPER_ORE : Material.COPPER_ORE;
            if (r < 0.100) return deep ? Material.DEEPSLATE_REDSTONE_ORE : Material.REDSTONE_ORE;
            if (r < 0.108) return deep ? Material.DEEPSLATE_GOLD_ORE : Material.GOLD_ORE;
            if (r < 0.114) return deep ? Material.DEEPSLATE_LAPIS_ORE : Material.LAPIS_ORE;
            if (r < 0.119) return deep ? Material.DEEPSLATE_DIAMOND_ORE : Material.DIAMOND_ORE;
            if (r < 0.121) return deep ? Material.DEEPSLATE_EMERALD_ORE : Material.EMERALD_ORE;
            return deep ? Material.DEEPSLATE : Material.STONE;
        }
        if (r < 0.012 && y <= 100) return deep ? Material.DEEPSLATE_COAL_ORE : Material.COAL_ORE;
        if (r >= 0.012 && r < 0.020 && y <= 64) return deep ? Material.DEEPSLATE_IRON_ORE : Material.IRON_ORE;
        if (r >= 0.020 && r < 0.0235 && y <= 32) return deep ? Material.DEEPSLATE_GOLD_ORE : Material.GOLD_ORE;
        if (r >= 0.0235 && r < 0.0255 && y <= 16) return deep ? Material.DEEPSLATE_DIAMOND_ORE : Material.DIAMOND_ORE;
        if (r >= 0.0255 && r < 0.0295 && y <= 16) return deep ? Material.DEEPSLATE_REDSTONE_ORE : Material.REDSTONE_ORE;
        if (r >= 0.0295 && r < 0.0315 && y <= 32) return deep ? Material.DEEPSLATE_LAPIS_ORE : Material.LAPIS_ORE;
        return deep ? Material.DEEPSLATE : Material.STONE;
    }
}
