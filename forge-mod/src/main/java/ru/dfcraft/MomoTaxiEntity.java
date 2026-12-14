package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

import java.util.UUID;

/** Server-routed taxi mount with staged navigation for routes longer than one pathfinding leg. */
public final class MomoTaxiEntity extends PathfinderMob {
    private static final byte DRIVING = 0;
    private static final byte PARKED = 1;
    private static final double MAX_ROUTE_LEG = 64.0;
    private static final int MAX_PATH_RETRIES = 6;
    private static final int PARKED_TICKS = 50;
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(
        MomoTaxiEntity.class, EntityDataSerializers.BYTE);

    private UUID owner;
    private BlockPos destination = BlockPos.ZERO;
    private BlockPos waypoint = BlockPos.ZERO;
    private int pathRetries;
    private int parkedTicks;
    private int lastLavaNoticeTick = -10_000;
    private double navigationSpeed = 1.35;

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
        updateRideSpeed(passenger);
        if (level() instanceof ServerLevel server) selectNextWaypoint(server);
    }

    private void updateRideSpeed(ServerPlayer passenger) {
        var state = DFcraft.state(passenger);
        double dopamine = Math.clamp(state.getInt("dopamine"), 0, 100) / 100.0;
        double dopamineBoost = 1.0 + 3.0 * dopamine * dopamine;
        double potassiumPenalty = 1.0 - 0.75 * NutritionSystem.lowPotassiumSeverity(
            NutritionSystem.potassiumMg(state));
        double multiplier = dopamineBoost * potassiumPenalty;
        var movement = getAttribute(Attributes.MOVEMENT_SPEED);
        // Apply the dopamine/potassium multiplier once to the movement attribute;
        // the PathNavigation speed argument is a separate relative modifier.
        if (movement != null) movement.setBaseValue(0.38 * multiplier);
        navigationSpeed = 1.35;
    }

    public boolean belongsTo(ServerPlayer player) {
        return owner != null && owner.equals(player.getUUID());
    }

    public boolean isDriving() { return entityData.get(PHASE) == DRIVING; }
    public BlockPos destination() { return destination; }
    UUID ownerUUID() { return owner; }
    void abandon() { dismiss(null); }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isPushable() { return false; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (isDriving()) tickDriving();
        else if (entityData.get(PHASE) == PARKED) tickParked();
    }

    private void tickDriving() {
        if (!(level() instanceof ServerLevel server)) return;
        ServerPlayer passenger = owner == null ? null : server.getServer().getPlayerList().getPlayer(owner);
        if (passenger == null || !passenger.isAlive() || passenger.level() != level()) {
            dismiss("Момо такси исчезло: пассажир вышел из игры или сменил измерение.");
            return;
        }
        if (passenger.getVehicle() != this) {
            dismiss("Поездка прервана: пассажир покинул такси.");
            return;
        }
        if (atWaypoint()) {
            if (waypoint.equals(destination)) {
                arrive(passenger);
                return;
            }
            pathRetries = 0;
            if (!selectNextWaypoint(server)) {
                failTrip(passenger, "Не удалось продолжить маршрут. Момо ищет ближайшую высадку без лавы.");
                return;
            }
        }
        if (getNavigation().isDone() && tickCount % 20 == 0) {
            if (++pathRetries > MAX_PATH_RETRIES || !navigateToWaypoint()) {
                if (pathRetries >= MAX_PATH_RETRIES)
                    failTrip(passenger, "На этом участке пути нет маршрута. Момо высадит вас рядом с такси, но не в лаву.");
            }
        }
    }

    /** Select a nearby safe waypoint so pathfinding is never asked to solve the entire trip at once. */
    private boolean selectNextWaypoint(ServerLevel server) {
        double finalX = destination.getX() + 0.5;
        double finalZ = destination.getZ() + 0.5;
        double dx = finalX - getX();
        double dz = finalZ - getZ();
        double distance = Math.hypot(dx, dz);
        if (distance <= MAX_ROUTE_LEG) {
            waypoint = destination;
        } else {
            BlockPos selected = null;
            // Keep a small safety margin for the radius-four surface search so the
            // actual waypoint remains within the nominal 64-block navigation leg.
            for (double leg = MAX_ROUTE_LEG - 8.0; leg >= 8.0; leg -= 8.0) {
                double ratio = leg / distance;
                int x = Mth.floor(getX() + dx * ratio);
                int z = Mth.floor(getZ() + dz * ratio);
                BlockPos candidate = MomoTaxiService.findSafeSurface(server, x, z, 4);
                if (candidate == null) continue;
                double fromTaxi = Math.hypot(candidate.getX() + 0.5 - getX(), candidate.getZ() + 0.5 - getZ());
                if (fromTaxi > 6.0) { selected = candidate; break; }
            }
            // A straight segment may cross open water or a ravine; let navigation try the
            // final safe destination instead of inventing an arbitrary distance cap.
            waypoint = selected == null ? destination : selected;
        }
        pathRetries = 0;
        return navigateToWaypoint();
    }

    private boolean navigateToWaypoint() {
        return getNavigation().moveTo(waypoint.getX() + 0.5, waypoint.getY(), waypoint.getZ() + 0.5,
            navigationSpeed);
    }

    private boolean atWaypoint() {
        double dx = getX() - (waypoint.getX() + 0.5);
        double dz = getZ() - (waypoint.getZ() + 0.5);
        return dx * dx + dz * dz <= 4.0 && Math.abs(getY() - waypoint.getY()) <= 2.5;
    }

    private void arrive(ServerPlayer passenger) {
        if (!(level() instanceof ServerLevel server)) return;
        BlockPos landing = MomoTaxiService.findNonLavaLanding(server, destination.getX(), destination.getZ(), 4);
        if (landing == null)
            landing = MomoTaxiService.findNonLavaLanding(server, getBlockX(), getBlockZ(), 8);
        if (landing == null) {
            notifyLavaBlocked(passenger);
            return; // Keep the passenger mounted; never eject them into a lava-filled area.
        }
        getNavigation().stop();
        passenger.stopRiding();
        passenger.teleportTo(server, landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5,
            java.util.Set.of(), passenger.getYRot(), passenger.getXRot());
        passenger.resetFallDistance();
        passenger.sendSystemMessage(Component.literal(
            "Момо такси бесплатно доставило вас к X=" + landing.getX() + ", Z=" + landing.getZ() +
                ". Высота выбрана автоматически; опасная поверхность допустима, лава — нет."));
        DFcraft.taxiReply(passenger, "Доставили бесплатно к X=" + landing.getX() + ", Z=" + landing.getZ() +
            ". Высота подобрана автоматически; лава исключена.");
        MomoTaxiService.forget(this);
        entityData.set(PHASE, PARKED);
        parkedTicks = 0;
    }

    private void failTrip(ServerPlayer passenger, String reason) {
        if (!(level() instanceof ServerLevel server)) return;
        BlockPos landing = MomoTaxiService.findNonLavaLanding(server, getBlockX(), getBlockZ(), 8);
        if (landing == null) {
            notifyLavaBlocked(passenger);
            return; // Retry while the passenger remains protected inside the taxi.
        }
        getNavigation().stop();
        passenger.stopRiding();
        passenger.teleportTo(server, landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5,
            java.util.Set.of(), passenger.getYRot(), passenger.getXRot());
        passenger.resetFallDistance();
        passenger.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false, false));
        DFcraft.taxiReply(passenger, reason);
        dismiss(null);
    }

    private void notifyLavaBlocked(ServerPlayer passenger) {
        if (tickCount - lastLavaNoticeTick < 40) return;
        lastLavaNoticeTick = tickCount;
        DFcraft.taxiReply(passenger,
            "Вокруг точки высадки лава. Момо не высадит вас туда и продолжит искать место без лавы.");
    }

    private void tickParked() {
        if (++parkedTicks >= PARKED_TICKS) dismiss(null);
    }

    public void cancelRide(ServerPlayer passenger) {
        if (!isDriving() || !belongsTo(passenger) || !(level() instanceof ServerLevel server)) return;
        BlockPos exit = MomoTaxiService.findNonLavaLanding(server, getBlockX(), getBlockZ(), 8);
        if (exit == null) {
            notifyLavaBlocked(passenger);
            return;
        }
        Vec3 momentum = getDeltaMovement();
        Vec3 forward = new Vec3(-Mth.sin(getYRot() * Mth.DEG_TO_RAD), 0.0,
            Mth.cos(getYRot() * Mth.DEG_TO_RAD));
        Vec3 horizontal = new Vec3(momentum.x, 0.0, momentum.z);
        if (horizontal.lengthSqr() < 0.01) horizontal = forward.scale(0.28);
        else horizontal = horizontal.normalize().scale(0.32);
        passenger.stopRiding();
        passenger.teleportTo(server, exit.getX() + 0.5, exit.getY(), exit.getZ() + 0.5,
            java.util.Set.of(), passenger.getYRot(), passenger.getXRot());
        passenger.setDeltaMovement(horizontal.add(0.0, 0.18, 0.0));
        passenger.hurtMarked = true;
        passenger.resetFallDistance();
        passenger.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false, false));
        DFcraft.taxiReply(passenger, "Поездка отменена. Момо такси исчезло с облаком; бесплатная поездка не списывает алмазы.");
        MomoTaxiService.forget(this);
        dismiss(null);
    }

    private void dismiss(String notice) {
        if (isRemoved()) return;
        getNavigation().stop();
        if (notice != null && owner != null && level() instanceof ServerLevel server) {
            ServerPlayer passenger = server.getServer().getPlayerList().getPlayer(owner);
            if (passenger != null) DFcraft.taxiReply(passenger, notice);
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 14, 0.3, 0.25, 0.3, 0.02);
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.6, getZ(), 6, 0.25, 0.35, 0.25, 0.015);
        }
        MomoTaxiService.forget(this);
        discard();
    }
}
