package fr.fk;

import java.util.List;

/**
 * Une seule caverne immense sous toute la map (comme dans les FK de Siphano) : aucune entrée en surface.
 * Sol vallonné (y ~12-23), plafond irrégulier toujours sous la surface (y ~35-50), piliers et masses rocheuses,
 * lacs de lave dans les creux. La roche autour de la caverne, piliers compris, est riche en minerais.
 * Fonctions déterministes (aucun état).
 */
public final class FkCaves {
    /** La caverne couvre |x| et |z| <= EXTENT (la bordure est à 250). */
    private static final int EXTENT = 238;
    private static final int LAVA_LEVEL = 14;

    private FkCaves() { }

    private static double rnd2(int x, int z) {
        long h = x * 668265263L + z * 374761393L + 91823746501L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h = h ^ (h >>> 16);
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    private static double sm(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double vn(double x, double z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        double fx = sm(x - xi);
        double fz = sm(z - zi);
        double a = rnd2(xi, zi);
        double b = rnd2(xi + 1, zi);
        double c = rnd2(xi, zi + 1);
        double d = rnd2(xi + 1, zi + 1);
        double top = a + (b - a) * fx;
        double bot = c + (d - c) * fx;
        return top + (bot - top) * fz;
    }

    /**
     * Pour la colonne (x, z) : {sol, plafond, pilier}. La caverne occupe les blocs sol < y <= plafond ;
     * pilier = 1 si la colonne est pleine de roche (pilier ou masse rocheuse). null = pas de caverne ici.
     */
    public static int[] band(int x, int z) {
        if (Math.abs(x) > EXTENT || Math.abs(z) > EXTENT) return null;
        double fl = 12 + 8 * vn(x / 60.0 + 11, z / 60.0 + 11) + 3 * vn(x / 17.0, z / 17.0 + 5);
        double cb = 38 + 8 * vn(x / 70.0 + 200, z / 70.0 + 200) + 3 * vn(x / 21.0 + 77, z / 21.0);
        int h = FkTerrain.height(x, z);
        int floor = (int) Math.round(fl);
        int ceil = (int) Math.round(Math.min(Math.min(cb, h - 6), 50));
        if (ceil - floor < 8) return null;
        boolean pillar = vn(x / 12.0 + 400, z / 12.0 + 400) > 0.72
                || vn(x / 50.0 + 900, z / 50.0 + 900) > 0.80;
        return new int[]{floor, ceil, pillar ? 1 : 0};
    }

    public static boolean isCave(int x, int y, int z) {
        int[] b = band(x, z);
        return b != null && b[2] == 0 && y > b[0] && y <= b[1];
    }

    /** Roche dans la bande de la caverne (sol -3 / plafond +3, piliers compris) : très riche en minerais. */
    public static boolean isShell(int x, int y, int z) {
        int[] b = band(x, z);
        return b != null && y >= b[0] - 3 && y <= b[1] + 3;
    }

    /** Niveau de lave dans les creux de la caverne (blocs sol < y <= niveau si sol <= niveau). */
    public static int lavaLevel() {
        return LAVA_LEVEL;
    }

    /** Plus d'entrées en surface. */
    public static List<int[]> entrances() {
        return List.of();
    }
}
