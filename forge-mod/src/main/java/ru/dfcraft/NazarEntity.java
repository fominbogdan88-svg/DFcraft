package ru.dfcraft;

import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import org.joml.Vector3f;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Boss health and screen state live on the entity so they survive chunk saves. */
public final class NazarEntity extends Monster {
    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Батёк"),
        BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private static final DustParticleOptions LASER = new DustParticleOptions(new Vector3f(1.0f, 0.05f, 0.05f), 1.4f);
    private Vec3 laserAim;
    private int laserCharge;

    public NazarEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.literal("Батёк"));
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120.0)
            .add(Attributes.ATTACK_DAMAGE, 12.0).add(Attributes.MOVEMENT_SPEED, 0.28)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(5, new RandomStrollGoal(this, 0.8));
        // Only registered encounter participants may be targeted by this isolated boss.
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
            entity -> entity instanceof ServerPlayer player && participant(player)));
    }
    public int screenMask() { return getPersistentData().getInt("nazarScreens"); }
    public void setScreenMask(int mask) { getPersistentData().putInt("nazarScreens", mask); }
    public boolean finalScreen() { return getPersistentData().getBoolean("nazarFinalScreen"); }
    public void setFinalScreen() { getPersistentData().putBoolean("nazarFinalScreen", true); }
    private boolean isDecoy() { return getPersistentData().getBoolean("nazarDecoy"); }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (isDecoy()) return super.hurt(source, amount);
        if (!(source.getEntity() instanceof ServerPlayer attacker) || !participant(attacker)) return false;
        float max = getMaxHealth(), health = getHealth();
        float second = max * 2.0f / 3.0f, third = max / 3.0f;
        if (health <= second && screenMask() != 7) return false;
        if (health <= third && !finalScreen()) return false;
        if (health > second && health - amount < second) amount = health - second;
        else if (health > third && health - amount < third) amount = health - third;
        return super.hurt(source, amount);
    }
    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); if (!isDecoy() && participant(p)) bar.addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }

    private void announce(String text) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer p : server.players())
            if (participant(p) && p.distanceToSqr(this) < 64 * 64) p.sendSystemMessage(Component.literal(text));
    }

    private void spawnDecoy(ServerLevel server) {
        if (server.getEntitiesOfClass(NazarEntity.class, getBoundingBox().inflate(32), NazarEntity::isDecoy).size() >= 2) return;
        for (int i = 0; i < 8; i++) {
            int x = getBlockX() + getRandom().nextInt(9) - 4;
            int z = getBlockZ() + getRandom().nextInt(9) - 4;
            BlockPos pos = new BlockPos(x, getBlockY(), z);
            if (!server.isEmptyBlock(pos) || !server.isEmptyBlock(pos.above()) ||
                !server.isEmptyBlock(pos.above(2)) || !server.isEmptyBlock(pos.above(3)) ||
                !server.getBlockState(pos.below()).blocksMotion()) continue;
            NazarEntity decoy = DFcraft.NAZAR.get().create(server);
            if (decoy == null) return;
            decoy.getPersistentData().putBoolean("nazarDecoy", true);
            decoy.setHealth(1f);
            decoy.moveTo(x + .5, pos.getY(), z + .5, getYRot(), 0);
            if (!server.noCollision(decoy)) continue;
            server.addFreshEntity(decoy);
            return;
        }
    }

    private boolean participant(ServerPlayer p) {
        var state = DFcraft.state(p);
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && state.getBoolean("nazarActive") &&
            state.hasUUID("nazarBoss") && state.getUUID("nazarBoss").equals(getUUID());
    }

    private static final class ParticipantFireball extends SmallFireball {
        private final NazarEntity encounter;
        private ParticipantFireball(ServerLevel level, NazarEntity encounter, Vec3 direction) {
            super(level, encounter, direction);
            this.encounter = encounter;
        }
        @Override protected void onHitEntity(EntityHitResult result) {
            if (!(result.getEntity() instanceof ServerPlayer target) || !encounter.participant(target)) {
                discard();
                return;
            }
            super.onHitEntity(result);
        }
    }

    private void fireVolley(ServerLevel server, Player target, boolean third) {
        Vec3 start = new Vec3(getX(), getEyeY() - .35, getZ());
        Vec3 aim = target.getEyePosition().subtract(start).normalize();
        int count = third ? 3 : 2;
        for (int i = 0; i < count; i++) {
            double angle = (i - (count - 1) / 2.0) * 0.12;
            Vec3 direction = aim.yRot((float)angle).normalize();
            SmallFireball projectile = new ParticipantFireball(server, this, direction);
            projectile.setPos(start.x + direction.x * .85, start.y, start.z + direction.z * .85);
            server.addFreshEntity(projectile);
        }
        server.playSound(null, blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.0f, 0.8f);
    }

    private void shootLaser(ServerLevel server) {
        Vec3 center = new Vec3(getX(), getEyeY() - 0.15, getZ());
        Vec3 forward = laserAim.subtract(center).normalize();
        Vec3 side = new Vec3(-forward.z, 0, forward.x).normalize().scale(.22);
        for (int eye = -1; eye <= 1; eye += 2) {
            Vec3 from = center.add(side.scale(eye));
            Vec3 direction = laserAim.subtract(from).normalize();
            Vec3 end = from.add(direction.scale(30));
            var hit = server.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            Vec3 stopped = hit.getLocation();
            double length = from.distanceTo(stopped);
            for (double d = 0; d < length; d += .28) {
                Vec3 point = from.add(direction.scale(d));
                server.sendParticles(LASER, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
            for (ServerPlayer player : server.players()) {
                if (!participant(player)) continue;
                var collision = player.getBoundingBox().inflate(.1).clip(from, stopped);
                if (collision.isPresent()) player.hurt(server.damageSources().mobAttack(this), 8.0f);
            }
        }
        server.playSound(null, blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.HOSTILE, 1.2f, 0.65f);
    }

    @Override public void tick() {
        super.tick();
        if (getCustomName() == null || !getCustomName().getString().equals("Батёк"))
            setCustomName(Component.literal("Батёк"));
        if (!(level() instanceof ServerLevel server)) return;
        if (isDecoy()) {
            if (tickCount >= 300) discard();
            return;
        }
        bar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0f, 1f));
        boolean second = getHealth() <= getMaxHealth() * 2f / 3f;
        boolean third = getHealth() <= getMaxHealth() / 3f;
        if (second && !getPersistentData().getBoolean("nazarWarnedSecond")) {
            getPersistentData().putBoolean("nazarWarnedSecond", true);
            setGlowingTag(true);
            announce("Батёк защищён экранами! Отключите три светящихся блока по краям зала.");
        }
        if (third && screenMask() == 7 && !getPersistentData().getBoolean("nazarWarnedThird")) {
            getPersistentData().putBoolean("nazarWarnedThird", true);
            announce("Последний щит! Отключите фиолетовый экран в центре зала.");
        }
        if (second && tickCount % 200 == 0) spawnDecoy(server);
        if (laserCharge > 0) {
            laserCharge--;
            if (laserAim != null && laserCharge % 5 == 0)
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, laserAim.x, laserAim.y, laserAim.z, 5, .2, .2, .2, .03);
            if (laserCharge == 0 && laserAim != null) { shootLaser(server); laserAim = null; }
        }
        if (getTarget() instanceof ServerPlayer target && participant(target) && hasLineOfSight(target)) {
            getLookControl().setLookAt(target, 30, 30);
            if (tickCount % (third ? 60 : 90) == 0) fireVolley(server, target, third);
            if (tickCount % (third ? 120 : 180) == 30 && laserCharge == 0) {
                laserAim = target.getEyePosition();
                laserCharge = 25;
                announce("Глаза Батёка светятся! Уклонитесь от лазера!");
                server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0f, 0.65f);
            }
        }
        if (tickCount % 140 == 100) announce("Батёк готовит волну — отойдите!");
        if (tickCount % 140 == 120) {
            for (ServerPlayer p : server.players()) {
                if (!participant(p) || p.distanceToSqr(this) > 25) continue;
                p.hurt(server.damageSources().mobAttack(this), 5.0f);
                p.knockback(0.75, getX() - p.getX(), getZ() - p.getZ());
            }
        }
    }
}
