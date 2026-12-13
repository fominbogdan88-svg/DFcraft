package ru.dfcraft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/** A persistent, passive follower with server-owned feeding and sit/follow controls. */
public class KarinaEntity extends PathfinderMob {
    private static final int MAX_FOOD = 100;
    private static final int LOW_FOOD = 20;
    private static final float BANANA_DROP_CHANCE = 0.10f;
    private static final int FOOD_LOSS_TICKS = 600; // One point per 30 seconds while the entity is ticking.
    private static final int SHOUT_COOLDOWN_TICKS = 1200;
    private static final String INITIALIZED_KEY = "karinaInitialized";
    private static final String FOOD_KEY = "karinaFood";
    private static final String SITTING_KEY = "karinaSitting";
    private static final String FOLLOW_KEY = "karinaFollowTarget";
    private static final String FOOD_CLOCK_KEY = "karinaFoodClock";
    private static final String SHOUT_COOLDOWN_KEY = "karinaShoutCooldown";
    private static final String WHITE_TRAIL_KEY = "karinaWhiteTrailLevel";
    private static final int MAX_WHITE_TRAIL_LEVEL = 8;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> FOOD =
        net.minecraft.network.syncher.SynchedEntityData.defineId(KarinaEntity.class,
            net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> SITTING =
        net.minecraft.network.syncher.SynchedEntityData.defineId(KarinaEntity.class,
            net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);

    private UUID followTarget;
    private boolean persistentStateLoaded;

    public KarinaEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.dfcraft.karina"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0)
            .add(Attributes.MOVEMENT_SPEED, 0.30)
            .add(Attributes.FOLLOW_RANGE, 128.0);
    }

    @Override protected void registerGoals() { }

    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FOOD, MAX_FOOD);
        builder.define(SITTING, false);
    }

    public int foodLevel() { return entityData.get(FOOD); }
    public boolean isSitting() { return entityData.get(SITTING); }
    public UUID followTarget() { return followTarget; }
    protected String companionName() { return "Карина"; }

    int respondToProteinSignal(ServerPlayer player) {
        loadPersistentState();
        setFollowTarget(player.getUUID());
        setSitting(false);
        int next = Math.min(MAX_WHITE_TRAIL_LEVEL,
            Math.max(0, getPersistentData().getInt(WHITE_TRAIL_KEY)) + 1);
        getPersistentData().putInt(WHITE_TRAIL_KEY, next);
        return next;
    }

    void setFollowTarget(UUID target) {
        followTarget = target;
        CompoundTag data = getPersistentData();
        if (target == null) data.remove(FOLLOW_KEY);
        else data.putUUID(FOLLOW_KEY, target);
    }

    private void setFoodLevel(int food) {
        int safeFood = Math.clamp(food, 0, MAX_FOOD);
        entityData.set(FOOD, safeFood);
        getPersistentData().putInt(FOOD_KEY, safeFood);
    }

    private void setSitting(boolean sitting) {
        entityData.set(SITTING, sitting);
        getPersistentData().putBoolean(SITTING_KEY, sitting);
        if (sitting) {
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
        }
    }

    private void loadPersistentState() {
        if (persistentStateLoaded) return;
        CompoundTag data = getPersistentData();
        if (!data.getBoolean(INITIALIZED_KEY)) {
            data.putBoolean(INITIALIZED_KEY, true);
            data.putInt(FOOD_KEY, MAX_FOOD);
            data.putBoolean(SITTING_KEY, false);
            data.putInt(FOOD_CLOCK_KEY, 0);
            data.putInt(SHOUT_COOLDOWN_KEY, 0);
        }
        entityData.set(FOOD, Math.clamp(data.getInt(FOOD_KEY), 0, MAX_FOOD));
        entityData.set(SITTING, data.getBoolean(SITTING_KEY));
        followTarget = data.hasUUID(FOLLOW_KEY) ? data.getUUID(FOLLOW_KEY) : null;
        persistentStateLoaded = true;
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        FoodProperties food = held.get(DataComponents.FOOD);
        if (food != null) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) feed(serverPlayer, held, food);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isStick(held)) {
            if (!level().isClientSide && player instanceof ServerPlayer) {
                loadPersistentState();
                if (player.isShiftKeyDown()) {
                    setFollowTarget(player.getUUID());
                    setSitting(false);
                    player.displayClientMessage(Component.literal(companionName() + " теперь следует за вами."), true);
                } else {
                    boolean sit = !isSitting();
                    setSitting(sit);
                    if (!sit) setFollowTarget(player.getUUID());
                    player.displayClientMessage(Component.literal(sit
                        ? companionName() + " села. Нажмите палкой ещё раз, чтобы она встала; Shift + ПКМ назначает цель следования."
                        : companionName() + " встала и следует за вами."), true);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    private void feed(ServerPlayer player, ItemStack stack, FoodProperties food) {
        loadPersistentState();
        boolean shawarma = stack.is(DFcraft.SHAWARMA.get());
        if (foodLevel() >= MAX_FOOD && !shawarma) {
            player.displayClientMessage(Component.literal(companionName() + " уже сыта."), true);
            return;
        }
        if (foodLevel() < MAX_FOOD) {
            int restored = Math.max(5, food.nutrition() * 10);
            setFoodLevel(foodLevel() + restored);
        }
        if (shawarma) FamilyService.companionFedShawarma(this, player);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        if (foodLevel() > LOW_FOOD) getPersistentData().putInt(SHOUT_COOLDOWN_KEY, 0);
        level().playSound(null, blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.45f, 1.05f);
        player.displayClientMessage(Component.literal("Вы покормили " + companionName() + ": " + foodLevel() + "/" + MAX_FOOD + "."), true);
    }

    private static boolean isStick(ItemStack stack) {
        if (stack.is(Items.STICK)) return true;
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && (id.getPath().endsWith("_stick") || id.getPath().contains("stick"));
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || amount <= 0) return false;
        ServerPlayer attacker = source.getEntity() instanceof ServerPlayer player ? player : null;
        if (attacker == null && source.getDirectEntity() instanceof Projectile projectile &&
            projectile.getOwner() instanceof ServerPlayer shooter) attacker = shooter;
        boolean damaged = super.hurt(source, amount);
        // Count a real player hit attempt even if vanilla invulnerability frames reject
        // the damage packet; the server-side reward helper rate-limits the dopamine.
        if (attacker != null && !attacker.isCreative() && !attacker.isSpectator()) {
            DFcraft.rewardKarinaHit(attacker, companionName());
            if (damaged && !(this instanceof MomoEntity) && getRandom().nextFloat() < BANANA_DROP_CHANCE)
                spawnAtLocation(new ItemStack(DFcraft.BANANA.get()));
        }
        return damaged;
    }

    @Override public boolean isPushable() { return false; }

    @Override public void knockback(double strength, double x, double z) {
        if (!isSitting()) super.knockback(strength, x, z);
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        loadPersistentState();
        tickFood();
        FamilyService.tickCompanion(this);
        emitWhiteTrail(server);
        if (isSitting()) {
            getNavigation().stop();
            setDeltaMovement(0.0, onGround() ? 0.0 : getDeltaMovement().y, 0.0);
            return;
        }
        tickFollowing(server);
    }

    private void emitWhiteTrail(ServerLevel server) {
        int intensity = Math.clamp(getPersistentData().getInt(WHITE_TRAIL_KEY), 0, MAX_WHITE_TRAIL_LEVEL);
        if (intensity <= 0) return;
        int interval = Math.max(2, 10 - intensity);
        if (tickCount % interval != 0) return;

        Vec3 motion = getDeltaMovement();
        double horizontal = Math.hypot(motion.x, motion.z);
        double backX, backZ;
        if (horizontal > 1.0e-4) {
            backX = -motion.x / horizontal;
            backZ = -motion.z / horizontal;
        } else {
            double yaw = Math.toRadians(getYRot());
            backX = Math.sin(yaw);
            backZ = -Math.cos(yaw);
        }
        double x = getX() + backX * 0.5;
        double z = getZ() + backZ * 0.5;
        server.sendParticles(ParticleTypes.WHITE_ASH, x, getY() + 0.2, z,
            2 + intensity * 2, 0.14, 0.08, 0.14, 0.018);
        server.sendParticles(ParticleTypes.END_ROD, x, getY() + 0.32, z,
            Math.max(1, intensity / 2), 0.08, 0.12, 0.08, 0.006);
    }

    private void tickFood() {
        CompoundTag data = getPersistentData();
        int foodClock = data.getInt(FOOD_CLOCK_KEY) + 1;
        if (foodClock >= FOOD_LOSS_TICKS) {
            foodClock = 0;
            if (foodLevel() > 0) setFoodLevel(foodLevel() - 1);
        }
        data.putInt(FOOD_CLOCK_KEY, foodClock);

        int shoutCooldown = Math.max(0, data.getInt(SHOUT_COOLDOWN_KEY) - 1);
        if (foodLevel() <= LOW_FOOD && shoutCooldown == 0) {
            shoutForFood((ServerLevel)level());
            shoutCooldown = SHOUT_COOLDOWN_TICKS;
        } else if (foodLevel() > LOW_FOOD) {
            shoutCooldown = 0;
        }
        data.putInt(SHOUT_COOLDOWN_KEY, shoutCooldown);
    }

    private void shoutForFood(ServerLevel server) {
        server.playSound(null, blockPosition(), SoundEvents.GHAST_SCREAM, SoundSource.NEUTRAL, 0.7f, 1.1f);
        Component shout = Component.literal("НАЗАР ПРИГОТОВЬ ЖРАТЬ");
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) <= 32.0 * 32.0) player.sendSystemMessage(shout);
        }
    }

    private void tickFollowing(ServerLevel server) {
        ServerPlayer target = followTarget == null ? null : server.getServer().getPlayerList().getPlayer(followTarget);
        if (target == null || !target.isAlive() || target.isSpectator() || target.level() != server) {
            target = KarinaService.randomPlayer(server);
            setFollowTarget(target == null ? null : target.getUUID());
        }
        if (target == null) {
            getNavigation().stop();
            return;
        }
        double distance = distanceToSqr(target);
        if (distance > 16.0 * 16.0 && teleportNear(server, target)) return;
        if (distance <= 6.25) {
            getNavigation().stop();
            return;
        }
        if (tickCount % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(target, 1.15);
    }

    private boolean teleportNear(ServerLevel server, ServerPlayer target) {
        var safe = KarinaService.findSafePosition(server, target);
        if (safe == null) return false;
        double oldX = getX(), oldY = getY(), oldZ = getZ();
        float oldYaw = getYRot(), oldPitch = getXRot();
        moveTo(safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5, oldYaw, oldPitch);
        if (!server.noCollision(this)) {
            moveTo(oldX, oldY, oldZ, oldYaw, oldPitch);
            return false;
        }
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        return true;
    }
}
