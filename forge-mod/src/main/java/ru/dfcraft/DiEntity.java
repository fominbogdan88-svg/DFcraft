package ru.dfcraft;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
        lifetime = stage == 0 ? 40 : stage == 1 ? 60 : 80;
        setNoAi(!approaching);
    }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (tickCount >= lifetime) { discard(); return; }
        if (!approaching || watchedPlayer == null || tickCount % 10 != 0) return;
        ServerPlayer target = server.getServer().getPlayerList().getPlayer(watchedPlayer);
        if (target == null || target.level() != level() || !target.isAlive() ||
            target.isSpectator() || DFcraft.state(target).getInt("dopamine") > 15) {
            getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 30.0f, 30.0f);
        if (distanceToSqr(target) <= 4.0) getNavigation().stop();
        else getNavigation().moveTo(target, 1.0);
    }
}
