package ru.dfcraft;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** A silent, non-hostile apparition which only approaches during the final stage. */
public final class DiEntity extends PathfinderMob {
    private UUID watchedPlayer;
    private boolean approaching;
    private int lifetime = 50;

    public DiEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setSilent(true);
    }

    void configure(ServerPlayer player, int stage) {
        watchedPlayer = player.getUUID();
        approaching = stage >= 2;
        lifetime = stage == 0 ? 100 : stage == 1 ? 80 : 60;
        setNoAi(!approaching);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (amount > 0 && source.getEntity() instanceof ServerPlayer player &&
            player.getUUID().equals(watchedPlayer) && GreyWorld.inside(player) && GreyWorld.strikeDi(player)) {
            discard();
            return true;
        }
        return false;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (tickCount >= lifetime) { discard(); return; }
        // Do not push, trap, or damage players: vanish when anyone gets too close.
        if (!level().dimension().equals(GreyWorld.DIMENSION)) for (ServerPlayer player : server.players()) {
            if (!player.isSpectator() && player.isAlive() && distanceToSqr(player) < 9.0) {
                player.playNotifySound(SoundEvents.ENDERMAN_TELEPORT, SoundSource.AMBIENT, 0.35f, 0.65f);
                discard();
                return;
            }
        }
        if (!approaching || watchedPlayer == null || tickCount % 10 != 0) return;
        ServerPlayer target = server.getServer().getPlayerList().getPlayer(watchedPlayer);
        if (target == null || target.level() != level() || !target.isAlive() ||
            target.isSpectator() || DFcraft.state(target).getInt("dopamine") > 15) {
            getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 30.0f, 30.0f);
        if (distanceToSqr(target) <= 12.25) getNavigation().stop();
        else getNavigation().moveTo(target, 1.0);
    }
}
