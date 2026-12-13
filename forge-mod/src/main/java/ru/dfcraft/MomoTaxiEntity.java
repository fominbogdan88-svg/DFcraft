package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;

import java.util.UUID;

/** Server-routed taxi mount. Route requests use X/Z and a server-selected safe surface height. */
public final class MomoTaxiEntity extends PathfinderMob {
    private static final byte DRIVING = 0;
    private static final byte PARKED = 1;
    private static final byte FLYING_AWAY = 2;
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(
        MomoTaxiEntity.class, EntityDataSerializers.BYTE);
    private static final int MAX_TRIP_TICKS = 2400;
    private static final int MAX_PATH_RETRIES = 6;
    private static final int PARKED_TICKS = 50;
    private static final int FLYAWAY_TICKS = 80;

    private UUID owner;
    private BlockPos destination = BlockPos.ZERO;
    private int pathRetries;
    private int parkedTicks;
    private int flyawayTicks;
    private int tripTicks;

    public MomoTaxiEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setCustomName(Component.translatable("entity.dfcraft.momo_taxi"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.38)
            .add(Attributes.FOLLOW_RANGE, 256.0);
    }

    @Override protected void registerGoals() { }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, DRIVING);
    }

    public void beginTrip(ServerPlayer passenger, BlockPos target) {
        owner = passenger.getUUID();
        destination = target.immutable();
        getNavigation().moveTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, 1.35);
    }

    public boolean belongsTo(ServerPlayer player) {
        return owner != null && owner.equals(player.getUUID());
    }

    public boolean isDriving() { return entityData.get(PHASE) == DRIVING; }
    public boolean isFlyingAway() { return entityData.get(PHASE) == FLYING_AWAY; }
    public BlockPos destination() { return destination; }
    UUID ownerUUID() { return owner; }
    void abandon() { beginFlyaway(null); }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public double getPassengersRidingOffset() { return 1.25; }

    /** While in its elytra departure animation the server drives the taxi independently of ground navigation. */
    @Override public void travel(Vec3 input) {
        if (isFlyingAway()) {
            move(MoverType.SELF, getDeltaMovement());
            return;
        }
        super.travel(input);
    }

    @Override public void tick() {
        if (isFlyingAway()) {
            float radians = getYRot() * Mth.DEG_TO_RAD;
            Vec3 forward = new Vec3(-Mth.sin(radians), 0.0, Mth.cos(radians));
            double lift = 0.20 + Math.sin(flyawayTicks * 0.12) * 0.015;
            setDeltaMovement(forward.scale(0.36).add(0.0, lift, 0.0));
        }
        super.tick();
        if (level().isClientSide) {
            if (isFlyingAway()) flyawayTicks++;
            return;
        }
        if (isDriving()) tickDriving();
        else if (entityData.get(PHASE) == PARKED) tickParked();
        else if (isFlyingAway()) tickFlyaway();
    }

    private void tickDriving() {
        if (!(level() instanceof ServerLevel server)) return;
        tripTicks++;
        ServerPlayer passenger = owner == null ? null : server.getServer().getPlayerList().getPlayer(owner);
        if (passenger == null || !passenger.isAlive() || passenger.level() != level()) {
            beginFlyaway("Момо такси улетело: пассажир вышел из игры или сменил измерение.");
            return;
        }
        if (passenger.getVehicle() != this) {
            beginFlyaway("Поездка прервана: пассажир покинул такси.");
            return;
        }
        if (tripTicks >= MAX_TRIP_TICKS) {
            failTrip(passenger, "Такси не успело найти путь за 2 минуты. Поездка завершена.");
            return;
        }
        if (atDestination()) {
            arrive(passenger);
            return;
        }
        if (tickCount % 40 == 0 && getNavigation().isDone()) {
            pathRetries++;
            if (pathRetries > MAX_PATH_RETRIES ||
                !getNavigation().moveTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, 1.35)) {
                if (pathRetries >= MAX_PATH_RETRIES) {
                    failTrip(passenger, "Путь к этим координатам недоступен. Такси высадит вас и улетит.");
                }
            }
        }
    }

    private boolean atDestination() {
        double dx = getX() - (destination.getX() + 0.5);
        double dz = getZ() - (destination.getZ() + 0.5);
        return dx * dx + dz * dz <= 4.0 && Math.abs(getY() - destination.getY()) <= 2.5;
    }

    private void arrive(ServerPlayer passenger) {
        getNavigation().stop();
        passenger.stopRiding();
        passenger.teleportTo((ServerLevel)level(), destination.getX() + 0.5, destination.getY(),
            destination.getZ() + 0.5, java.util.Set.of(), passenger.getYRot(), passenger.getXRot());
        passenger.resetFallDistance();
        passenger.sendSystemMessage(net.minecraft.network.chat.Component.literal(
            "Момо такси доставило вас к координатам X=" + destination.getX() + ", Z=" + destination.getZ() + ". Высота выбрана автоматически."));
        DFcraft.taxiReply(passenger, "Доставили к X=" + destination.getX() + ", Z=" + destination.getZ() + ". Высота подобрана автоматически.");
        MomoTaxiService.forget(this);
        entityData.set(PHASE, PARKED);
        parkedTicks = 0;
    }

    private void failTrip(ServerPlayer passenger, String reason) {
        getNavigation().stop();
        passenger.stopRiding();
        passenger.resetFallDistance();
        passenger.addEffect(new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.SLOW_FALLING, 80, 0, true, false, false));
        DFcraft.taxiReply(passenger, reason);
        MomoTaxiService.forget(this);
        beginFlyaway(null);
    }

    private void tickParked() {
        if (++parkedTicks >= PARKED_TICKS) beginFlyaway(null);
    }

    private void tickFlyaway() {
        flyawayTicks++;
        if (tickCount % 3 == 0 && level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.45, getZ(), 2, 0.18, 0.12, 0.18, 0.02);
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.55, getZ(), 1, 0.08, 0.05, 0.08, 0.01);
        }
        if (flyawayTicks >= FLYAWAY_TICKS) discard();
    }

    public void cancelRide(ServerPlayer passenger) {
        if (!isDriving() || !belongsTo(passenger)) return;
        Vec3 momentum = getDeltaMovement();
        Vec3 forward = new Vec3(-Mth.sin(getYRot() * Mth.DEG_TO_RAD), 0.0,
            Mth.cos(getYRot() * Mth.DEG_TO_RAD));
        Vec3 horizontal = new Vec3(momentum.x, 0.0, momentum.z);
        if (horizontal.lengthSqr() < 0.01) horizontal = forward.scale(0.28);
        else horizontal = horizontal.normalize().scale(0.32);
        passenger.stopRiding();
        passenger.setDeltaMovement(horizontal.add(0.0, 0.18, 0.0));
        passenger.hurtMarked = true;
        passenger.resetFallDistance();
        passenger.addEffect(new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.SLOW_FALLING, 80, 0, true, false, false));
        beginFlyaway(null);
        DFcraft.taxiReply(passenger, "Поездка отменена. Вы вышли на ходу, а Момо такси раскрывает элитры и улетает.");
        MomoTaxiService.forget(this);
    }

    private void beginFlyaway(String notice) {
        if (isFlyingAway()) return;
        getNavigation().stop();
        entityData.set(PHASE, FLYING_AWAY);
        setNoGravity(true);
        flyawayTicks = 0;
        if (notice != null && owner != null && level() instanceof ServerLevel server) {
            ServerPlayer passenger = server.getServer().getPlayerList().getPlayer(owner);
            if (passenger != null) DFcraft.taxiReply(passenger, notice);
        }
        level().playSound(null, blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.NEUTRAL, 0.85f, 1.0f);
        if (level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.FIREWORK, getX(), getY() + 0.7, getZ(), 18, 0.35, 0.3, 0.35, 0.08);
        MomoTaxiService.forget(this);
    }
}
