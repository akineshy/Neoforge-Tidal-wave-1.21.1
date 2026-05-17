package net.akineshy.tidalwave.wave;

import net.akineshy.tidalwave.TidalWave;
import net.akineshy.tidalwave.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;

public class WaveEntity extends Entity {

    private static final int MAX_LIFETIME_TICKS = 200; // 10 seconds max
    private int ticksAlive = 0;

    public WaveEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true; // we handle movement manually
    }

    // Convenience constructor for spawning with a direction
    public static WaveEntity create(Level level, Vec3 position, Vec3 velocity) {
        WaveEntity wave = new WaveEntity(ModEntities.WAVE.get(), level);
        wave.setPos(position.x, position.y, position.z);
        wave.setDeltaMovement(velocity);
        return wave;
    }

    @Override
    public void tick() {
        super.tick();
        ticksAlive++;

        if (ticksAlive > MAX_LIFETIME_TICKS) {
            this.discard();
            return;
        }

        Vec3 movement = this.getDeltaMovement();
        this.setPos(
                this.getX() + movement.x,
                this.getY(),
                this.getZ() + movement.z
        );

        BlockPos currentPos = this.blockPosition().below();
        BlockState blockAtPos = level().getBlockState(currentPos);

        boolean inWater = blockAtPos.is(Blocks.WATER)
                || blockAtPos.is(Blocks.SEAGRASS)
                || blockAtPos.is(Blocks.TALL_SEAGRASS)
                || blockAtPos.is(Blocks.KELP)
                || blockAtPos.is(Blocks.KELP_PLANT);

        if (!inWater) {
            this.discard();
            return;
        }

        if (!level().isClientSide() && level() instanceof ServerLevel serverLevel) {
            spawnWaveParticles(serverLevel);
        }
    }

    private void spawnWaveParticles(ServerLevel serverLevel) {
        Vec3 movement = this.getDeltaMovement();

        double perpX = -movement.z;
        double perpZ =  movement.x;
        double length = Math.sqrt(perpX * perpX + perpZ * perpZ);
        if (length == 0) return;
        perpX /= length;
        perpZ /= length;

        // 4 blocks wide, particle every 0.5 blocks = 8 particles per strip
        int spread = 4;
        double spacing = 0.5;

        for (int i = -spread; i <= spread; i++) {
            double px = this.getX() + perpX * i * spacing;
            double pz = this.getZ() + perpZ * i * spacing;

            serverLevel.sendParticles(
                    ParticleTypes.FLAME,
                    px,
                    this.getY() - 0.1,
                    pz,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.01
            );
        }
    }


    // Required overrides — waves carry no persistent data
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {}
}