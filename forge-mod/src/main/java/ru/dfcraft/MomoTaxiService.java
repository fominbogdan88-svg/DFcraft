package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Phone/Telegram entry point and server-side dispatch for Momo Taxi. */
public final class MomoTaxiService {
    private static final Pattern TELEGRAM_ROUTE = Pattern.compile(
        "^(?:момо\\s+такси|momo\\s+taxi|такси|taxi)(?:\\s+(-?\\d{1,8})\\s+(-?\\d{1,8}))?$");
    private static final Pattern TELEGRAM_CANCEL = Pattern.compile("^(?:отмена(?:\\s+такси)?|cancel(?:\\s+taxi)?)$");
    private static final Map<UUID, MomoTaxiEntity> ACTIVE = new HashMap<>();

    public record TaxiView(boolean active, int x, int z) { }

    /** Recognize direct requests sent in the built-in Telegram conversation. */
    static boolean handleTelegram(ServerPlayer player, String submitted) {
        String text = submitted.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (TELEGRAM_CANCEL.matcher(text).matches()) {
            cancel(player);
            return true;
        }
        Matcher request = TELEGRAM_ROUTE.matcher(text);
        if (!request.matches()) return false;
        if (request.group(1) == null) {
            DFcraft.taxiReply(player, "Откройте кнопку «Момо такси» в этой группе и заполните поля X и Z.");
            return true;
        }
        try {
            request(player, Integer.parseInt(request.group(1)), Integer.parseInt(request.group(2)));
        } catch (NumberFormatException ignored) {
            DFcraft.taxiReply(player, "Координаты X и Z должны быть целыми числами.");
        }
        return true;
    }

    static TaxiView view(ServerPlayer player) {
        MomoTaxiEntity taxi = ACTIVE.get(player.getUUID());
        if (taxi == null || taxi.isRemoved() || !taxi.isDriving()) return new TaxiView(false, 0, 0);
        BlockPos destination = taxi.destination();
        return new TaxiView(true, destination.getX(), destination.getZ());
    }

    static int request(ServerPlayer player, String coordinates) {
        String[] parts = coordinates == null ? new String[0] : coordinates.strip().split("[,\\s]+", 3);
        if (parts.length != 2) {
            DFcraft.taxiReply(player, "Укажите ровно две целые координаты: X и Z.");
            return 0;
        }
        try {
            return request(player, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        } catch (NumberFormatException ex) {
            DFcraft.taxiReply(player, "Координаты X и Z должны быть целыми числами.");
            return 0;
        }
    }

    static int request(ServerPlayer player, int x, int z) {
        if (GreyWorld.inside(player) || NazarArena.inside(player)) {
            DFcraft.taxiReply(player, "Момо такси недоступно в Сером мире и на арене Батёка.");
            return 0;
        }
        if (!DFcraft.hasPhone(player)) {
            DFcraft.taxiReply(player, "Для вызова Момо такси нужен телефон в инвентаре.");
            return 0;
        }
        if (!player.isAlive() || player.isSpectator() || player.getVehicle() != null) {
            DFcraft.taxiReply(player, "Нельзя вызвать такси сейчас: выйдите из другого транспорта и попробуйте снова.");
            return 0;
        }
        MomoTaxiEntity existing = ACTIVE.get(player.getUUID());
        if (existing != null && !existing.isRemoved() && existing.isDriving()) {
            DFcraft.taxiReply(player, "Такси уже в пути. Откройте «Момо такси» и отмените текущую поездку.");
            return 0;
        }
        ACTIVE.remove(player.getUUID());
        if (!(player.level() instanceof ServerLevel level)) return 0;

        if (Math.abs(x) > 29_999_984 || Math.abs(z) > 29_999_984) {
            DFcraft.taxiReply(player, "Координаты выходят за безопасные границы мира.");
            return 0;
        }
        BlockPos borderCheck = new BlockPos(x, level.getMinBuildHeight(), z);
        if (!level.getWorldBorder().isWithinBounds(borderCheck)) {
            DFcraft.taxiReply(player, "Пункт назначения находится за границей мира.");
            return 0;
        }

        BlockPos destination = findNonLavaLanding(level, x, z, 4);
        if (destination == null) {
            DFcraft.taxiReply(player, "Не удалось найти точку высадки без лавы у X=" + x + ", Z=" + z +
                " и в радиусе 4 блоков. В лаву такси не высаживает.");
            return 0;
        }
        Vec3 look = player.getLookAngle();
        double horizontalLength = Math.hypot(look.x, look.z);
        double forwardX = horizontalLength < 1.0e-4 ? 0.0 : look.x / horizontalLength;
        double forwardZ = horizontalLength < 1.0e-4 ? 1.0 : look.z / horizontalLength;
        int spawnX = (int)Math.floor(player.getX() + forwardX * 4.0);
        int spawnZ = (int)Math.floor(player.getZ() + forwardZ * 4.0);
        BlockPos spawn = findSafeSurface(level, spawnX, spawnZ, 4);
        if (spawn == null || Math.abs(spawn.getY() - player.getY()) > 4.0) {
            DFcraft.taxiReply(player, "Вызовите такси рядом с безопасной поверхностью, где может остановиться машина.");
            return 0;
        }

        MomoTaxiEntity taxi = DFcraft.MOMO_TAXI.get().create(level);
        if (taxi == null) {
            DFcraft.taxiReply(player, "Не удалось вызвать Момо такси.");
            return 0;
        }
        float yaw = (float)(Math.atan2(-forwardX, forwardZ) * 180.0 / Math.PI);
        taxi.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, yaw, 0.0f);
        if (!level.noCollision(taxi) || !level.addFreshEntity(taxi)) {
            taxi.discard();
            DFcraft.taxiReply(player, "Такси не смогло безопасно остановиться рядом с вами.");
            return 0;
        }
        if (!player.startRiding(taxi, true)) {
            taxi.discard();
            DFcraft.taxiReply(player, "Не удалось посадить вас в такси.");
            return 0;
        }
        taxi.beginTrip(player, destination);
        ACTIVE.put(player.getUUID(), taxi);
        DFcraft.taxiReply(player, "Момо такси едет бесплатно к X=" + destination.getX() + ", Z=" + destination.getZ() + ". Высота выбрана автоматически; лимита расстояния нет.");
        PhoneNetwork.sync(player);
        return 1;
    }

    static int cancel(ServerPlayer player) {
        MomoTaxiEntity taxi = ACTIVE.get(player.getUUID());
        if (taxi == null || taxi.isRemoved() || !taxi.isDriving() || !taxi.belongsTo(player)) {
            DFcraft.taxiReply(player, "Активной поездки Момо такси нет.");
            return 0;
        }
        taxi.cancelRide(player);
        PhoneNetwork.sync(player);
        return 1;
    }

    /** Pick the requested height (or nearest non-lava column) without requiring a safe/solid floor. */
    static BlockPos findNonLavaLanding(ServerLevel level, int centerX, int centerZ, int radius) {
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    BlockPos borderProbe = new BlockPos(x, level.getMinBuildHeight(), z);
                    if (!level.getWorldBorder().isWithinBounds(borderProbe)) continue;
                    level.getChunk(x >> 4, z >> 4);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    if (y <= level.getMinBuildHeight()) y = level.getMinBuildHeight() + 1;
                    if (y + 1 >= level.getMaxBuildHeight()) continue;
                    BlockPos feet = new BlockPos(x, y, z);
                    if (isLava(level, feet.below()) || isLava(level, feet) || isLava(level, feet.above())) continue;
                    return feet;
                }
            }
        }
        return null;
    }

    private static boolean isLava(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.LAVA) || level.getBlockState(pos).is(Blocks.LAVA_CAULDRON);
    }

    static BlockPos findSafeSurface(ServerLevel level, int centerX, int centerZ, int radius) {
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    BlockPos probe = new BlockPos(x, level.getMinBuildHeight(), z);
                    if (!level.getWorldBorder().isWithinBounds(probe)) continue;
                    // The taxi loads only its start, destination, and next waypoint neighborhoods;
                    // this avoids getting stuck because an endpoint chunk was not already loaded.
                    level.getChunk(x >> 4, z >> 4);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    if (y <= level.getMinBuildHeight() || y + 2 >= level.getMaxBuildHeight()) continue;
                    BlockPos feet = new BlockPos(x, y, z);
                    if (!level.getBlockState(feet.below()).blocksMotion() ||
                        !level.getFluidState(feet.below()).isEmpty() ||
                        !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above()) ||
                        !level.isEmptyBlock(feet.above(2)) || !level.getFluidState(feet).isEmpty() ||
                        !level.getFluidState(feet.above()).isEmpty()) continue;
                    return feet;
                }
            }
        }
        return null;
    }

    static void forget(MomoTaxiEntity taxi) {
        if (taxi == null) return;
        UUID owner = taxi.ownerUUID();
        if (owner != null) ACTIVE.remove(owner, taxi);
    }

    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MomoTaxiEntity taxi = ACTIVE.get(player.getUUID());
            if (taxi != null && !taxi.isRemoved()) taxi.abandon();
        }
    }

    @SubscribeEvent public void stopping(ServerStoppingEvent event) {
        for (MomoTaxiEntity taxi : ACTIVE.values()) {
            if (!taxi.isRemoved()) taxi.discard();
        }
        ACTIVE.clear();
    }
}
