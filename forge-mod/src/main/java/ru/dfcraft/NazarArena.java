package ru.dfcraft;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;
import java.util.UUID;

/** Separate opt-in arena. Trial rooms and player data never share global counters. */
public final class NazarArena {
    static final int REQUIRED_ADDICTION = 90;
    private static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath("dfcraft", "nazar_arena"));
    static boolean inside(Player p) { return p.level().dimension().equals(DIMENSION); }
    private static int ox(UUID id) { return ((int)(id.getMostSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static int oz(UUID id) { return ((int)(id.getLeastSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static BlockPos pos(UUID host, int x, int y, int z) { return new BlockPos(ox(host)+x, y, oz(host)+z); }
    private static void say(ServerPlayer p, String s) { p.sendSystemMessage(Component.literal(s)); }
    private static boolean near(ServerPlayer p, BlockPos b) {
        return p.distanceToSqr(b.getX()+.5, b.getY()+.5, b.getZ()+.5) < 20;
    }
    private static NazarEntity boss(ServerLevel level, CompoundTag s) {
        if (!s.hasUUID("nazarBoss")) return null;
        Entity e = level.getEntity(s.getUUID("nazarBoss"));
        return e instanceof NazarEntity n && n.isAlive() ? n : null;
    }
    static void offer(ServerPlayer p) {
        CompoundTag s = DFcraft.state(p);
        if (GreyWorld.inside(p) || inside(p) || s.getBoolean("nazarActive")) { say(p, "Встреча сейчас недоступна."); return; }
        if (s.getInt("addiction") < REQUIRED_ADDICTION) { say(p, "◼ OCTOPUS: пока у нас нет для вас особого предложения."); return; }
        if (!s.getBoolean("nazarAutoEncountered")) {
            say(p, "◼ OCTOPUS: первая встреча состоится автоматически после минуты в обычном мире.");
            return;
        }
        p.sendSystemMessage(Component.literal("◼ OCTOPUS: посетить закрытый офис? ").append(Component.literal("[Начать встречу с Батёком]")
            .withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/batyok start")))));
    }
    private static void build(ServerLevel level, UUID host) {
        for (int x = 0; x <= 26; x++) for (int z = 0; z <= 18; z++) for (int y = 64; y <= 70; y++) {
            boolean wall = x == 0 || x == 26 || z == 0 || z == 18 || y == 64 || y == 70;
            level.setBlockAndUpdate(pos(host,x,y,z), wall ? Blocks.DEEPSLATE_TILES.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        for (int[] p : new int[][]{{4,3},{22,3},{13,15}})
            level.setBlockAndUpdate(pos(host,p[0],65,p[1]), Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(pos(host,13,65,9), Blocks.PURPLE_GLAZED_TERRACOTTA.defaultBlockState());
        for (int[] note : new int[][]{{3, 8}, {13, 12}, {23, 8}})
            level.setBlockAndUpdate(pos(host, note[0], 65, note[1]), Blocks.LECTERN.defaultBlockState());
        for (int x=3; x<25; x+=5) for (int z=3; z<18; z+=5)
            level.setBlockAndUpdate(pos(host,x,70,z), Blocks.SEA_LANTERN.defaultBlockState());
    }
    private static boolean rememberAndMove(ServerPlayer p, ServerLevel arena, UUID host, UUID bossId) {
        CompoundTag s = DFcraft.state(p);
        s.putString("nazarReturnDim", p.level().dimension().location().toString());
        s.putDouble("nazarReturnX", p.getX()); s.putDouble("nazarReturnY", p.getY()); s.putDouble("nazarReturnZ", p.getZ());
        s.putFloat("nazarReturnYaw", p.getYRot()); s.putFloat("nazarReturnPitch", p.getXRot());
        s.putUUID("nazarHost", host); s.putUUID("nazarBoss", bossId); s.putBoolean("nazarActive", true);
        s.putBoolean("nazarWon", false); s.putBoolean("nazarBadgeGranted", false);
        BlockPos entrance = pos(host, 13, 65, 16);
        if (!p.teleportTo(arena, entrance.getX()+.5, entrance.getY(), entrance.getZ()+.5, Set.of(), p.getYRot(), p.getXRot())) {
            s.putBoolean("nazarActive", false);
            return false;
        }
        p.playNotifySound(SoundEvents.ENDERMAN_STARE, SoundSource.AMBIENT, .45f, .7f);
        say(p, "В офисе видны три кафедры с записями Батёка. ПКМ — прочитать.");
        say(p, "Батёк: Ты думал, что выбирал сам? Мы показывали тебе то, что ты хотел увидеть.");
        say(p, "Вы в офисе OCTOPUS. Во второй фазе отключите три экрана, в третьей — центральный.");
        return true;
    }
    static int start(ServerPlayer p) { return start(p, false, false, false); }
    static int startFromMamo(ServerPlayer p) { return start(p, false, true, false); }
    static int startForTesting(ServerPlayer p) { return start(p, false, false, true); }

    private static int start(ServerPlayer p, boolean automatic, boolean forcedByMamo) {
        return start(p, automatic, forcedByMamo, false);
    }

    private static int start(ServerPlayer p, boolean automatic, boolean forcedByMamo, boolean testing) {
        CompoundTag s = DFcraft.state(p);
        if (!testing && !forcedByMamo && s.getInt("addiction") < REQUIRED_ADDICTION) {
            if (!automatic) say(p, "Для встречи нужна зависимость не ниже " + REQUIRED_ADDICTION + "%.");
            return 0;
        }
        if (!testing && !forcedByMamo && !automatic && !s.getBoolean("nazarAutoEncountered")) {
            say(p, "Первая встреча начнётся автоматически после минуты в обычном мире.");
            return 0;
        }
        if (!p.isAlive() || p.isCreative() || p.isSpectator() || GreyWorld.inside(p) || inside(p) || s.getBoolean("nazarActive")) {
            if (!automatic) say(p, "Встреча сейчас недоступна.");
            return 0;
        }
        ServerLevel arena = p.getServer().getLevel(DIMENSION);
        if (arena == null) { say(p, "Офис сейчас недоступен."); return 0; }
        UUID host = p.getUUID();
        BlockPos middle = pos(host,13,65,9);
        AABB bounds = new AABB(middle).inflate(40);
        // Do not overwrite an ongoing fight belonging to this host.
        if (!arena.getEntitiesOfClass(NazarEntity.class,bounds).isEmpty()) { say(p, "Встреча уже идёт."); return 0; }
        build(arena,host);
        NazarEntity n = DFcraft.NAZAR.get().create(arena);
        if (n == null) { say(p, "Не удалось подготовить встречу."); return 0; }
        BlockPos bossSpawn = pos(host, 13, 65, 6);
        n.moveTo(bossSpawn.getX()+.5, 65, bossSpawn.getZ()+.5, 0, 0);
        if (!arena.addFreshEntity(n)) { n.discard(); return 0; }
        if (!rememberAndMove(p,arena,host,n.getUUID())) { n.discard(); say(p, "Не удалось телепортироваться в офис."); return 0; }
        s.putBoolean("nazarAutoEncountered", true);
        s.putInt("nazarAutoSeconds", 0);
        if (forcedByMamo) s.putBoolean("nazarFromMamo", true);
        PhoneNetwork.sync(p);
        for (ServerPlayer other : p.getServer().getPlayerList().getPlayers()) {
            if (other == p) continue;
            other.sendSystemMessage(Component.literal(p.getGameProfile().getName()+" участвует в бою с Батёком. Присоединиться: /batyok join " + p.getGameProfile().getName()));
            PhoneNetwork.sync(other);
        }
        return 1;
    }
    static int join(ServerPlayer p, ServerPlayer host) {
        if (p == host || !p.isAlive() || p.isCreative() || p.isSpectator() || GreyWorld.inside(p) ||
            inside(p) || DFcraft.state(p).getBoolean("nazarActive")) {
            say(p, "Нельзя присоединиться к этой встрече сейчас."); return 0;
        }
        CompoundTag h = DFcraft.state(host);
        ServerLevel arena = p.getServer().getLevel(DIMENSION);
        if (arena == null || !h.getBoolean("nazarActive") || !inside(host) || !h.hasUUID("nazarHost")) {
            say(p, "У этого игрока нет активной встречи с Батёком."); return 0;
        }
        NazarEntity n = boss(arena,h);
        if (n == null) { say(p, "Встреча уже завершилась."); return 0; }
        if (!rememberAndMove(p,arena,h.getUUID("nazarHost"),n.getUUID())) return 0;
        CompoundTag state = DFcraft.state(p);
        state.putBoolean("nazarAutoEncountered", true);
        state.putInt("nazarAutoSeconds", 0);
        PhoneNetwork.sync(p);
        return 1;
    }
    private static boolean goBack(ServerPlayer p, boolean victory) {
        CompoundTag s = DFcraft.state(p);
        if (!s.getBoolean("nazarActive")) return false;
        ResourceLocation dim = ResourceLocation.tryParse(s.getString("nazarReturnDim"));
        ServerLevel target = dim == null ? null : p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,dim));
        BlockPos safe = target == null ? null : SafeReturn.find(target,
            s.getDouble("nazarReturnX"), s.getDouble("nazarReturnY"), s.getDouble("nazarReturnZ"), 6);
        if (safe == null) {
            target = p.getServer().overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            safe = SafeReturn.find(target, spawn.getX() + .5, spawn.getY() + 1, spawn.getZ() + .5, 16);
        }
        if (target == null || safe == null || !p.teleportTo(target, safe.getX() + .5, safe.getY(), safe.getZ() + .5,
                Set.of(), s.getFloat("nazarReturnYaw"), s.getFloat("nazarReturnPitch"))) return false;
        s.putBoolean("nazarActive",false);
        if (victory && s.hasUUID("nazarBoss") &&
            (!s.hasUUID("nazarXpRewardedBoss") || !s.getUUID("nazarXpRewardedBoss").equals(s.getUUID("nazarBoss")))) {
            s.putUUID("nazarXpRewardedBoss", s.getUUID("nazarBoss"));
            if (p.level() instanceof ServerLevel returnLevel)
                net.minecraft.world.entity.ExperienceOrb.award(returnLevel, p.position(), 500);
            say(p, "Награда за победу над Батёком: 500 очков опыта.");
        }
        if (victory && s.getBoolean("nazarFromMamo")) {
            s.putBoolean("nazarFromMamo", false);
            s.putBoolean("mamoArcComplete", true);
            say(p, "История Мамо завершена. Больше она не будет лишать вас вещей.");
        } else if (!victory && s.getBoolean("nazarFromMamo")) {
            s.putBoolean("nazarFromMamo", false);
            s.putBoolean("mamoBossTriggered", false);
            s.putInt("mamoBossRetrySeconds", 120);
            say(p, "Мамо: бой окончен. Подготовьтесь и попробуйте снова через две минуты.");
        }
        if (victory && !s.getBoolean("nazarBadgeGranted")) {
            s.putBoolean("nazarBadgeGranted",true);
            var badge = DFcraft.NAZAR_BADGE.get().getDefaultInstance();
            if (!p.getInventory().add(badge)) p.drop(badge,false);
            say(p,"Батёк побеждён. Значок OCTOPUS — ваш.");
            if (!s.getBoolean("storyNazarVictory")) {
                s.putBoolean("storyNazarVictory", true);
                DFcraft.storyOctopus(p, "Батёк ошибался. Мы не хотим тебя удерживать. Мы просто знаем, что тебе ещё понадобится помощь.");
            }
        } else if (!victory) say(p,"Встреча закончена. Вы вернулись обратно.");
        if (victory) MomoService.unlockAfterVictory(p);
        PhoneNetwork.sync(p);
        return true;
    }
    static int emergencyEscape(ServerPlayer p) {
        if (!DFcraft.state(p).getBoolean("nazarActive")) return 0;
        return goBack(p, false) ? 1 : 0;
    }
    private static void registerEncounterCommand(RegisterCommandsEvent event, String literal) {
        event.getDispatcher().register(Commands.literal(literal)
            .executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                if (DFcraft.state(p).getBoolean("nazarAutoEncountered"))
                    say(p, "Используйте /batyok start для повторной встречи или /batyok join <ник> для входа в существующую.");
                else
                    say(p, "Первая встреча с Батёком начнётся автоматически после минуты в обычном мире; используйте /batyok join <ник>, чтобы присоединиться к активной.");
                return 1;
            })
            .then(Commands.literal("start").executes(c -> start(c.getSource().getPlayerOrException())))
            .then(Commands.literal("join").then(Commands.argument("host",EntityArgument.player())
                .executes(c -> join(c.getSource().getPlayerOrException(),EntityArgument.getPlayer(c,"host"))))));
    }

    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        registerEncounterCommand(event, "batyok");
        // Keep the old root command so existing players and scripts continue to work.
        registerEncounterCommand(event, "nazar");
    }
    @SubscribeEvent public void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inside(p) || event.getHand()!=InteractionHand.MAIN_HAND) return;
        event.setCanceled(true);
        CompoundTag s=DFcraft.state(p);
        if (!s.getBoolean("nazarActive") || !s.hasUUID("nazarHost")) return;
        UUID host=s.getUUID("nazarHost");
        int[][] notePositions = {{3,8},{13,12},{23,8}};
        String[] notes = {
            "Запись Батёка 1: OCTOPUS начинался как проект помощи. Мы хотели, чтобы никто больше не чувствовал пустоты.",
            "Запись Батёка 2: Чем дольше человек пользуется телефоном, тем больше ему нужно. Некоторые называют это зависимостью. Нам сказали называть это заботой.",
            "Запись Батёка 3: Ди не работает на нас. Он приходит, когда всё заканчивается. Руководство боится, что он однажды отпустит их всех."
        };
        for (int i = 0; i < notePositions.length; i++) {
            BlockPos note = pos(host, notePositions[i][0], 65, notePositions[i][1]);
            if (event.getPos().equals(note) && near(p, note)) {
                say(p, notes[i]);
                s.putInt("nazarNotesRead", s.getInt("nazarNotesRead") | (1 << i));
                p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .3f, .8f);
                return;
            }
        }
        NazarEntity n=boss((ServerLevel)p.level(),s);
        if (n==null) return;
        if (n.getHealth()<=n.getMaxHealth()*2f/3f && n.screenMask()!=7) {
            int[][] screens={{4,3},{22,3},{13,15}};
            for (int i=0;i<screens.length;i++) {
                BlockPos screen=pos(host,screens[i][0],65,screens[i][1]);
                int bit=1<<i;
                if (event.getPos().equals(screen) && near(p,screen) && (n.screenMask()&bit)==0) {
                    n.setScreenMask(n.screenMask()|bit);
                    ((ServerLevel)p.level()).setBlockAndUpdate(screen,Blocks.GRAY_CONCRETE.defaultBlockState());
                    say(p,"Экран отключён (" + Integer.bitCount(n.screenMask()) + "/3).");
                    if (n.screenMask() == 7) say(p,"Щит временно снят — атакуйте Батёка!");
                    return;
                }
            }
        }
        BlockPos last=pos(host,13,65,9);
        if (event.getPos().equals(last) && near(p,last) && n.screenMask()==7 &&
            n.getHealth()<=n.getMaxHealth()/3f && !n.finalScreen()) {
            n.setFinalScreen();
            ((ServerLevel)p.level()).setBlockAndUpdate(last,Blocks.GRAY_CONCRETE.defaultBlockState());
            say(p,"Щит Батёка снят.");
        }
    }
    @SubscribeEvent public void breakBlock(BlockEvent.BreakEvent e) { if(e.getPlayer() instanceof ServerPlayer p && inside(p)) e.setCanceled(true); }
    @SubscribeEvent public void placeBlock(BlockEvent.EntityPlaceEvent e) { if(e.getEntity() instanceof ServerPlayer p && inside(p)) e.setCanceled(true); }
    @SubscribeEvent public void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof NazarEntity n) || n.getPersistentData().getBoolean("nazarDecoy") ||
            !(n.level() instanceof ServerLevel level) || !level.dimension().equals(DIMENSION)) return;
        NazarResults.of(level).record(n.getUUID());
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            CompoundTag s=DFcraft.state(p);
            if (s.getBoolean("nazarActive") && s.hasUUID("nazarBoss") && s.getUUID("nazarBoss").equals(n.getUUID())) {
                s.putBoolean("nazarWon",true);
                if (inside(p)) goBack(p,true);
            }
        }
    }
    @SubscribeEvent public void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && DFcraft.state(p).getBoolean("nazarActive")) goBack(p,false);
    }
    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s=DFcraft.state(p);
        if (p.tickCount % 20 == 0 && !s.getBoolean("nazarAutoEncountered")) {
            boolean eligible = !s.getBoolean("freedom") && !s.getBoolean("nazarActive") &&
                !p.isCreative() && !p.isSpectator() && p.isAlive() &&
                p.level().dimension().equals(Level.OVERWORLD) && s.getInt("addiction") >= REQUIRED_ADDICTION;
            if (!eligible) s.putInt("nazarAutoSeconds", 0);
            else {
                int elapsed = s.getInt("nazarAutoSeconds") + 1;
                s.putInt("nazarAutoSeconds", elapsed);
                if (elapsed == 1) say(p, "OCTOPUS: Мы давно наблюдаем за вами. Скоро состоится встреча.");
                if (elapsed == 50) say(p, "OCTOPUS: Приготовьтесь. Батёк уже ждёт вас.");
                if (elapsed >= 60) {
                    if (start(p, true, false) != 1) s.putInt("nazarAutoSeconds", 45);
                }
            }
        }
        if (p.tickCount % 100 != 0 || !s.getBoolean("nazarActive")) return;
        ServerLevel arena = p.getServer().getLevel(DIMENSION);
        boolean savedVictory = arena != null && s.hasUUID("nazarBoss") && NazarResults.of(arena).won(s.getUUID("nazarBoss"));
        if (s.getBoolean("nazarWon") || savedVictory) { goBack(p,true); return; }
        if (inside(p) && boss((ServerLevel)p.level(),s)==null) goBack(p,false);
    }
}
