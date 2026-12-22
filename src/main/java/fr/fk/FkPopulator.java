package fr.fk;

import org.bukkit.Material;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

import java.util.Random;

/** Arbres (chene + cerisier rose) et fleurs violettes. */
public class FkPopulator extends BlockPopulator {

    @Override
    public void populate(WorldInfo info, Random rnd, int cx, int cz, LimitedRegion region) {
        int bx = cx << 4;
        int bz = cz << 4;

        for (int i = 0; i < 3; i++) {
            int x = bx + 2 + rnd.nextInt(12);
            int z = bz + 2 + rnd.nextInt(12);
            int h = FkTerrain.height(x, z);
            if (h <= FkTerrain.SEA + 1 || h > 88 || FkTerrain.nearSite(x, z, 30) || FkCaves.isCave(x, h, z)) continue;
            if (rnd.nextInt(3) == 0) continue;
            tree(region, rnd, x, h + 1, z);
        }

        for (int i = 0; i < 10; i++) {
            int x = bx + rnd.nextInt(16);
            int z = bz + rnd.nextInt(16);
            int h = FkTerrain.height(x, z);
            if (h <= FkTerrain.SEA + 1 || h > 88 || FkCaves.isCave(x, h, z)) continue;
            int y = h + 1;
            if (!region.isInRegion(x, y, z) || region.getType(x, y, z) != Material.AIR) continue;
            int r = rnd.nextInt(10);
            Material m = r < 5 ? Material.SHORT_GRASS
                    : r < 8 ? Material.ALLIUM
                    : r == 8 ? Material.CORNFLOWER
                    : Material.AZURE_BLUET;
            region.setType(x, y, z, m);
        }
    }

    private void put(LimitedRegion region, int x, int y, int z, Material m, boolean force) {
        if (!region.isInRegion(x, y, z)) return;
        if (force || region.getType(x, y, z).isAir()) region.setType(x, y, z, m);
    }

    private void tree(LimitedRegion region, Random rnd, int x, int y, int z) {
        boolean cherry = rnd.nextBoolean();
        Material log = cherry ? Material.CHERRY_LOG : Material.OAK_LOG;
        Material leaves = cherry ? Material.CHERRY_LEAVES : Material.OAK_LEAVES;
        int th = 4 + rnd.nextInt(2);
        for (int i = 0; i < th; i++) put(region, x, y + i, z, log, true);
        for (int dy = th - 2; dy <= th + 1; dy++) {
            int r = dy >= th ? 1 : 2;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r && Math.abs(dz) == r && rnd.nextBoolean()) continue;
                    if (dx == 0 && dz == 0 && dy < th) continue;
                    put(region, x + dx, y + dy, z + dz, leaves, false);
                }
            }
        }
    }
}
