package ru.dfcraft;

import net.minecraft.network.chat.Component;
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
    @Override public boolean hurt(DamageSource source, float amount) {
        float max = getMaxHealth(), health = getHealth();
        float second = max * 2.0f / 3.0f, third = max / 3.0f;
        if (health <= second && screenMask() != 7) return false;
        if (health <= third && !finalScreen()) return false;
        if (health > second && health - amount < second) amount = health - second;
        else if (health > third && health - amount < third) amount = health - third;
        return super.hurt(source, amount);
    }
    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); bar.addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide()) bar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0f, 1f));
    }
}
