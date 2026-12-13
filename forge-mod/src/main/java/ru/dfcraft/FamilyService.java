package ru.dfcraft;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Vector3f;

/** Shawarma pairing, the brief birth event, and the parents' temporary grief trail. */
public final class FamilyService {
    private static final String PENDING_PLAYER_KEY = "dfcraftFamilyPendingPlayer";
    private static final String PENDING_EXPIRES_KEY = "dfcraftFamilyPendingExpiresAt";
    private static final String BIRTH_DUE_KEY = "dfcraftFamilyBirthDueAt";
    private static final String PARTNER_PLAYER_KEY = "dfcraftFamilyPartnerPlayer";
    private static final String ACTIVE_SON_KEY = "dfcraftFamilyActiveSon";
    private static final String GRIEF_TICKS_KEY = "dfcraftFamilyGriefTicks";
    private static final String WHITE_TRAIL_KEY = "karinaWhiteTrailLevel";
    private static final String DEATH_HANDLED_KEY = "dfcraftSonDeathHandled";
    private static final int PAIRING_WINDOW_TICKS = 60 * 20;
    private static final int BIRTH_DELAY_TICKS = 5 * 20;
    private static final int GRIEF_DURATION_TICKS = 60 * 20;
    private static final DustParticleOptions GRIEF_DUST =
        new DustParticleOptions(new Vector3f(0.16f, 0.42f, 1.0f), 1.35f);

    public FamilyService() { }

    static void companionFedShawarma(KarinaEntity companion, ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || GreyWorld.inside(player) ||
            NazarArena.inside(player) || !(companion.level() instanceof ServerLevel level)) return;

        CompoundTag data = companion.getPersistentData();
        long now = level.getGameTime();
        if (data.hasUUID(ACTIVE_SON_KEY) || data.getLong(BIRTH_DUE_KEY) > now) {
            player.displayClientMessage(Component.literal(companion.companionName() +
                " сейчас занята заботой о сыне."), true);
            return;
        }
        if (data.hasUUID(PENDING_PLAYER_KEY) && data.getLong(PENDING_EXPIRES_KEY) > now) {
            player.displayClientMessage(Component.literal(companion.companionName() +
                " уже ждёт, пока её партнёр съест шаурму."), true);
            return;
        }

        data.putUUID(PENDING_PLAYER_KEY, player.getUUID());
        data.putLong(PENDING_EXPIRES_KEY, now + PAIRING_WINDOW_TICKS);
        companion.setFollowTarget(player.getUUID());
        player.displayClientMessage(Component.literal("Вы угостили " + companion.companionName() +
            " шаурмой. Съешьте ещё одну в течение минуты, чтобы началось событие."), true);
    }

    /** Called only after Minecraft confirms the player has actually eaten the shawarma. */
    static void playerAteShawarma(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || GreyWorld.inside(player) ||
            NazarArena.inside(player) || !(player.level() instanceof ServerLevel level)) return;

        long now = level.getGameTime();
        KarinaEntity selected = null;
        double nearest = Double.MAX_VALUE;
        for (KarinaEntity companion : level.getEntitiesOfClass(KarinaEntity.class,
                player.getBoundingBox().inflate(64.0))) {
            CompoundTag data = companion.getPersistentData();
            if (!data.hasUUID(PENDING_PLAYER_KEY) ||
                !data.getUUID(PENDING_PLAYER_KEY).equals(player.getUUID())) continue;
            long expiresAt = data.getLong(PENDING_EXPIRES_KEY);
            if (expiresAt <= now || data.getLong(BIRTH_DUE_KEY) > now || data.hasUUID(ACTIVE_SON_KEY)) continue;
            double distance = player.distanceToSqr(companion);
            if (distance < nearest) {
                nearest = distance;
                selected = companion;
            }
        }
        if (selected == null) return;

        CompoundTag data = selected.getPersistentData();
        data.remove(PENDING_PLAYER_KEY);
        data.remove(PENDING_EXPIRES_KEY);
        data.putUUID(PARTNER_PLAYER_KEY, player.getUUID());
        data.putLong(BIRTH_DUE_KEY, now + BIRTH_DELAY_TICKS);
        player.displayClientMessage(Component.literal("Шаурма принята. Через несколько секунд у " +
            selected.companionName() + " родится сын."), true);
    }

    /** Server-ticked from the shared Karina/Momo companion base class. */
    static void tickCompanion(KarinaEntity companion) {
        if (!(companion.level() instanceof ServerLevel level)) return;
        CompoundTag data = companion.getPersistentData();
        long now = level.getGameTime();

        long pendingExpires = data.getLong(PENDING_EXPIRES_KEY);
        if (pendingExpires > 0L && pendingExpires <= now && data.hasUUID(PENDING_PLAYER_KEY)) {
            UUID playerId = data.getUUID(PENDING_PLAYER_KEY);
            data.remove(PENDING_PLAYER_KEY);
            data.remove(PENDING_EXPIRES_KEY);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
            if (player != null) player.displayClientMessage(Component.literal(
                "Время для шаурмы истекло. Попробуйте снова: угостите " + companion.companionName() +
                    " и затем съешьте свою порцию."), true);
        }

        long birthDue = data.getLong(BIRTH_DUE_KEY);
        if (birthDue > 0L && birthDue <= now) {
            if (data.hasUUID(ACTIVE_SON_KEY)) {
                data.remove(BIRTH_DUE_KEY);
            } else if (!spawnSon(companion, level)) {
                data.putLong(BIRTH_DUE_KEY, now + 20L);
            }
        }

        int griefTicks = data.getInt(GRIEF_TICKS_KEY);
        if (griefTicks <= 0) return;
        if (companion.tickCount % 5 == 0) emitGriefParticles(companion, level);
        data.putInt(GRIEF_TICKS_KEY, griefTicks - 1);
    }

    private static boolean spawnSon(KarinaEntity parent, ServerLevel level) {
        SonEntity son = DFcraft.SON.get().create(level);
        if (son == null) return false;
        BlockPos spawn = findChildSpawn(level, parent.blockPosition());
        if (spawn == null) {
            son.discard();
            return false;
        }
        son.setParent(parent);
        son.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, parent.getYRot(), 0.0f);
        if (!level.noCollision(son) || !level.addFreshEntity(son)) {
            son.discard();
            return false;
        }

        CompoundTag data = parent.getPersistentData();
        UUID parentPlayer = data.hasUUID(PARTNER_PLAYER_KEY) ? data.getUUID(PARTNER_PLAYER_KEY) : null;
        data.putUUID(ACTIVE_SON_KEY, son.getUUID());
        data.remove(BIRTH_DUE_KEY);
        if (parentPlayer != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(parentPlayer);
            if (player != null) player.displayClientMessage(Component.literal(
                "У " + parent.companionName() + " родился маленький сын. Он останется рядом ненадолго."), false);
        }
        level.playSound(null, son.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
            net.minecraft.sounds.SoundSource.NEUTRAL, 0.45f, 1.3f);
        return true;
    }

    private static BlockPos findChildSpawn(ServerLevel level, BlockPos origin) {
        int[] verticalOffsets = {0, 1, -1, 2, -2};
        for (int radius = 1; radius <= 4; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy : verticalOffsets) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() + 1 >= level.getMaxBuildHeight() ||
                            !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) ||
                            !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above()) ||
                            !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty() ||
                            !level.getBlockState(pos.below()).blocksMotion()) continue;
                        return pos.immutable();
                    }
                }
            }
        }
        return null;
    }

    private static void emitGriefParticles(KarinaEntity companion, ServerLevel level) {
        double x = companion.getX();
        double y = companion.getY();
        double z = companion.getZ();
        level.sendParticles(GRIEF_DUST, x, y + 0.85, z, 8, 0.48, 0.65, 0.48, 0.018);
        level.sendParticles(ParticleTypes.DRIPPING_WATER, x, y + 1.8, z,
            7, 0.62, 0.45, 0.62, 0.025);
        level.sendParticles(ParticleTypes.SPLASH, x, y + 0.15, z,
            2, 0.45, 0.08, 0.45, 0.015);
    }

    @SubscribeEvent
    public void sonDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof SonEntity son) sonDied(son);
    }

    static void sonDied(SonEntity son) {
        CompoundTag childData = son.getPersistentData();
        if (childData.getBoolean(DEATH_HANDLED_KEY)) return;
        childData.putBoolean(DEATH_HANDLED_KEY, true);
        UUID parentId = son.parentUUID();
        if (parentId == null || !(son.level() instanceof ServerLevel level)) return;
        Entity entity = level.getEntity(parentId);
        if (!(entity instanceof KarinaEntity parent)) return;

        CompoundTag data = parent.getPersistentData();
        if (data.hasUUID(ACTIVE_SON_KEY) && data.getUUID(ACTIVE_SON_KEY).equals(son.getUUID()))
            data.remove(ACTIVE_SON_KEY);
        data.remove(BIRTH_DUE_KEY);
        data.putInt(GRIEF_TICKS_KEY, GRIEF_DURATION_TICKS);
        data.putInt(WHITE_TRAIL_KEY, Math.max(1, data.getInt(WHITE_TRAIL_KEY)));
        if (son.tickCount > 0) {
            level.sendParticles(GRIEF_DUST, parent.getX(), parent.getY() + 0.9, parent.getZ(),
                36, 0.8, 0.7, 0.8, 0.05);
        }

        UUID partnerId = data.hasUUID(PARTNER_PLAYER_KEY) ? data.getUUID(PARTNER_PLAYER_KEY) : null;
        data.remove(PARTNER_PLAYER_KEY);
        if (partnerId != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(partnerId);
            if (player != null) player.displayClientMessage(Component.literal(parent.companionName() +
                " потеряла сына. Синие частицы и дождь останутся на минуту; её белый след сохранится."), false);
        }
    }
}
