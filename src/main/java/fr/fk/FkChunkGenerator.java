package fr.fk;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

public class FkChunkGenerator extends ChunkGenerator {

    @Override
    public void generateNoise(WorldInfo info, Random random, int cx, int cz, ChunkData data) {
        int minY = info.getMinHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = (cx << 4) + x;
                int wz = (cz << 4) + z;
                int h = FkTerrain.height(wx, wz);
                boolean beach = h <= FkTerrain.SEA + 1;
                boolean rock = h > 90;
                Material surf = beach ? Material.SAND : rock ? Material.STONE : Material.GRASS_BLOCK;
                Material sub = beach ? Material.SAND : rock ? Material.STONE : Material.DIRT;
                data.setBlock(x, minY, z, Material.BEDROCK);
                int[] cv = FkCaves.band(wx, wz);
                for (int y = minY + 1; y <= h; y++) {
                    if (cv != null && cv[2] == 0 && y > cv[0] && y <= cv[1]) {
                        // caverne : de l'air, ou de la lave dans les creux
                        if (cv[0] <= FkCaves.lavaLevel() && y <= FkCaves.lavaLevel()) {
                            data.setBlock(x, y, z, Material.LAVA);
                        }
                        continue;
                    }
                    Material m;
                    if (y == h) m = surf;
                    else if (y >= h - 3) m = sub;
                    else m = FkTerrain.rock(wx, y, wz, cv != null && y >= cv[0] - 3 && y <= cv[1] + 3);
                    data.setBlock(x, y, z, m);
                }
                for (int y = h + 1; y <= FkTerrain.SEA; y++) {
                    data.setBlock(x, y, z, Material.WATER);
                }
            }
        }
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, FkTerrain.PLATEAU + 1, 18.5);
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        return List.of(new FkPopulator());
    }
}
