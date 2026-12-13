package ru.dfcraft;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** A recurring, non-hostile task-giving visitor tied to one player. */
public final class MamoEntity extends PathfinderMob {
    private static final String TARGET_KEY = "dfcraftMamoTarget";
    private static final int LIFETIME_TICKS = 6_000;
    private UUID targetPlayer;

    public MamoEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.dfcraft.mamo"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0)
            .add(Attributes.MOVEMENT_SPEED, 0.24)
            .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    void setTargetPlayer(UUID player) {
        targetPlayer = player;
        if (player == null) getPersistentData().remove(TARGET_KEY);
        else getPersistentData().putUUID(TARGET_KEY, player);
    }

    UUID targetPlayer() {
        if (targetPlayer == null && getPersistentData().hasUUID(TARGET_KEY))
            targetPlayer = getPersistentData().getUUID(TARGET_KEY);
        return targetPlayer;
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
        UUID target = targetPlayer();
        if (target != null && !target.equals(serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(Component.literal("Мамо пришла поговорить с другим игроком."), true);
            return InteractionResult.CONSUME;
        }
        MamoService.interact(serverPlayer, this);
        return InteractionResult.CONSUME;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (tickCount > LIFETIME_TICKS) {
            discard();
            return;
        }
        UUID target = targetPlayer();
        if (target == null) return;
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(target);
        if (player == null || !player.isAlive()) {
            getNavigation().stop();
            return;
        }
        if (player.level() != level()) {
            discard();
            return;
        }
        if (distanceToSqr(player) > 6.25) {
            if (tickCount % 10 == 0) getNavigation().moveTo(player, 0.9);
        } else getNavigation().stop();
    }
}
