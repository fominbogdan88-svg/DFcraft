package ru.dfcraft;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** A silent, temporary apparition. It does not attack or edit the world. */
public final class DiEntity extends PathfinderMob {
    public DiEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
    }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount >= 160) discard();
    }
}
