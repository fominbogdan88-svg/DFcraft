package ru.dfcraft;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/** Small, short-lived child born from the shawarma story interaction. */
public final class SonEntity extends PathfinderMob {
    static final String PARENT_KEY = "dfcraftSonParent";
    private static final String EXPIRES_AT_KEY = "dfcraftSonExpiresAt";
    private static final int LIFETIME_TICKS = 30 * 20;

    public SonEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.dfcraft.son"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 6.0)
            .add(Attributes.MOVEMENT_SPEED, 0.20)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override protected void registerGoals() { }

    void setParent(KarinaEntity parent) {
        getPersistentData().putUUID(PARENT_KEY, parent.getUUID());
        getPersistentData().putLong(EXPIRES_AT_KEY, level().getGameTime() + LIFETIME_TICKS);
    }

    UUID parentUUID() {
        CompoundTag data = getPersistentData();
        return data.hasUUID(PARENT_KEY) ? data.getUUID(PARENT_KEY) : null;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;

        long expiresAt = getPersistentData().getLong(EXPIRES_AT_KEY);
        if (expiresAt <= 0L) {
            expiresAt = server.getGameTime() + LIFETIME_TICKS;
            getPersistentData().putLong(EXPIRES_AT_KEY, expiresAt);
        }
        if (server.getGameTime() >= expiresAt) {
            DamageSource cause = server.damageSources().generic();
            if (hurt(cause, getMaxHealth() + 1.0f)) return;
            FamilyService.sonDied(this);
            discard();
            return;
        }

        UUID parentId = parentUUID();
        Entity parent = parentId == null ? null : server.getEntity(parentId);
        if (parent instanceof KarinaEntity companion && companion.isAlive() && companion.level() == level()) {
            double distance = distanceToSqr(companion);
            if (distance > 9.0) {
                if (tickCount % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(companion, 0.9);
            } else getNavigation().stop();
        }
    }
}
