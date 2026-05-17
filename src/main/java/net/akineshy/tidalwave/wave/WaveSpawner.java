package net.akineshy.tidalwave.wave;

import net.akineshy.tidalwave.TidalWave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.List;

public class WaveSpawner {

    // How often to refresh the wave grid (ticks)
    private static final int SPAWN_INTERVAL_TICKS = 60;

    // Size of each grid cell in blocks
    private static final int GRID_CELL_SIZE = 4;

    // How far to scan around the player
    private static final int SCAN_RADIUS = 48;

    // How far from shore a water block must be to be considered (min and max)
    private static final int MIN_SHORE_DIST = 6;
    private static final int MAX_SHORE_DIST = 14;

    // Minimum water depth needed in the normal direction before we spawn
    private static final int MIN_WATER_DEPTH = 4;

    private static final int SPAWN_DISTANCE = 6;

    // Wave speed
    private static final double WAVE_SPEED = 0.12;

    // Minimum Y to consider (ignore caves/underground water)
    private static final int MIN_WATER_Y = 50;

    private int tickCounter = 0;
    private List<ShorePoint> lastSegments = new ArrayList<>();

    @SubscribeEvent
    public void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;

        tickCounter++;

        // Always emit debug markers
        emitDebugMarkers(level);

        if (tickCounter % SPAWN_INTERVAL_TICKS != 0) return;

        for (Player player : level.players()) {
            scanGridNearPlayer(level, player);
        }
    }

    // Walk opposite to normal to find the actual land block this water cell points toward
    private BlockPos findNearestLandBlock(ServerLevel level, BlockPos waterPos, Vec3 normal) {
        for (int i = 1; i <= MAX_SHORE_DIST + 2; i++) {
            BlockPos check = new BlockPos(
                    waterPos.getX() - (int) Math.round(normal.x * i),
                    waterPos.getY(),
                    waterPos.getZ() - (int) Math.round(normal.z * i)
            );
            BlockState state = level.getBlockState(check);
            boolean isLand = !state.isAir()
                    && !state.is(Blocks.WATER)
                    && !state.is(Blocks.SEAGRASS)
                    && !state.is(Blocks.TALL_SEAGRASS)
                    && !state.is(Blocks.KELP)
                    && !state.is(Blocks.KELP_PLANT)
                    && state.blocksMotion();
            if (isLand) return check;
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Grid scan — divide the area around the player into GRID_CELL_SIZE cells,
    // check each cell's representative point for shore proximity
    // -------------------------------------------------------------------------
    private void scanGridNearPlayer(ServerLevel level, Player player) {
        BlockPos origin = player.blockPosition();
        List<ShorePoint> found = new ArrayList<>();

        int startX = Math.floorDiv(origin.getX() - SCAN_RADIUS, GRID_CELL_SIZE) * GRID_CELL_SIZE;
        int startZ = Math.floorDiv(origin.getZ() - SCAN_RADIUS, GRID_CELL_SIZE) * GRID_CELL_SIZE;
        int endX = startX + SCAN_RADIUS * 2;
        int endZ = startZ + SCAN_RADIUS * 2;

        for (int x = startX; x <= endX; x += GRID_CELL_SIZE) {
            for (int z = startZ; z <= endZ; z += GRID_CELL_SIZE) {
                int relX = x - origin.getX();
                int relZ = z - origin.getZ();
                if (relX * relX + relZ * relZ > SCAN_RADIUS * SCAN_RADIUS) continue;

                BlockPos cellCenter = new BlockPos(
                        x + GRID_CELL_SIZE / 2,
                        origin.getY(),
                        z + GRID_CELL_SIZE / 2
                );

                BlockPos waterSurface = findWaterSurface(level, cellCenter);
                if (waterSurface == null) continue;

                ShoreInfo shoreInfo = getShoreInfo(level, waterSurface);
                if (shoreInfo == null) continue;

                int depth = measureWaterDepth(level, waterSurface, shoreInfo.normal());
                if (depth < MIN_WATER_DEPTH) continue;

                BlockPos shoreBlock = findNearestLandBlock(level, waterSurface, shoreInfo.normal());
                if (shoreBlock == null) continue;

                Vec3 spawnPos = new Vec3(
                        shoreBlock.getX() + 0.5 + shoreInfo.normal().x * SPAWN_DISTANCE,
                        waterSurface.getY() + 1.1,
                        shoreBlock.getZ() + 0.5 + shoreInfo.normal().z * SPAWN_DISTANCE
                );

                // ← Water check BEFORE spawning
                BlockPos spawnBlock = BlockPos.containing(spawnPos.x, waterSurface.getY(), spawnPos.z);
                if (!level.getBlockState(spawnBlock).is(Blocks.WATER)) continue;

                // ← Deduplication BEFORE spawning
                boolean tooClose = false;
                for (ShorePoint existing : found) {
                    double dx = existing.spawnPos().x - spawnPos.x;
                    double dz = existing.spawnPos().z - spawnPos.z;
                    if (dx * dx + dz * dz < GRID_CELL_SIZE * GRID_CELL_SIZE) {
                        tooClose = true;
                        break;
                    }
                }
                if (tooClose) continue;

                // ← Only ONE add and ONE spawn at the end
                ShorePoint sp = new ShorePoint(waterSurface, shoreInfo.normal(), spawnPos);
                found.add(sp);

                Vec3 velocity = shoreInfo.normal().scale(-WAVE_SPEED);
                WaveEntity wave = WaveEntity.create(level, spawnPos, velocity);
                level.addFreshEntity(wave);
            }
        }

        lastSegments = found;
        TidalWave.LOGGER.info("Grid scan: {} wave spawn points found", found.size());
    }
    // -------------------------------------------------------------------------
// Fast rough normal — only checks 4 cardinal directions, cheap entry point
// -------------------------------------------------------------------------
    private ShoreInfo getShoreInfo(ServerLevel level, BlockPos waterPos) {
        int[][] directions = {
                {1,0},{-1,0},{0,1},{0,-1},
                {1,1},{1,-1},{-1,1},{-1,-1}
        };

        BlockPos bestLand = null;
        int bestDistSq = Integer.MAX_VALUE;

        for (int dist = 1; dist <= MAX_SHORE_DIST; dist++) {
            if (bestLand != null && dist * dist > bestDistSq + 2) break;

            for (int[] dir : directions) {
                BlockPos check = waterPos.offset(dir[0] * dist, 0, dir[1] * dist);
                int distSq = (dir[0] * dist) * (dir[0] * dist) + (dir[1] * dist) * (dir[1] * dist);
                if (distSq >= bestDistSq) continue;

                if (isLandBlock(level, check)) {
                    bestLand = check;
                    bestDistSq = distSq;
                }
            }
        }

        if (bestLand == null) return null;

        int dist = (int) Math.sqrt(bestDistSq);

        if (dist > MAX_SHORE_DIST) {
            return null;
        }

        Vec3 roughNormal = new Vec3(
                waterPos.getX() - bestLand.getX(),
                0,
                waterPos.getZ() - bestLand.getZ()
        ).normalize();

        //return analyzeShoreGeometry(level, waterPos, bestLand, roughNormal, dist);
        return new ShoreInfo(dist, roughNormal);
    }

    private ShoreInfo analyzeShoreGeometry(ServerLevel level, BlockPos waterPos,
                                           BlockPos shoreContact, Vec3 roughNormal, int dist) {
        Vec3 along = new Vec3(-roughNormal.z, 0, roughNormal.x);

        // 5-wide × 2-deep window (was 3-wide)
        // Covers narrow 3-block segments and wider shores equally
        //
        //  Water side
        //  [ -2 | -1 |  0 | +1 | +2 ]  ← layer 1
        //  [ -2 | -1 |  0 | +1 | +2 ]  ← layer 2
        //  Land interior

        boolean[] layer1 = new boolean[5];
        boolean[] layer2 = new boolean[5];

        for (int i = -2; i <= 2; i++) {
            int ax = (int) Math.round(along.x * i);
            int az = (int) Math.round(along.z * i);

            BlockPos l1 = new BlockPos(
                    shoreContact.getX() + ax,
                    shoreContact.getY(),
                    shoreContact.getZ() + az
            );
            layer1[i + 2] = isLandBlock(level, l1);

            BlockPos l2 = new BlockPos(
                    shoreContact.getX() + ax - (int) Math.round(roughNormal.x),
                    shoreContact.getY(),
                    shoreContact.getZ() + az - (int) Math.round(roughNormal.z)
            );
            layer2[i + 2] = isLandBlock(level, l2);
        }

        // Count and find extent of solid blocks in layer 1
        int l1count = 0;
        int leftmost = 2, rightmost = -2; // track which sides are solid
        for (int i = 0; i < 5; i++) {
            if (layer1[i]) {
                l1count++;
                int pos = i - 2; // convert to -2..+2
                if (pos < leftmost)  leftmost  = pos;
                if (pos > rightmost) rightmost = pos;
            }
        }

        int l2count = 0;
        for (boolean b : layer2) if (b) l2count++;

        Vec3 finalNormal;

        if (l1count == 0) {
            // No land in layer 1 — fallback to rough normal
            finalNormal = roughNormal.normalize();

        } else if (l1count == 1 && layer1[2]) {
            // Single center bump only
            if (l2count == 0) return null; // tiny peninsula, skip
            finalNormal = roughNormal.normalize(); // use flat backing layer

        } else {
            // Determine diagonal lean from leftmost/rightmost extent
            boolean leftHeavy  = leftmost  < 0 && rightmost <= 0;
            boolean rightHeavy = rightmost > 0 && leftmost  >= 0;
            boolean balanced   = leftmost < 0 && rightmost > 0;

            if (balanced) {
                // Shore spans both sides — straight normal
                finalNormal = roughNormal.normalize();
            } else if (rightHeavy) {
                // Shore leans right — blend toward right
                double lean = (double) rightmost / 2.0; // 0.5 or 1.0
                finalNormal = roughNormal.add(along.scale(lean)).normalize();
            } else if (leftHeavy) {
                // Shore leans left — blend toward left
                double lean = (double) Math.abs(leftmost) / 2.0;
                finalNormal = roughNormal.add(along.scale(-lean)).normalize();
            } else {
                finalNormal = roughNormal.normalize();
            }
        }

        return new ShoreInfo(dist, finalNormal);
    }

    // -------------------------------------------------------------------------
    // Shared land block check
    // -------------------------------------------------------------------------
    private boolean isLandBlock(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir()
                && !state.is(Blocks.WATER)
                && !state.is(Blocks.SEAGRASS)
                && !state.is(Blocks.TALL_SEAGRASS)
                && !state.is(Blocks.KELP)
                && !state.is(Blocks.KELP_PLANT)
                && state.blocksMotion();
    }

    // -------------------------------------------------------------------------
    // Measure how many blocks of water exist along the normal direction
    // -------------------------------------------------------------------------
    private int measureWaterDepth(ServerLevel level, BlockPos pos, Vec3 normal) {
        int depth = 0;
        for (int i = 1; i <= MAX_SHORE_DIST + 4; i++) {
            BlockPos check = new BlockPos(
                    pos.getX() + (int) Math.round(normal.x * i),
                    pos.getY(),
                    pos.getZ() + (int) Math.round(normal.z * i)
            );
            if (level.getBlockState(check).is(Blocks.WATER)) {
                depth = i;
            } else {
                break;
            }
        }
        return depth;
    }

    // -------------------------------------------------------------------------
    // Find topmost water block with air above at a given XZ
    // -------------------------------------------------------------------------
    private BlockPos findWaterSurface(ServerLevel level, BlockPos pos) {
        for (int y = pos.getY() + 20; y > level.getMinBuildHeight(); y--) {
            BlockPos current = new BlockPos(pos.getX(), y, pos.getZ());
            if (level.getBlockState(current).is(Blocks.WATER)
                    && level.getBlockState(current.above()).isAir()) {
                if (current.getY() < MIN_WATER_Y) return null;
                return current;
            }
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Debug markers
    // -------------------------------------------------------------------------
    private void emitDebugMarkers(ServerLevel level) {
        for (ShorePoint shore : lastSegments) {
            // 🔴 Shore detection point
            level.sendParticles(ParticleTypes.FLAME,
                    shore.pos().getX() + 0.5, shore.pos().getY() + 1.1, shore.pos().getZ() + 0.5,
                    1, 0.0, 0.0, 0.0, 0.0);

            // ⚡ Normal direction tip
            Vec3 tip = new Vec3(
                    shore.pos().getX() + 0.5 + shore.normal().x * 3,
                    shore.pos().getY() + 1.1,
                    shore.pos().getZ() + 0.5 + shore.normal().z * 3);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    tip.x, tip.y, tip.z, 1, 0.0, 0.0, 0.0, 0.0);

            // 🟢 Spawn point
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    shore.spawnPos().x, shore.spawnPos().y, shore.spawnPos().z,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // -------------------------------------------------------------------------
    // Records
    // -------------------------------------------------------------------------
    private record ShorePoint(BlockPos pos, Vec3 normal, Vec3 spawnPos) {}
    private record ShoreInfo(int distance, Vec3 normal) {}
}