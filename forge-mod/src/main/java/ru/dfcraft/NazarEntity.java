package ru.dfcraft;

import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Boss health and screen state live on the entity so they survive chunk saves. */
public final class NazarEntity extends Monster {
    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Назар"),
        BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    public NazarEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.literal("Назар"));
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120.0)
            .add(Attributes.ATTACK_DAMAGE, 7.0).add(Attributes.MOVEMENT_SPEED, 0.28)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(5, new RandomStrollGoal(this, 0.8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
    public int screenMask() { return getPersistentData().getInt("nazarScreens"); }
    public void setScreenMask(int mask) { getPersistentData().putInt("nazarScreens", mask); }
    public boolean finalScreen() { return getPersistentData().getBoolean("nazarFinalScreen"); }
    public void setFinalScreen() { getPersistentData().putBoolean("nazarFinalScreen", true); }
    private boolean isDecoy() { return getPersistentData().getBoolean("nazarDecoy"); }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (isDecoy()) return super.hurt(source, amount);
        float max = getMaxHealth(), health = getHealth();
        float second = max * 2.0f / 3.0f, third = max / 3.0f;
        if (health <= second && screenMask() != 7) return false;
        if (health <= third && !finalScreen()) return false;
        if (health > second && health - amount < second) amount = health - second;
        else if (health > third && health - amount < third) amount = health - third;
        return super.hurt(source, amount);
    }
    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); if (!isDecoy()) bar.addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }

    private void announce(String text) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer p : server.players())
            if (p.distanceToSqr(this) < 64 * 64) p.sendSystemMessage(Component.literal(text));
    }

    private void spawnDecoy(ServerLevel server) {
        if (server.getEntitiesOfClass(NazarEntity.class, getBoundingBox().inflate(32), NazarEntity::isDecoy).size() >= 2) return;
        for (int i = 0; i < 8; i++) {
            int x = getBlockX() + getRandom().nextInt(9) - 4;
            int z = getBlockZ() + getRandom().nextInt(9) - 4;
            BlockPos pos = new BlockPos(x, getBlockY(), z);
            if (!server.isEmptyBlock(pos) || !server.isEmptyBlock(pos.above()) ||
                !server.getBlockState(pos.below()).blocksMotion()) continue;
            NazarEntity decoy = DFcraft.NAZAR.get().create(server);
            if (decoy == null) return;
            decoy.getPersistentData().putBoolean("nazarDecoy", true);
            decoy.setHealth(1f);
            decoy.moveTo(x + .5, pos.getY(), z + .5, getYRot(), 0);
            server.addFreshEntity(decoy);
            return;
        }
    }

    @Override public void tick() {
        super.tick();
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
            announce("Назар защищён экранами! Отключите три светящихся блока по краям зала.");
        }
        if (third && screenMask() == 7 && !getPersistentData().getBoolean("nazarWarnedThird")) {
            getPersistentData().putBoolean("nazarWarnedThird", true);
            announce("Последний щит! Отключите фиолетовый экран в центре зала.");
        }
        if (second && tickCount % 200 == 0) spawnDecoy(server);
        if (tickCount % 140 == 100) announce("Назар готовит волну — отойдите!");
        if (tickCount % 140 == 120) {
            for (ServerPlayer p : server.players()) {
                if (p.isSpectator() || p.distanceToSqr(this) > 25) continue;
                p.knockback(0.75, getX() - p.getX(), getZ() - p.getZ());
            }
        }
    }
}
