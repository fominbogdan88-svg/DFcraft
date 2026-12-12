package ru.dfcraft;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod(DFcraft.ID)
public final class DFcraft {
    public static final String ID = "dfcraft";
    private static final String DATA = "DFcraftState";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> PHONE = ITEMS.register("phone", () -> new Phone(new Item.Properties().stacksTo(1)));
    private final Map<UUID, ServerBossEvent> bars = new HashMap<>();
    private final Map<UUID, WalkSample> walking = new HashMap<>();

    private record WalkSample(Level level, double x, double z) {}

    public DFcraft(FMLJavaModLoadingContext context) {
        ITEMS.register(context.getModEventBus());
        MinecraftForge.EVENT_BUS.register(this);
    }

    private static CompoundTag state(ServerPlayer p) {
        CompoundTag persistent = p.getPersistentData();
        if (!persistent.contains(DATA)) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("dopamine", 60);
            persistent.put(DATA, tag);
        }
        return persistent.getCompound(DATA);
    }

    private static void message(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
    }

    private static Component button(String label, String action) {
        return Component.literal("[" + label + "] ").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/dfcraft " + action)));
    }

    private static boolean hasPhone(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) if (stack.is(PHONE.get())) return true;
        return player.getOffhandItem().is(PHONE.get());
    }

    private static void menu(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("Телефон: ")
                .append(button("TikTok", "tiktok")).append(button("YouTube", "youtube"))
                .append(button("Telegram", "telegram")).append(button("18+", "adult"))
                .append(button("Dota", "dota")).append(button("Пауза", "rest")));
    }

    private static void reward(ServerPlayer p, int dopamine, int addiction, int cooldown) {
        CompoundTag s = state(p);
        if (s.getInt("cooldown") > 0) { message(p, "Телефон ещё занят."); return; }
        s.putInt("dopamine", Math.min(100, s.getInt("dopamine") + dopamine));
        s.putInt("addiction", Math.min(100, s.getInt("addiction") + addiction));
        s.putInt("cooldown", cooldown);
        message(p, "Получен заряд: +" + dopamine);
    }

    private static int action(ServerPlayer p, String action) {
        if (!hasPhone(p)) { message(p, "Нужен телефон в инвентаре."); return 0; }
        CompoundTag s = state(p);
        switch (action) {
            case "menu" -> menu(p);
            case "tiktok" -> {
                if (s.getInt("views") >= 40) { message(p, "Лента больше не радует. ОКТОПУС разблокирован."); break; }
                if (s.getInt("cooldown") == 0) s.putInt("views", s.getInt("views") + 1);
                reward(p, 8, 2, 10);
            }
            case "youtube" -> reward(p, 12, 3, 20);
            case "dota" -> reward(p, 20, 5, 45);
            case "telegram" -> {
                message(p, "Чат игроков: используйте общий чат сервера.");
                if (s.getInt("views") >= 40) p.sendSystemMessage(button("ОКТОПУС", "octopus"));
                else message(p, "ОКТОПУС ещё заблокирован.");
            }
            case "octopus" -> {
                if (s.getInt("views") < 40) { message(p, "ОКТОПУС ещё заблокирован."); break; }
                reward(p, 15, 4, 25);
            }
            case "adult" -> {
                s.putBoolean("confirm", true);
                p.sendSystemMessage(Component.literal("Продолжить? ").append(button("Да", "yes")).append(button("Нет", "no")));
            }
            case "no" -> s.putBoolean("confirm", false);
            case "yes" -> {
                if (!s.getBoolean("confirm")) { message(p, "Сначала откройте подтверждение."); break; }
                s.putBoolean("confirm", false);
                reward(p, 18, 5, 30);
            }
            case "rest" -> {
                if (s.getInt("restCooldown") > 0) { message(p, "Пауза пока недоступна."); break; }
                s.putInt("addiction", Math.max(0, s.getInt("addiction") - 4));
                s.putInt("dopamine", Math.min(100, s.getInt("dopamine") + 5));
                s.putInt("restCooldown", 60);
                message(p, "Вы отложили телефон и отдохнули.");
            }
            default -> message(p, "Неизвестное действие.");
        }
        return 1;
    }

    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dfcraft")
                .then(Commands.argument("action", StringArgumentType.word())
                        .executes(c -> action(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "action")))));
    }

    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag s = state(p);
        if (!s.getBoolean("receivedPhone")) {
            if (p.getInventory().add(new ItemStack(PHONE.get()))) s.putBoolean("receivedPhone", true);
            else message(p, "Освободите место и войдите снова, чтобы получить телефон.");
        }
        ServerBossEvent bar = new ServerBossEvent(Component.literal("Дофамин"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        bar.addPlayer(p);
        bars.put(p.getUUID(), bar);
    }

    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ServerBossEvent bar = bars.remove(id);
        walking.remove(id);
        if (bar != null) bar.removeAllPlayers();
    }

    @SubscribeEvent public void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().contains(DATA))
            event.getEntity().getPersistentData().put(DATA, event.getOriginal().getPersistentData().getCompound(DATA).copy());
    }

    // The finish event is fired after actual consumption, not when eating starts.
    @SubscribeEvent public void food(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) return;
        if (!event.getItem().has(DataComponents.FOOD)) return;
        CompoundTag s = state(p);
        if (s.getInt("foodCooldown") > 0) return;
        s.putInt("dopamine", Math.min(100, s.getInt("dopamine") + 3));
        s.putInt("foodCooldown", 20);
    }

    // A deliberately narrow allowlist avoids rewarding reversible packing recipes.
    @SubscribeEvent public void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) return;
        ItemStack item = event.getCrafting();
        if (!(item.is(Items.CRAFTING_TABLE) || item.is(Items.FURNACE) ||
              item.is(Items.STONE_PICKAXE) || item.is(Items.IRON_PICKAXE) ||
              item.is(Items.SHIELD) || item.is(Items.BOOKSHELF))) return;
        CompoundTag s = state(p);
        if (s.getInt("craftCooldown") > 0) return;
        s.putInt("dopamine", Math.min(100, s.getInt("dopamine") + 1));
        s.putInt("craftCooldown", 15);
    }

    private void trackWalking(ServerPlayer p, CompoundTag s) {
        WalkSample previous = walking.put(p.getUUID(), new WalkSample(p.level(), p.getX(), p.getZ()));
        if (previous == null || previous.level() != p.level() || !p.onGround() || p.isPassenger()
                || p.getAbilities().flying || p.isCreative() || p.isSpectator()) return;
        double dx = p.getX() - previous.x(), dz = p.getZ() - previous.z();
        double distance = Math.sqrt(dx * dx + dz * dz);
        // Ignore teleportation and unusually large one-tick position changes.
        if (distance <= 0 || distance > 0.8) return;
        double total = Math.min(50.0, s.getDouble("walkDistance") + distance);
        if (total >= 50.0 && s.getInt("walkCooldown") == 0) {
            s.putInt("dopamine", Math.min(100, s.getInt("dopamine") + 2));
            s.putInt("addiction", Math.max(0, s.getInt("addiction") - 2));
            s.putInt("walkCooldown", 10);
            total = 0;
        }
        s.putDouble("walkDistance", total);
    }

    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = state(p);
        trackWalking(p, s);
        ServerBossEvent bar = bars.get(p.getUUID());
        if (bar != null) bar.setProgress(Math.clamp(s.getInt("dopamine") / 100f, 0f, 1f));
        int ticks = s.getInt("ticks") + 1;
        s.putInt("ticks", ticks);
        if (ticks % 20 != 0) return;
        for (String timer : new String[]{"cooldown", "restCooldown", "foodCooldown", "craftCooldown", "walkCooldown"})
            if (s.getInt(timer) > 0) s.putInt(timer, s.getInt(timer) - 1);
        int seconds = s.getInt("seconds") + 1;
        if (seconds >= 30) seconds = 0;
        s.putInt("seconds", seconds);
        int addiction = s.getInt("addiction");
        int loss = seconds % 10 == 0 ? 1 : 0;
        if (addiction >= 70 && seconds % 15 == 0) loss++;
        else if (addiction >= 40 && addiction < 70 && seconds == 0) loss++;
        s.putInt("dopamine", Math.max(0, s.getInt("dopamine") - loss));
        if (ticks >= 1200) s.putInt("ticks", 0);
    }

    private static final class Phone extends Item {
        private Phone(Properties properties) { super(properties); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer serverPlayer) menu(serverPlayer);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
    }
}
