package ru.dfcraft;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import ru.dfcraft.client.PhoneScreen;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod(DFcraft.ID)
public final class DFcraft {
    public static final String ID = "dfcraft";
    private static final String DATA = "DFcraftState";
    private static final int SOURCE_TOLERANCE_MAX = 75;
    private static final int SOURCE_TOLERANCE_PER_REWARD = 5;
    private static final long SOURCE_TOLERANCE_RECOVERY_MS = 60_000L;
    private static final int DOPAMINE_GAIN_MULTIPLIER_NUMERATOR = 5;
    private static final int DOPAMINE_GAIN_MULTIPLIER_DENOMINATOR = 2;
    private static final int SUGAR_EFFECT_DURATION_MULTIPLIER = 5;
    private static final int ADDICTION_GAIN_RATE_NUMERATOR = 5;
    private static final int ADDICTION_GAIN_RATE_DENOMINATOR = 3;
    private static final ResourceLocation LOW_POTASSIUM_SCALE_MODIFIER =
        ResourceLocation.fromNamespaceAndPath(ID, "low_potassium_player_scale");
    private static final int DOPAMINE_DECAY_SPEED_MULTIPLIER = 2;
    private static final int PODIK_RECOVERY_PENALTY_SECONDS = 300;
    private static final int NAZAR_POD_DOPAMINE_BASE = 10;
    private static final int NAZAR_POD_ADDICTION_BASE = 4;
    private static final int DANILA_POD_DOPAMINE_BASE = 16;
    private static final int DANILA_POD_ADDICTION_BASE = 8;
    private static final String SHAWARMA_SHIELD_MARKER = "dfcraftTemporaryShawarmaShield";
    private static final int SHAWARMA_SHIELD_DURATION_TICKS = 80;
    // A lightweight successful call costs 10 g, separate from the 20 g shawarma recipe; failures cost nothing.
    private static final int KARINA_SIGNAL_PROTEIN_COST_GRAMS = 10;
    private static final int HAPPINESS_BAR_MAX_SECONDS = 300;
    private static final int PROTEIN_OVERLOAD_DURATION_TICKS = 120 * 20;
    private static final int PROTEIN_OVERLOAD_WARNING_TICKS = 30 * 20;
    private static final float PROTEIN_OVERLOAD_EXPLOSION_POWER = 12.0f;
    private static final int DOUBLE_WHOPPER_SPAM_LIMIT = 8;
    private static final long DOUBLE_WHOPPER_SPAM_WINDOW_MS = 30_000L;
    private static final long DOUBLE_WHOPPER_MUTE_MS = 600_000L;
    private static final int TIKTOK_MAX_VIEWS = 40;
    private static final long TIKTOK_MIN_VIDEO_MS = 250L;
    private static final long TIKTOK_MAX_VIDEO_MS = 86_400_000L;
    private static final long TIKTOK_COMPLETION_GRACE_MS = 750L;
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final RegistryObject<Block> OCTOPUS_BANNER = BLOCKS.register("octopus_banner", () ->
        new OctopusBannerBlock(BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.WOOL)));
    public static final RegistryObject<Item> OCTOPUS_BANNER_ITEM = ITEMS.register("octopus_banner", () ->
        new BlockItem(OCTOPUS_BANNER.get(), new Item.Properties()));
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<DiEntity>> DI = ENTITIES.register("di", () ->
        EntityType.Builder.of(DiEntity::new, MobCategory.CREATURE).sized(0.6f, 1.8f).clientTrackingRange(10).build("di"));
    public static final RegistryObject<EntityType<NazarEntity>> NAZAR = ENTITIES.register("nazar", () ->
        EntityType.Builder.of(NazarEntity::new, MobCategory.MONSTER).sized(1.2f, 3.6f).clientTrackingRange(10).build("nazar"));
    public static final RegistryObject<EntityType<MomoTaxiEntity>> MOMO_TAXI = ENTITIES.register("momo_taxi", () ->
        EntityType.Builder.of(MomoTaxiEntity::new, MobCategory.MISC).sized(2.2f, 2.2f)
            .clientTrackingRange(32).updateInterval(2).build("momo_taxi"));
    public static final RegistryObject<EntityType<KarinaEntity>> KARINA = ENTITIES.register("karina", () ->
        EntityType.Builder.of(KarinaEntity::new, MobCategory.CREATURE).sized(0.6f, 1.8f)
            .clientTrackingRange(10).updateInterval(3).build("karina"));
    public static final RegistryObject<EntityType<MomoEntity>> MOMO = ENTITIES.register("momo", () ->
        EntityType.Builder.of(MomoEntity::new, MobCategory.CREATURE).sized(0.6f, 1.8f)
            .clientTrackingRange(10).updateInterval(3).build("momo"));
    public static final RegistryObject<EntityType<SonEntity>> SON = ENTITIES.register("son", () ->
        EntityType.Builder.of(SonEntity::new, MobCategory.CREATURE).sized(0.3f, 0.75f)
            .clientTrackingRange(8).updateInterval(3).build("son"));
    public static final RegistryObject<EntityType<MamoEntity>> MAMO = ENTITIES.register("mamo", () ->
        EntityType.Builder.of(MamoEntity::new, MobCategory.CREATURE).sized(0.6f, 1.95f)
            .clientTrackingRange(10).updateInterval(3).build("mamo"));
    public static final RegistryObject<Item> NAZAR_BADGE = ITEMS.register("nazar_badge", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PHONE = ITEMS.register("phone", () -> new Phone(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PHONE_GROWN_1 = ITEMS.register("phone_grown_1", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PHONE_GROWN_2 = ITEMS.register("phone_grown_2", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PHONE_GROWN_3 = ITEMS.register("phone_grown_3", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SPARK = ITEMS.register("sugar_spark", () -> new OctopusSugar(25, 8, 0));
    public static final RegistryObject<Item> WAVE = ITEMS.register("sugar_wave", () -> new OctopusSugar(40, 15, 1));
    public static final RegistryObject<Item> BLACK = ITEMS.register("sugar_black", () -> new OctopusSugar(60, 25, 2));
    public static final RegistryObject<Item> NAZAR_POD = ITEMS.register("nazar_pod", () ->
        new NazarPod(new Item.Properties().stacksTo(1).durability(6)));
    public static final RegistryObject<Item> DANILA_POD = ITEMS.register("danila_pod", () ->
        new DanilaPod(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SHAWARMA = ITEMS.register("shawarma", Shawarma::new);
    public static final RegistryObject<Item> BANANA = ITEMS.register("banana", Banana::new);
    public static final RegistryObject<Item> SURGE_PICKAXE = ITEMS.register("surge_pickaxe", () ->
        new PickaxeItem(Tiers.DIAMOND, new Item.Properties().attributes(PickaxeItem.createAttributes(Tiers.DIAMOND, 1, -2.8f))));
    public static final RegistryObject<Item> SURGE_AXE = ITEMS.register("surge_axe", () ->
        new AxeItem(Tiers.DIAMOND, new Item.Properties().attributes(AxeItem.createAttributes(Tiers.DIAMOND, 5f, -3f))));
    public static final RegistryObject<Item> SURGE_SHOVEL = ITEMS.register("surge_shovel", () ->
        new ShovelItem(Tiers.DIAMOND, new Item.Properties().attributes(ShovelItem.createAttributes(Tiers.DIAMOND, 1.5f, -3f))));
    public static final RegistryObject<Item> SURGE_HOE = ITEMS.register("surge_hoe", () ->
        new HoeItem(Tiers.DIAMOND, new Item.Properties().attributes(HoeItem.createAttributes(Tiers.DIAMOND, -3, 0f))));
    public static final RegistryObject<Item> SURGE_SWORD = ITEMS.register("surge_sword", () ->
        new SwordItem(Tiers.DIAMOND, new Item.Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND, 3, -2.4f))));
    public static final RegistryObject<Item> SURGE_NETHERITE_PICKAXE = ITEMS.register("surge_netherite_pickaxe", () ->
        new PickaxeItem(Tiers.NETHERITE, new Item.Properties().attributes(PickaxeItem.createAttributes(Tiers.NETHERITE, 1, -2.8f))));
    public static final RegistryObject<Item> SURGE_NETHERITE_AXE = ITEMS.register("surge_netherite_axe", () ->
        new AxeItem(Tiers.NETHERITE, new Item.Properties().attributes(AxeItem.createAttributes(Tiers.NETHERITE, 5f, -3f))));
    public static final RegistryObject<Item> SURGE_NETHERITE_SHOVEL = ITEMS.register("surge_netherite_shovel", () ->
        new ShovelItem(Tiers.NETHERITE, new Item.Properties().attributes(ShovelItem.createAttributes(Tiers.NETHERITE, 1.5f, -3f))));
    public static final RegistryObject<Item> SURGE_NETHERITE_SWORD = ITEMS.register("surge_netherite_sword", () ->
        new SwordItem(Tiers.NETHERITE, new Item.Properties().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.4f))));
    public static final RegistryObject<CreativeModeTab> ITEM_TAB = CREATIVE_TABS.register("items", () ->
        CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.dfcraft"))
            .icon(() -> new ItemStack(BANANA.get()))
            .displayItems((parameters, output) -> {
                for (Item item : userFacingCustomItems()) output.accept(item);
            }).build());
    private static final Map<UUID, ServerBossEvent> bars = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> addictionBars = new HashMap<>();
    private final Map<UUID, WalkSample> walking = new HashMap<>();

    private record WalkSample(Level level, double x, double z) {}

    public DFcraft(FMLJavaModLoadingContext context) {
        PhoneNetwork.init();
        BLOCKS.register(context.getModEventBus());
        context.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        ITEMS.register(context.getModEventBus());
        CREATIVE_TABS.register(context.getModEventBus());
        ENTITIES.register(context.getModEventBus());
        context.getModEventBus().addListener(this::attributes);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new GreyWorld());
        MinecraftForge.EVENT_BUS.register(new OreHistory());
        MinecraftForge.EVENT_BUS.register(new Surge());
        MinecraftForge.EVENT_BUS.register(new PhoneGrowth());
        MinecraftForge.EVENT_BUS.register(new PhoneLock());
        MinecraftForge.EVENT_BUS.register(new LipstickDomain());
        MinecraftForge.EVENT_BUS.register(new MomoTaxiService());
        MinecraftForge.EVENT_BUS.register(new KarinaService());
        MinecraftForge.EVENT_BUS.register(new FamilyService());
        MinecraftForge.EVENT_BUS.register(new MomoService());
        MinecraftForge.EVENT_BUS.register(new MamoService());
        MinecraftForge.EVENT_BUS.register(new NazarArena());
        MinecraftForge.EVENT_BUS.register(new TestCommands());
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(DI.get(), Mob.createMobAttributes().build());
        event.put(NAZAR.get(), NazarEntity.attributes().build());
        event.put(MOMO_TAXI.get(), MomoTaxiEntity.attributes().build());
        event.put(KARINA.get(), KarinaEntity.attributes().build());
        event.put(MOMO.get(), KarinaEntity.attributes().build());
        event.put(SON.get(), SonEntity.attributes().build());
        event.put(MAMO.get(), MamoEntity.attributes().build());
    }

    static List<Item> userFacingCustomItems() {
        // Phone-growth entries are render-only overlays. Surge tools need owner data;
        // the legacy hoe has no phone option, so raw stacks are excluded as well.
        return List.of(OCTOPUS_BANNER_ITEM.get(), NAZAR_BADGE.get(), PHONE.get(),
            SPARK.get(), WAVE.get(), BLACK.get(), NAZAR_POD.get(), DANILA_POD.get(),
            SHAWARMA.get(), BANANA.get());
    }

    static CompoundTag state(ServerPlayer p) {
        CompoundTag persistent = p.getPersistentData();
        if (!persistent.contains(DATA)) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("dopamine", 60);
            persistent.put(DATA, tag);
        }
        CompoundTag state = persistent.getCompound(DATA);
        NutritionSystem.initialize(state);
        mirrorHappinessToDopamine(state);
        return state;
    }

    static void message(ServerPlayer p, String text) {
        state(p).putString("phoneStatus", text.length() > 500 ? text.substring(0, 500) : text);
    }

    private static Component button(String label, String action) {
        return Component.literal("[" + label + "] ").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/dfcraft " + action)));
    }

    static boolean hasPhone(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) if (stack.is(PHONE.get())) return true;
        return player.getOffhandItem().is(PHONE.get()) || player.containerMenu.getCarried().is(PHONE.get());
    }

    private static void menu(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("Возьмите телефон в руку и нажмите ПКМ, чтобы открыть меню."));
    }

    private static void addAddiction(CompoundTag s, int amount) {
        if (amount <= 0) return;
        int current = Math.clamp(s.getInt("addiction"), 0, 100);
        int remainder = Math.clamp(s.getInt("addictionGainRemainder"), 0,
            ADDICTION_GAIN_RATE_DENOMINATOR - 1);
        long scaled = (long)amount * ADDICTION_GAIN_RATE_NUMERATOR + remainder;
        int increase = (int)Math.min(100L, scaled / ADDICTION_GAIN_RATE_DENOMINATOR);
        int next = Math.min(100, current + increase);
        s.putInt("addiction", next);
        s.putInt("addictionGainRemainder", next >= 100 ? 0 : (int)(scaled % ADDICTION_GAIN_RATE_DENOMINATOR));
        // Keep clearing the unused fraction key left by older builds.
        s.putInt("addictionFraction", 0);
    }

    private static boolean happinessActive(CompoundTag state) {
        return Math.clamp(state.getInt("sugarVisionSeconds"), 0, HAPPINESS_BAR_MAX_SECONDS) > 0;
    }

    private static int happinessAsDopamine(CompoundTag state) {
        int seconds = Math.clamp(state.getInt("sugarVisionSeconds"), 0, HAPPINESS_BAR_MAX_SECONDS);
        return Math.clamp(Math.round(seconds * 100.0f / HAPPINESS_BAR_MAX_SECONDS), 0, 100);
    }

    private static void mirrorHappinessToDopamine(CompoundTag state) {
        if (!happinessActive(state)) return;
        state.putInt("dopamine", happinessAsDopamine(state));
        state.putInt("dopamineDrainSeconds", 0);
        state.putBoolean("happinessBarConverted", false);
    }

    private static int addToleratedDopamine(CompoundTag s, String source, int requested) {
        return addToleratedDopamine(s, source, requested,
            DOPAMINE_GAIN_MULTIPLIER_NUMERATOR, DOPAMINE_GAIN_MULTIPLIER_DENOMINATOR);
    }

    private static int addToleratedDopamine(CompoundTag s, String source, int requested,
                                             int gainNumerator, int gainDenominator) {
        if (happinessActive(s)) {
            mirrorHappinessToDopamine(s);
            return 0;
        }
        if (s.getBoolean("freedom") || requested <= 0 || gainNumerator <= 0 || gainDenominator <= 0) return 0;
        String toleranceKey = "dopamineTolerance_" + source;
        String lastUseKey = "dopamineToleranceLastUse_" + source;
        String remainderKey = "dopamineRewardRemainder_" + source;
        String remainderVersionKey = "dopamineRewardRemainderVersion_" + source;
        long now = System.currentTimeMillis();
        int sourceTolerance = Math.clamp(s.getInt(toleranceKey), 0, SOURCE_TOLERANCE_MAX);
        if (s.contains(lastUseKey)) {
            long elapsed = Math.max(0L, now - s.getLong(lastUseKey));
            int recovered = (int)Math.min(sourceTolerance, elapsed / SOURCE_TOLERANCE_RECOVERY_MS);
            sourceTolerance -= recovered;
        }
        int addiction = Math.clamp(s.getInt("addiction"), 0, 100);
        int remainder = Math.max(0, s.getInt(remainderKey));
        if (!s.getBoolean(remainderVersionKey)) {
            // Legacy remainders were recorded at denominator 10,000; scale them
            // when migrating to the new half-speed (denominator 20,000) reward.
            remainder *= gainDenominator;
            s.putBoolean(remainderVersionKey, true);
        }
        long denominator = 10_000L * gainDenominator;
        long scaledReward = (long)requested * gainNumerator * (100 - addiction) * (100 - sourceTolerance)
            + remainder;
        int requestedCredit = (int)(scaledReward / denominator);
        int nextRemainder = (int)(scaledReward % denominator);
        int dopamine = Math.clamp(s.getInt("dopamine"), 0, 100);
        int credited = Math.min(requestedCredit, 100 - dopamine);
        if (credited > 0) s.putInt("dopamine", dopamine + credited);
        s.putInt(remainderKey, dopamine == 100 || credited < requestedCredit ? 0 : nextRemainder);
        s.putInt(toleranceKey, Math.min(SOURCE_TOLERANCE_MAX, sourceTolerance + SOURCE_TOLERANCE_PER_REWARD));
        s.putLong(lastUseKey, now);
        return credited;
    }

    /** YouTube grants half a base point for each full second watched, before tolerance. */
    private static int addYouTubeDopamine(CompoundTag s) {
        return addToleratedDopamine(s, "youtube", 1, 1, 2);
    }

    private record PodikReward(int dopamine, int addiction, int addictionTotal, boolean scalesActive) { }

    /** Apply half-speed dopamine (2.5x base) and 5/3 addiction growth, with separate tolerance per podik. */
    private static PodikReward applyPodikReward(CompoundTag s, String source, int dopamineBase, int addictionBase) {
        if (s.getBoolean("freedom"))
            return new PodikReward(0, 0, Math.clamp(s.getInt("addiction"), 0, 100), false);
        int dopamineGained = addToleratedDopamine(s, source, dopamineBase);
        int addictionBefore = Math.clamp(s.getInt("addiction"), 0, 100);
        addAddiction(s, addictionBase);
        int addictionNow = Math.clamp(s.getInt("addiction"), 0, 100);
        int addictionGained = Math.max(0, addictionNow - addictionBefore);
        s.putInt("sugarRecovery", PODIK_RECOVERY_PENALTY_SECONDS);
        return new PodikReward(dopamineGained, addictionGained, addictionNow, true);
    }

    private static String podikRewardText(PodikReward reward) {
        if (!reward.scalesActive()) return "После «Свободы?» шкалы не меняются.";
        return "Дофамин +" + reward.dopamine() + "; зависимость +" + reward.addiction() + " п.п. (итого " +
            reward.addictionTotal() + "%). Восстановление замедлено вдвое на 5 минут игрового времени.";
    }

    private static void podikNotice(ServerPlayer player, String text) {
        message(player, text);
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private static void reward(ServerPlayer p, int dopamine, int addiction, int cooldown, boolean octopus, String source) {
        CompoundTag s = state(p);
        int actual = (!s.getBoolean("freedom") && (!s.getBoolean("diBargain") || octopus))
            ? addToleratedDopamine(s, source, dopamine) : 0;
        addAddiction(s, addiction);
        s.putInt("cooldown", cooldown);
        message(p, s.getBoolean("freedom") || (s.getBoolean("diBargain") && !octopus)
            ? "Приложение завершено без дофамина."
            : (long)actual * DOPAMINE_GAIN_MULTIPLIER_DENOMINATOR <
                (long)dopamine * DOPAMINE_GAIN_MULTIPLIER_NUMERATOR
                ? "Получен заряд с толерантностью: +" + actual
                : "Получен заряд: +" + actual);
    }

    private static void startSession(ServerPlayer p, String session, int duration) {
        CompoundTag s = state(p);
        CompoundTag sessions = s.getCompound("sessions");
        if (sessions.contains(session)) { message(p, "Это приложение уже открыто."); return; }
        sessions.putInt(session, duration);
        s.put("sessions", sessions);
        String primary = s.getString("session");
        if (primary.isEmpty() || primary.equals("spotify")) s.putString("session", session);
        s.putInt("sessionTimer", duration);
        if (session.equals("dota")) {
            s.putInt("dotaStep", 0);
            s.putBoolean("dotaCompleted", false);
            s.putInt("dotaChoice", 0);
            message(p, "Выберите героя: ОГРМАГ или другого героя.");
        }
        if (!session.equals("dota")) message(p, "Приложение открыто. Осталось: " + duration + " с.");
    }

    private static void advanceSession(ServerPlayer p, CompoundTag s) {
        if (NazarArena.inside(p)) {
            boolean active = s.getBoolean("spotifyActive") || s.getBoolean("tiktokFeedActive") ||
                s.getBoolean("youtubeActive") || !s.getCompound("sessions").getAllKeys().isEmpty();
            s.remove("sessions");
            s.putString("session", ""); s.putInt("sessionTimer", 0);
            s.putBoolean("spotifyActive", false); s.putBoolean("spotifyPaused", false);
            s.putInt("spotifyLease", 0); s.putInt("lipstickLease", 0);
            LipstickDomain.release(p);
            stopTikTokFeed(s);
            stopYouTubePlayback(s);
            if (active) message(p, "Телефонные приложения отключены на время встречи.");
            return;
        }
        if (GreyWorld.inside(p)) {
            if (s.getBoolean("tiktokFeedActive")) {
                stopTikTokFeed(s);
                message(p, "Лента TikTok отключена в Сером мире.");
            }
            if (s.getBoolean("youtubeActive")) {
                stopYouTubePlayback(s);
                message(p, "Видео YouTube отключено в Сером мире.");
            }
        }
        CompoundTag sessions = s.getCompound("sessions");
        String legacy = s.getString("session");
        if (sessions.getAllKeys().isEmpty() && !legacy.isEmpty() && !legacy.equals("spotify")) {
            int legacyTimer = s.getInt("sessionTimer");
            if (legacyTimer > 0) sessions.putInt(legacy, legacyTimer);
        }
        if (!hasPhone(p)) {
            boolean active = s.getBoolean("spotifyActive") || s.getBoolean("tiktokFeedActive") ||
                s.getBoolean("youtubeActive") || !s.getString("session").isEmpty() ||
                !s.getCompound("sessions").getAllKeys().isEmpty();
            s.putString("session", "");
            s.putInt("sessionTimer", 0);
            s.remove("sessions");
            s.putBoolean("spotifyActive", false);
            s.putBoolean("spotifyPaused", false);
            s.putInt("spotifyLease", 0);
            s.putInt("lipstickLease", 0);
            LipstickDomain.release(p);
            stopTikTokFeed(s);
            stopYouTubePlayback(s);
            if (active) message(p, "Сеанс прерван: телефон больше не в инвентаре.");
            return;
        }
        advanceYouTubePlayback(p, s);
        String session = s.getString("session");
        if (s.getBoolean("spotifyActive")) {
            if (GreyWorld.inside(p) || NazarArena.inside(p) || s.getBoolean("diBargain") || s.getInt("spotifyLease") <= 0) {
                s.putBoolean("spotifyActive", false); s.putBoolean("spotifyPaused", false);
                s.putString("session", "");
                s.putInt("spotifyLease", 0); s.putInt("lipstickLease", 0);
                LipstickDomain.release(p);
                message(p, "Музыка остановлена.");
            } else if (!s.getBoolean("spotifyPaused")) {
                s.putInt("spotifyLease", s.getInt("spotifyLease") - 1);
                int time = s.getInt("spotifyTimer") + 1;
                if (time >= 10) {
                    time = 0;
                    if (!s.getBoolean("freedom") && !s.getBoolean("diBargain"))
                        addToleratedDopamine(s, "spotify", 1);
                    addAddiction(s, 3);
                }
                s.putInt("spotifyTimer", time);
            }
        }
        for (String key : new java.util.ArrayList<>(sessions.getAllKeys())) {
            int remaining = sessions.getInt(key) - 1;
            if (remaining > 0) {
                sessions.putInt(key, remaining);
                continue;
            }
            sessions.remove(key);
            finishSession(p, s, key);
        }
        s.put("sessions", sessions);
        if (!sessions.getAllKeys().isEmpty()) {
            String next = sessions.getAllKeys().iterator().next();
            s.putString("session", next);
            s.putInt("sessionTimer", sessions.getInt(next));
        } else if (s.getBoolean("spotifyActive")) {
            s.putString("session", "spotify");
            s.putInt("sessionTimer", s.getInt("spotifyTimer"));
        } else {
            s.putString("session", "");
            s.putInt("sessionTimer", 0);
        }
    }

    private static void finishSession(ServerPlayer p, CompoundTag s, String session) {
        if (session.equals("dota") && !s.getBoolean("dotaCompleted")) {
            message(p, "Мини-матч завершился без награды: раунды не пройдены.");
            return;
        }
        switch (session) {
            case "tiktok" -> message(p, "Просмотр без завершённого видео не засчитан.");
            case "youtube" -> { /* Retire the old fixed-timer reward for saved sessions. */ }
            case "dota" -> reward(p, 20, 5, 45, false, "dota");
            case "octopus" -> reward(p, 15, 4, 25, true, "octopus");
            case "adult" -> reward(p, 18, 5, 30, false, "adult");
            default -> { }
        }
    }

    private static void beginTikTokVideo(ServerPlayer p, CompoundTag s, String durationText) {
        if (!s.getBoolean("tiktokFeedActive")) {
            message(p, "Сначала откройте ленту TikTok на телефоне.");
            return;
        }
        if (s.getInt("views") >= TIKTOK_MAX_VIEWS) {
            stopTikTokFeed(s);
            message(p, "Лента больше не радует. Проверьте сообщения OCTOPUS.");
            return;
        }
        long duration;
        try {
            duration = Long.parseLong(durationText);
        } catch (NumberFormatException exception) {
            message(p, "Не удалось проверить длительность видео.");
            return;
        }
        if (duration < TIKTOK_MIN_VIDEO_MS || duration > TIKTOK_MAX_VIDEO_MS) {
            message(p, "Длительность видео вне допустимого диапазона.");
            return;
        }
        if (s.getBoolean("tiktokVideoInProgress")) {
            message(p, "Предыдущий ролик ещё отмечен как активный.");
            return;
        }
        s.putLong("tiktokVideoStartedAt", System.currentTimeMillis());
        s.putLong("tiktokVideoDurationMs", duration);
        s.putBoolean("tiktokVideoInProgress", true);
        message(p, "Видео TikTok воспроизводится.");
    }

    private static void completeTikTokVideo(ServerPlayer p, CompoundTag s) {
        if (!s.getBoolean("tiktokFeedActive") || !s.getBoolean("tiktokVideoInProgress")) {
            message(p, "Нет активного просмотра для награды.");
            return;
        }
        long duration = s.getLong("tiktokVideoDurationMs");
        long elapsed = Math.max(0L, System.currentTimeMillis() - s.getLong("tiktokVideoStartedAt"));
        clearTikTokVideo(s);
        if (duration < TIKTOK_MIN_VIDEO_MS || duration > TIKTOK_MAX_VIDEO_MS ||
            elapsed + TIKTOK_COMPLETION_GRACE_MS < duration ||
            elapsed > duration + TIKTOK_COMPLETION_GRACE_MS) {
            message(p, "Видео не было просмотрено до конца. Награды нет.");
            return;
        }
        if (s.getInt("views") >= TIKTOK_MAX_VIEWS) {
            s.putBoolean("tiktokFeedActive", false);
            message(p, "Лента больше не радует. Проверьте сообщения OCTOPUS.");
            return;
        }

        int views = s.getInt("views") + 1;
        s.putInt("views", views);
        reward(p, 8, 2, 10, false, "tiktok");
        if (views >= TIKTOK_MAX_VIEWS) {
            s.putBoolean("tiktokFeedActive", false);
            storyOctopus(p, "Лента больше не радует? Ты привык к прежним впечатлениям. У нас есть кое-что интереснее — загляни в магазин.");
        }
    }

    private static void clearTikTokVideo(CompoundTag s) {
        s.putBoolean("tiktokVideoInProgress", false);
        s.putLong("tiktokVideoStartedAt", 0L);
        s.putLong("tiktokVideoDurationMs", 0L);
    }

    private static void stopTikTokFeed(CompoundTag s) {
        s.putBoolean("tiktokFeedActive", false);
        clearTikTokVideo(s);
    }

    private static void startYouTubePlayback(ServerPlayer p, CompoundTag s) {
        if (!hasPhone(p)) {
            message(p, "Для YouTube нужен телефон в инвентаре.");
            return;
        }
        if (NazarArena.inside(p) || GreyWorld.inside(p)) {
            message(p, "YouTube отключён в этой зоне.");
            return;
        }
        if (s.getBoolean("youtubeActive")) {
            message(p, "YouTube уже открыт.");
            return;
        }

        CompoundTag sessions = s.getCompound("sessions");
        sessions.remove("youtube");
        s.put("sessions", sessions);
        if (s.getString("session").equals("youtube")) {
            s.putString("session", "");
            s.putInt("sessionTimer", 0);
        }
        clearYouTubeVideo(s);
        s.putBoolean("youtubeClipStarted", false);
        s.putBoolean("youtubeActive", true);
        message(p, "YouTube открыт. Начисляется до +0,5 базового дофамина за каждую полную секунду просмотра.");
    }

    private static void beginYouTubeVideo(ServerPlayer p, CompoundTag s, String durationText) {
        if (!s.getBoolean("youtubeActive") || !hasPhone(p) || NazarArena.inside(p) || GreyWorld.inside(p)) {
            message(p, "Сначала откройте YouTube на телефоне в доступной зоне.");
            return;
        }
        long duration;
        try {
            duration = Long.parseLong(durationText);
        } catch (NumberFormatException exception) {
            message(p, "Не удалось проверить длительность видео YouTube.");
            return;
        }
        if (duration < TIKTOK_MIN_VIDEO_MS || duration > TIKTOK_MAX_VIDEO_MS) {
            message(p, "Длительность видео YouTube вне допустимого диапазона.");
            return;
        }
        if (s.getBoolean("youtubeClipStarted")) {
            message(p, "В этом сеансе YouTube уже запускался ролик.");
            return;
        }
        s.putBoolean("youtubeClipStarted", true);
        s.putLong("youtubeVideoStartedAt", System.currentTimeMillis());
        s.putLong("youtubeVideoDurationMs", duration);
        s.putInt("youtubeVideoRewardedSeconds", 0);
        s.putBoolean("youtubeVideoInProgress", true);
        message(p, "Видео YouTube воспроизводится.");
    }

    private static void advanceYouTubePlayback(ServerPlayer p, CompoundTag s) {
        if (!s.getBoolean("youtubeActive") || !s.getBoolean("youtubeVideoInProgress")) return;
        long duration = s.getLong("youtubeVideoDurationMs");
        long startedAt = s.getLong("youtubeVideoStartedAt");
        if (duration < TIKTOK_MIN_VIDEO_MS || duration > TIKTOK_MAX_VIDEO_MS || startedAt <= 0) {
            clearYouTubeVideo(s);
            message(p, "Сеанс YouTube сброшен: длительность видео не прошла проверку.");
            return;
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - startedAt);
        int fullSeconds = (int)Math.min(duration / 1_000L, elapsed / 1_000L);
        int maximumSeconds = (int)(duration / 1_000L);
        int rewardedSeconds = Math.clamp(s.getInt("youtubeVideoRewardedSeconds"), 0, maximumSeconds);
        while (rewardedSeconds < fullSeconds) {
            if (!s.getBoolean("freedom") && !s.getBoolean("diBargain"))
                addYouTubeDopamine(s); // One half-base point per full second before addiction/tolerance scaling.
            rewardedSeconds++;
        }
        s.putInt("youtubeVideoRewardedSeconds", rewardedSeconds);
    }

    private static void completeYouTubeVideo(ServerPlayer p, CompoundTag s) {
        if (!s.getBoolean("youtubeActive") || !s.getBoolean("youtubeVideoInProgress")) {
            message(p, "Нет активного видео YouTube для завершения.");
            return;
        }
        if (!hasPhone(p) || NazarArena.inside(p) || GreyWorld.inside(p)) {
            stopYouTubePlayback(s);
            message(p, "Просмотр YouTube прерван вне допустимых условий.");
            return;
        }
        long duration = s.getLong("youtubeVideoDurationMs");
        long elapsed = Math.max(0L, System.currentTimeMillis() - s.getLong("youtubeVideoStartedAt"));
        boolean complete = duration >= TIKTOK_MIN_VIDEO_MS && duration <= TIKTOK_MAX_VIDEO_MS &&
            elapsed + TIKTOK_COMPLETION_GRACE_MS >= duration &&
            elapsed <= duration + TIKTOK_COMPLETION_GRACE_MS;
        if (complete) advanceYouTubePlayback(p, s);
        clearYouTubeVideo(s);
        if (!complete) {
            message(p, "Видео YouTube не было просмотрено до конца. Новая награда не начислена.");
            return;
        }
        message(p, "Просмотр YouTube завершён.");
    }

    private static void clearYouTubeVideo(CompoundTag s) {
        s.putBoolean("youtubeVideoInProgress", false);
        s.putLong("youtubeVideoStartedAt", 0L);
        s.putLong("youtubeVideoDurationMs", 0L);
        s.putInt("youtubeVideoRewardedSeconds", 0);
    }

    private static void stopYouTubePlayback(CompoundTag s) {
        s.putBoolean("youtubeActive", false);
        s.putBoolean("youtubeClipStarted", false);
        clearYouTubeVideo(s);
    }

    private static void playDotaRound(ServerPlayer p, CompoundTag s, int action) {
        if ((!s.getCompound("sessions").contains("dota") && !s.getString("session").equals("dota")) || s.getBoolean("dotaCompleted")) {
            message(p, "Сейчас нет активного раунда.");
            return;
        }
        if (action != 0) {
            s.putInt("dopamine", Math.max(0, s.getInt("dopamine") - 15));
            p.hurt(p.damageSources().generic(), 6.0f);
            CompoundTag sessions = s.getCompound("sessions");
            sessions.remove("dota");
            s.put("sessions", sessions);
            s.putInt("dotaChoice", -1);
            s.putInt("dotaStep", 0);
            s.putString("session", "");
            s.putInt("sessionTimer", 0);
            s.putInt("cooldown", 30);
            s.putBoolean("dotaCompleted", false);
            message(p, "Другой герой нанёс вам урон: −6 здоровья, −15 дофамина.");
            return;
        }
        s.putInt("dotaChoice", 0);
        s.putInt("dotaStep", 1);
        s.putBoolean("dotaCompleted", true);
        message(p, "ОГРМАГ выбран правильно. Награда придёт в конце таймера.");
        PhoneNetwork.cueDotaVideo(p, java.util.concurrent.ThreadLocalRandom.current().nextInt(2));
    }

    private static void doubleWhopperLine(CompoundTag state, String line) {
        String history = state.getString("doubleWhopperChat") + line + "\n";
        while (history.length() > 1800 && history.indexOf('\n') >= 0)
            history = history.substring(history.indexOf('\n') + 1);
        state.putString("doubleWhopperChat", history);
    }

    static void taxiReply(ServerPlayer player, String text) {
        CompoundTag s = state(player);
        doubleWhopperLine(s, "Момо такси: " + text);
        message(player, text);
        player.sendSystemMessage(Component.literal("Момо такси: " + text).withStyle(ChatFormatting.LIGHT_PURPLE));
        PhoneNetwork.sync(player);
    }

    /** The group replaces submitted text; repeated attempts during cooldown trigger a temporary group mute. */
    static int doubleWhopperChat(ServerPlayer sender, String text) {
        if (GreyWorld.inside(sender) || NazarArena.inside(sender)) {
            message(sender, "Telegram здесь недоступен."); return 0;
        }
        if (!hasPhone(sender)) { message(sender, "Для чата нужен телефон."); return 0; }
        String submitted = text == null ? "" : text.strip().replace('\n', ' ').replace('\r', ' ');
        if (submitted.isEmpty() || submitted.length() > 160) {
            message(sender, "Сообщение должно содержать от 1 до 160 символов."); return 0;
        }
        CompoundTag state = state(sender);
        long now = System.currentTimeMillis();
        long muteUntil = state.getLong("doubleWhopperMuteUntilMs");
        if (muteUntil > now) {
            long remainingMinutes = Math.max(1L, (muteUntil - now + 59_999L) / 60_000L);
            message(sender, "Мьют: ещё " + remainingMinutes + " мин.");
            return 0;
        }
        if (muteUntil != 0) state.remove("doubleWhopperMuteUntilMs");
        if (state.getInt("doubleWhopperCooldown") > 0) {
            long[] storedAttempts = state.getLongArray("doubleWhopperSpamTimesMs");
            java.util.List<Long> recent = new java.util.ArrayList<>(DOUBLE_WHOPPER_SPAM_LIMIT);
            int first = Math.max(0, storedAttempts.length - DOUBLE_WHOPPER_SPAM_LIMIT);
            for (int i = first; i < storedAttempts.length; i++) {
                long timestamp = storedAttempts[i];
                if (timestamp <= now && now - timestamp < DOUBLE_WHOPPER_SPAM_WINDOW_MS) recent.add(timestamp);
            }
            recent.add(now);
            if (recent.size() >= DOUBLE_WHOPPER_SPAM_LIMIT) {
                state.putLongArray("doubleWhopperSpamTimesMs", new long[0]);
                state.putLong("doubleWhopperMuteUntilMs", now + DOUBLE_WHOPPER_MUTE_MS);
                String notice = "Мьют: 10 мин. · спам 8/8";
                message(sender, notice);
                sender.sendSystemMessage(Component.literal("Мьют в группе «дабл воперр» на 10 минут: 8 попыток за 30 секунд.")
                    .withStyle(ChatFormatting.RED));
            } else {
                long[] attempts = new long[recent.size()];
                for (int i = 0; i < recent.size(); i++) attempts[i] = recent.get(i);
                state.putLongArray("doubleWhopperSpamTimesMs", attempts);
                message(sender, "Подождите. Спам: " + recent.size() + "/" + DOUBLE_WHOPPER_SPAM_LIMIT);
            }
            return 0;
        }
        if (MomoTaxiService.handleTelegram(sender, submitted)) return 1;
        state.putInt("doubleWhopperCooldown", 3);
        String[] replacements = {"ебать карину", "дрочить писюн"};
        String replacement = replacements[sender.getRandom().nextInt(replacements.length)];
        String line = sender.getGameProfile().getName() + ": " + replacement;
        for (ServerPlayer recipient : sender.getServer().getPlayerList().getPlayers()) {
            if (!hasPhone(recipient)) continue;
            doubleWhopperLine(state(recipient), line);
            PhoneNetwork.sync(recipient);
        }
        int gained = state.getBoolean("freedom") ? 0 : addToleratedDopamine(state, "double_whopper", 5);
        message(sender, "Сообщение заменено на «" + replacement + "». Дофамин +" + gained + ".");
        return 1;
    }

    private static void octopusLine(CompoundTag s, String line) {
        String history = s.getString("octopusChat") + line + "\n";
        while (history.length() > 1800 && history.indexOf('\n') >= 0)
            history = history.substring(history.indexOf('\n') + 1);
        s.putString("octopusChat", history);
    }

    /** Deliver story messages privately and retain them in the phone conversation. */
    static void storyOctopus(ServerPlayer p, String text) {
        octopusLine(state(p), "OCTOPUS: " + text);
        p.sendSystemMessage(Component.literal("OCTOPUS: ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(ChatFormatting.RESET)));
        p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .25f, 1.4f);
    }

    /** A private scripted conversation; not a player-to-player broadcast or a command. */
    static int octopusChat(ServerPlayer p, String text) {
        if (GreyWorld.inside(p) || NazarArena.inside(p) || !hasPhone(p)) {
            message(p, "Телефон сейчас недоступен."); return 0;
        }
        text = text.strip().replace('\n', ' ').replace('\r', ' ');
        if (text.isEmpty() || text.length() > 160) return 0;
        CompoundTag s = state(p);
        if (s.getInt("octopusChatCooldown") > 0) {
            message(p, "Подождите перед следующим сообщением."); return 0;
        }
        s.putInt("octopusChatCooldown", 3);
        octopusLine(s, "Вы: " + text);
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        String reply = lower.contains("наркот") || lower.contains("куп") || lower.contains("цен")
            ? "OCTOPUS: Загляните в магазин: доставка за алмазы. Осторожно, восстановление замедлится."
            : lower.contains("заряд") || lower.contains("дофамин")
                ? "OCTOPUS: В телефоне доступен только магазин наркоты."
                : "OCTOPUS: Мы вас слышим. В магазине есть несколько видов наркоты.";
        octopusLine(s, reply);
        return 1;
    }

    static int action(ServerPlayer p, String action) {
        return action(p, action, "");
    }

    static int action(ServerPlayer p, String action, String text) {
        if (GreyWorld.inside(p) || NazarArena.inside(p)) { message(p, "Телефон здесь не работает."); return 0; }
        if (action.equals("karina_signal")) return signalKarinaForProtein(p);
        if (!hasPhone(p)) { message(p, "Нужен телефон в инвентаре."); return 0; }
        CompoundTag s = state(p);
        if (action.startsWith("admin_")) {
            if (!OwnerAccess.allowed(p.createCommandSourceStack())) {
                message(p, "Нет доступа к управлению.");
                return 0;
            }
            if (action.equals("admin_reset")) return TestCommands.resetTimers(p.createCommandSourceStack(), p);
            String key = action.startsWith("admin_dopamine_") ? "dopamine" :
                action.startsWith("admin_addiction_") ? "addiction" :
                action.startsWith("admin_views_") ? "views" : "";
            if (!key.isEmpty() && (action.endsWith("_up") || action.endsWith("_down")))
                return TestCommands.value(p.createCommandSourceStack(), p, key, action.endsWith("_up") ? 10 : -10, true);
            return 0;
        }
        switch (action) {
            case "menu" -> menu(p);
            case "cancel" -> {
                // Legacy UI clients may still send this when a phone screen closes.
                // Closing a menu is navigation, not a request to stop background apps.
                s.putBoolean("confirm", false);
                s.putInt("orderConfirm", 0);
                s.putInt("sugarConfirmTimer", 0);
            }
            case "dismiss_status" -> s.putString("phoneStatus", "");
            case "spotify_start" -> {
                if (s.getBoolean("diBargain")) { message(p, "Музыка больше не играет."); break; }
                s.putBoolean("spotifyActive", true);
                s.putString("session", "spotify"); s.putInt("sessionTimer", s.getInt("spotifyTimer")); s.putInt("spotifyLease", 20); s.putBoolean("spotifyPaused", false);
                message(p, "Музыка включена. Зависимость растёт быстрее.");
            }
            case "spotify_pause" -> {
                if (s.getBoolean("spotifyActive")) {
                    s.putBoolean("spotifyPaused", true); s.putInt("lipstickLease", 0);
                    LipstickDomain.release(p);
                    message(p, "Музыка на паузе.");
                }
            }
            case "spotify_resume" -> {
                if (s.getBoolean("spotifyActive") && s.getBoolean("spotifyPaused")) {
                    s.putBoolean("spotifyPaused", false); s.putInt("spotifyLease", 20);
                    message(p, "Музыка продолжена.");
                }
            }
            case "lipstick_resume" -> {
                if (s.getBoolean("spotifyActive") && !s.getBoolean("spotifyPaused")) {
                    s.putInt("lipstickLease", 15); s.putInt("spotifyLease", 20);
                    LipstickDomain.start(p);
                    p.sendSystemMessage(Component.literal("LIPSTICK: праздничные эффекты возобновлены."));
                }
            }
            case "lipstick_start" -> {
                if (!s.getBoolean("spotifyActive") || s.getBoolean("spotifyPaused")) break;
                s.putInt("lipstickLease", 15); s.putInt("spotifyLease", 20);
                LipstickDomain.start(p);
                lipstickFireworks(p);
                p.sendSystemMessage(Component.literal("LIPSTICK: включены праздничные эффекты."));
                if (s.getInt("lipstickCooldown") <= 0) {
                    s.putInt("lipstickCooldown", 180);
                    if (!s.getBoolean("freedom") && !s.getBoolean("diBargain"))
                        addToleratedDopamine(s, "lipstick", 5);
                    addAddiction(s, 8);
                    message(p, "LIPSTICK: праздничный заряд! Зависимость тоже усилилась.");
                }
            }
            case "lipstick_heartbeat" -> {
                if (s.getBoolean("spotifyActive") && !s.getBoolean("spotifyPaused") && s.getInt("lipstickLease") > 0) {
                    s.putInt("lipstickLease", 15); s.putInt("spotifyLease", 20);
                    LipstickDomain.start(p);
                }
            }
            case "spotify_track_normal" -> {
                if (s.getBoolean("spotifyActive")) {
                    s.putInt("lipstickLease", 0); s.putInt("spotifyLease", 20);
                    LipstickDomain.release(p);
                }
            }
            case "spotify_heartbeat" -> {
                if (s.getBoolean("spotifyActive") && !s.getBoolean("spotifyPaused")) s.putInt("spotifyLease", 20);
            }
            case "spotify_stop" -> {
                if (s.getBoolean("spotifyActive")) {
                    s.putBoolean("spotifyActive", false);
                    s.putString("session", ""); s.putInt("sessionTimer", 0); s.putInt("spotifyLease", 0); s.putInt("lipstickLease", 0);
                    s.putBoolean("spotifyPaused", false);
                    LipstickDomain.release(p);
                    CompoundTag sessions = s.getCompound("sessions");
                    if (!sessions.getAllKeys().isEmpty()) {
                        String next = sessions.getAllKeys().iterator().next();
                        s.putString("session", next);
                        s.putInt("sessionTimer", sessions.getInt(next));
                    }
                    message(p, "Музыка остановлена.");
                }
            }
            case "tiktok" -> {
                if (s.getInt("views") >= TIKTOK_MAX_VIEWS) {
                    stopTikTokFeed(s);
                    message(p, "Лента больше не радует. Проверьте сообщения OCTOPUS.");
                    break;
                }
                stopTikTokFeed(s);
                s.putBoolean("tiktokFeedActive", true);
                message(p, "Лента TikTok открыта. Награда начисляется после полного просмотра ролика.");
            }
            case "tiktok_video_begin" -> beginTikTokVideo(p, s, text);
            case "tiktok_video_complete" -> completeTikTokVideo(p, s);
            case "tiktok_video_abort" -> {
                boolean wasInProgress = s.getBoolean("tiktokVideoInProgress");
                clearTikTokVideo(s);
                if (wasInProgress) message(p, "Ролик пропущен без награды.");
            }
            case "tiktok_video_stop" -> {
                boolean wasActive = s.getBoolean("tiktokFeedActive");
                stopTikTokFeed(s);
                if (wasActive) message(p, "Лента TikTok закрыта без награды за незавершённый ролик.");
            }
            case "youtube" -> startYouTubePlayback(p, s);
            case "youtube_video_begin" -> beginYouTubeVideo(p, s, text);
            case "youtube_video_complete" -> completeYouTubeVideo(p, s);
            case "youtube_video_abort" -> {
                boolean wasInProgress = s.getBoolean("youtubeVideoInProgress");
                if (wasInProgress && hasPhone(p) && !NazarArena.inside(p) && !GreyWorld.inside(p))
                    advanceYouTubePlayback(p, s);
                clearYouTubeVideo(s);
                if (wasInProgress) message(p, "Видео YouTube остановлено; неполная секунда не засчитана.");
            }
            case "youtube_video_stop" -> {
                boolean wasActive = s.getBoolean("youtubeActive");
                if (s.getBoolean("youtubeVideoInProgress") && hasPhone(p) &&
                    !NazarArena.inside(p) && !GreyWorld.inside(p)) advanceYouTubePlayback(p, s);
                stopYouTubePlayback(s);
                if (wasActive) message(p, "YouTube закрыт.");
            }
            case "surge" -> message(p, "Выберите инструменты в разделе «Плюшки» телефона.");
            case "surge_pickaxe" -> Surge.request(p, 0);
            case "surge_axe" -> Surge.request(p, 1);
            case "surge_shovel" -> Surge.request(p, 2);
            case "surge_sword" -> Surge.request(p, 3);
            case "nazar" -> NazarArena.offer(p);
            case "nazar_start" -> NazarArena.start(p);
            case "dota" -> startSession(p, "dota", 20);
            case "dota_ogrmag" -> playDotaRound(p, s, 0);
            case "dota_other", "dota_mag", "dota_archer" -> playDotaRound(p, s, 1);
            case "octopus" -> {
                if (s.getString("octopusChat").isEmpty())
                    octopusLine(s, "OCTOPUS: Привет! В магазине есть несколько видов наркоты.");
            }
            case "shop" -> message(p, "Наркота даёт сильный краткий заряд, но замедляет восстановление.");
            case "buy_spark", "buy_wave", "buy_black" -> {
                if (s.getInt("order") != 0) { message(p, "Предыдущий заказ ещё не доставлен."); break; }
                int type = action.equals("buy_spark") ? 1 : action.equals("buy_wave") ? 2 : 3;
                s.putInt("orderConfirm", type);
                message(p, "Подтвердите заказ за " + sugarPrice(type, s) + " алм.");
            }
            case "order_no" -> s.putInt("orderConfirm", 0);
            case "order_yes" -> confirmOrder(p, s);
            case "adult" -> {
                s.putBoolean("confirm", true);
                message(p, "Продолжить? Контент не показывается.");
            }
            case "no" -> s.putBoolean("confirm", false);
            case "yes" -> {
                if (!s.getBoolean("confirm")) { message(p, "Сначала откройте подтверждение."); break; }
                if (s.getCompound("sessions").contains("adult")) { message(p, "Это приложение уже открыто."); break; }
                s.putBoolean("confirm", false);
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                startSession(p, "adult", 5);
            }
            case "rest" -> {
                s.remove("sessions");
                s.putString("session", "");
                s.putInt("sessionTimer", 0);
                s.putInt("spotifyLease", 0);
                s.putInt("lipstickLease", 0);
                s.putBoolean("spotifyActive", false);
                s.putBoolean("spotifyPaused", false);
                LipstickDomain.release(p);
                message(p, "Все приложения закрыты.");
                if (s.getInt("restCooldown") > 0) { message(p, "Пауза пока недоступна."); break; }
                int recovery = s.getInt("sugarRecovery") > 0 ? 2 : 4;
                s.putInt("addiction", Math.max(0, s.getInt("addiction") - recovery));
                if (!s.getBoolean("freedom") && !s.getBoolean("diBargain"))
                    addToleratedDopamine(s, "rest", 5);
                s.putInt("restCooldown", 60);
                message(p, "Вы отложили телефон и отдохнули.");
            }
            default -> message(p, "Неизвестное действие.");
        }
        return 1;
    }

    private static int finishCommand(ServerPlayer p, int result) {
        String feedback = state(p).getString("phoneStatus");
        if (!feedback.isBlank()) p.sendSystemMessage(Component.literal(feedback));
        else if (result == 0)
            p.sendSystemMessage(Component.literal("Действие не выполнено. Проверьте условия и используйте /dfcraft help.")
                .withStyle(ChatFormatting.RED));
        PhoneNetwork.sync(p);
        return result;
    }

    private static int commandAction(ServerPlayer p, String action) {
        state(p).putString("phoneStatus", "");
        if (action.equals("lipstick_start") || action.equals("lipstick_resume") ||
            action.equals("lipstick_heartbeat")) {
            message(p, "Сигнал LIPSTICK доступен только проигрывателю после подтверждения аудио.");
            return finishCommand(p, 0);
        }
        return finishCommand(p, action(p, action));
    }

    private static int commandDoubleWhopperChat(ServerPlayer p, String text) {
        state(p).putString("phoneStatus", "");
        return finishCommand(p, doubleWhopperChat(p, text));
    }

    private static int commandDanilaPod(ServerPlayer p) {
        state(p).putString("phoneStatus", "");
        return finishCommand(p, requestDanilaPod(p));
    }

    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dfcraft")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.sendSystemMessage(Component.literal("DFcraft загружен. Используйте /dfcraft help или откройте телефон ПКМ."));
                    return 1;
                })
                .then(Commands.literal("help").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.sendSystemMessage(Component.literal("Команды: /dfcraft help, /dfcraft status, /octochat <текст>, /batyok [start|join <ник>] (совместимый псевдоним: /nazar), /di_return yes, /di_answer <ответ>, /podik danila. Тестовые команды владельца: /dfcraft_admin help."));
                    return 1;
                }))
                .then(Commands.literal("status").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    CompoundTag s = state(p);
                    String report = "Дофамин " + s.getInt("dopamine") + "%.";
                    if (s.getBoolean("addictionBarUnlocked")) report += " Зависимость " + s.getInt("addiction") + "%.";
                    else report += " Шкала зависимости пока скрыта.";
                    p.sendSystemMessage(Component.literal(report));
                    return 1;
                }))
                .then(Commands.argument("action", StringArgumentType.word())
                        .executes(c -> commandAction(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "action")))));
        event.getDispatcher().register(Commands.literal("octochat")
                .then(Commands.argument("message", StringArgumentType.greedyString())
                    .executes(c -> commandDoubleWhopperChat(c.getSource().getPlayerOrException(),
                        StringArgumentType.getString(c, "message")))));
        event.getDispatcher().register(Commands.literal("podik")
            .executes(c -> {
                c.getSource().sendSuccess(() -> Component.literal("Используйте /podik danila, чтобы получить кремовый подик на 60 секунд."), false);
                return 1;
            })
            .then(Commands.literal("danila").executes(c -> commandDanilaPod(c.getSource().getPlayerOrException()))));
    }

    @SubscribeEvent public void readOctopusBanner(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || GreyWorld.inside(p) ||
            !event.getLevel().getBlockState(event.getPos()).is(OCTOPUS_BANNER.get())) return;
        event.setCanceled(true);
        boolean won = state(p).getBoolean("storyNazarVictory");
        String text = won ? "◼ OCTOPUS: офис закрыт, но мы всегда рядом." :
            "◼ OCTOPUS: когда привычная лента перестанет радовать, мы будем рядом.";
        p.displayClientMessage(Component.literal(text), true);
        p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .2f, .8f);
    }

    private static void updateAddictionBar(ServerPlayer p, CompoundTag s) {
        UUID id = p.getUUID();
        ServerBossEvent dependency = addictionBars.get(id);
        if (s.getBoolean("freedom")) {
            if (dependency != null) {
                dependency.removeAllPlayers();
                addictionBars.remove(id);
            }
            return;
        }
        if (GreyWorld.inside(p) || s.getBoolean("greyActive") || s.getBoolean("diBargain"))
            s.putBoolean("addictionBarUnlocked", true);
        if (!s.getBoolean("addictionBarUnlocked")) {
            if (dependency != null) {
                dependency.removeAllPlayers();
                addictionBars.remove(id);
            }
            return;
        }
        if (dependency == null) {
            dependency = new ServerBossEvent(Component.literal("Зависимость"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
            addictionBars.put(id, dependency);
        }
        // Reattach after player respawn when Minecraft has replaced the ServerPlayer instance.
        dependency.addPlayer(p);
        dependency.setProgress(Math.clamp(s.getInt("addiction") / 100f, 0f, 1f));
    }

    @SubscribeEvent public void startTrackingPlayerWidth(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target)
            PhoneNetwork.sendPotassiumWidthToTracker(viewer, target);
    }

    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag s = state(p);
        s.remove("potassiumWidthSyncedMg");
        stopTikTokFeed(s);
        stopYouTubePlayback(s);
        expireDanilaPod(p, s, false);
        if (s.getBoolean("freedom")) {
            s.putBoolean("receivedPhone", true);
            PhoneLock.removePhone(p);
        } else if (!s.getBoolean("receivedPhone")) {
            if (p.getInventory().add(new ItemStack(PHONE.get()))) s.putBoolean("receivedPhone", true);
            else message(p, "Освободите место и войдите снова, чтобы получить телефон.");
        }
        if (!s.getBoolean("receivedNazarPod")) {
            boolean alreadyOwned = p.getInventory().items.stream().anyMatch(stack -> stack.is(NAZAR_POD.get())) ||
                p.getOffhandItem().is(NAZAR_POD.get());
            if (alreadyOwned) {
                s.putBoolean("receivedNazarPod", true);
            } else if (p.getInventory().add(new ItemStack(NAZAR_POD.get()))) {
                s.putBoolean("receivedNazarPod", true);
                p.sendSystemMessage(Component.literal("Стартовый предмет: Подик Назара. Он уже лежит в инвентаре."));
            } else {
                p.sendSystemMessage(Component.literal("Освободите место в инвентаре и войдите снова, чтобы получить Подик Назара."));
            }
        }
        if (!s.getBoolean("freedom") && s.getBoolean("receivedPhone") && !s.getBoolean("storyPhoneIntro")) {
            s.putBoolean("storyPhoneIntro", true);
            storyOctopus(p, "Привет! Мы заметили, что тебе нравится чувствовать себя хорошо. Мы можем помочь тебе чувствовать себя ещё лучше.");
            p.sendSystemMessage(Component.literal("Телефон открывается нажатием ПКМ. В нём есть отдельная переписка OCTOPUS."));
        }
        if (!s.getBoolean("freedom")) {
            ServerBossEvent bar = new ServerBossEvent(Component.literal("Дофамин"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            bar.addPlayer(p);
            bars.put(p.getUUID(), bar);

        }
        updateAddictionBar(p, s);
        PhoneNetwork.sync(p);
    }

    static void grantFreedom(ServerPlayer p) {
        CompoundTag s = state(p);
        s.putBoolean("freedom", true);
        // The ending is a return to ordinary Minecraft, not a new phone mode.
        // Stop every app and clear every timer before removing the item so no stale
        // session can reward the player or restore the phone later.
        s.putBoolean("receivedPhone", true);
        s.remove("sessions");
        s.putString("session", "");
        s.putInt("sessionTimer", 0);
        s.putBoolean("spotifyActive", false);
        s.putBoolean("spotifyPaused", false);
        s.putInt("spotifyLease", 0);
        s.putInt("lipstickLease", 0);
        s.putInt("spotifyTimer", 0);
        LipstickDomain.release(p);
        stopTikTokFeed(s);
        stopYouTubePlayback(s);
        s.putInt("phoneGrowStage", 0);
        s.putInt("phoneGrowTimer", 0);
        s.putInt("phoneGrowDirection", 0);
        s.putInt("dopamine", 60);
        s.putInt("dopamineDrainSeconds", 0);
        s.putInt("sugarVisionSeconds", 0);
        s.putBoolean("happinessBarConverted", false);
        s.putBoolean("confirm", false);
        s.putInt("orderConfirm", 0);
        s.putInt("sugarConfirmTimer", 0);
        PhoneLock.removePhone(p);

        ServerBossEvent bar = bars.remove(p.getUUID());
        if (bar != null) bar.removeAllPlayers();
        ServerBossEvent dependency = addictionBars.remove(p.getUUID());
        if (dependency != null) dependency.removeAllPlayers();
        updateAddictionBar(p, s);
        var advancement = p.getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ID, "freedom"));
        if (advancement != null) p.getAdvancements().award(advancement, "freed");
        PhoneNetwork.sync(p);
    }

    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ServerPlayer player) {
            CompoundTag s = state(player);
            s.putBoolean("confirm", false);
            s.putInt("orderConfirm", 0);
            s.putInt("sugarConfirmTimer", 0);
            stopTikTokFeed(s);
            stopYouTubePlayback(s);
            if (s.getBoolean("spotifyActive")) {
                boolean primarySpotify = s.getString("session").equals("spotify");
                s.putBoolean("spotifyActive", false); s.putBoolean("spotifyPaused", false);
                s.putInt("spotifyLease", 0); s.putInt("lipstickLease", 0);
                if (primarySpotify) { s.putString("session", ""); s.putInt("sessionTimer", 0); }
            }
            clearOwnedEffects(dopamineEffects, player);
            clearOwnedEffects(sparkEffects, player);
            clearOwnedEffects(waveEffects, player);
            clearOwnedEffects(blackEffects, player);
            clearOwnedEffects(nazarPodEffects, player);
            clearOwnedEffects(danilaPodEffects, player);
            clearOwnedEffects(greyEffects, player);
            clearOwnedEffects(lipstickEffects, player);
        }
        ServerBossEvent bar = bars.remove(id);
        ServerBossEvent dependency = addictionBars.remove(id);
        if (dependency != null) dependency.removeAllPlayers();
        walking.remove(id);
        if (bar != null) bar.removeAllPlayers();
    }

    @SubscribeEvent public void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        UUID id = p.getUUID();
        ServerBossEvent dopamine = bars.get(id);
        if (dopamine != null) {
            dopamine.removeAllPlayers();
            CompoundTag s = state(p);
            if (!s.getBoolean("freedom")) dopamine.addPlayer(p);
        }
        ServerBossEvent dependency = addictionBars.get(id);
        if (dependency != null) dependency.removeAllPlayers();
        CompoundTag s = state(p);
        s.remove("potassiumWidthSyncedMg");
        updateAddictionBar(p, s);
        PhoneNetwork.sync(p);
    }

    @SubscribeEvent public void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().contains(DATA))
            event.getEntity().getPersistentData().put(DATA, event.getOriginal().getPersistentData().getCompound(DATA).copy());
    }

    private static int signalKarinaForProtein(ServerPlayer player) {
        CompoundTag s = state(player);
        int protein = NutritionSystem.proteinGrams(s);
        if (protein < NutritionSystem.HIGH_PROTEIN_GRAMS) {
            player.displayClientMessage(Component.literal("Белка пока недостаточно для сигнала Карине."), true);
            return 0;
        }
        long now = System.currentTimeMillis();
        if (s.getLong("karinaProteinSignalReadyAtMs") > now) {
            player.displayClientMessage(Component.literal("Карине нужно немного времени."), true);
            return 0;
        }
        if (!(player.level() instanceof ServerLevel level)) return 0;

        var nearby = level.getEntitiesOfClass(KarinaEntity.class, player.getBoundingBox().inflate(6.0));
        KarinaEntity seated = null;
        KarinaEntity nearbyKarina = null;
        double seatedDistance = Double.MAX_VALUE;
        double nearbyDistance = Double.MAX_VALUE;
        for (KarinaEntity karina : nearby) {
            double distance = player.distanceToSqr(karina);
            if (distance < nearbyDistance) {
                nearbyDistance = distance;
                nearbyKarina = karina;
            }
            if (karina.isSitting() && distance < seatedDistance) {
                seatedDistance = distance;
                seated = karina;
            }
        }
        if (seated == null) {
            player.displayClientMessage(Component.literal(nearbyKarina == null
                ? "Подойдите к спутнице ближе, посадите её палкой и нажмите G."
                : "Сначала усадите " + nearbyKarina.companionName() + " палкой (ПКМ), затем нажмите G."), true);
            return 0;
        }

        if (!NutritionSystem.spendProtein(player, KARINA_SIGNAL_PROTEIN_COST_GRAMS)) {
            player.displayClientMessage(Component.literal("Для сигнала нужно " + KARINA_SIGNAL_PROTEIN_COST_GRAMS + " г белка."), true);
            return 0;
        }
        seated.respondToProteinSignal(player);
        s.putLong("karinaProteinSignalReadyAtMs", now + 1_000L);
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, false));
        player.displayClientMessage(Component.literal(seated.companionName() + " встала и следует за вами. Потрачено " +
            KARINA_SIGNAL_PROTEIN_COST_GRAMS + " г белка; осталось " + NutritionSystem.proteinGrams(s) + " г."), true);
        PhoneNetwork.sync(player);
        return 1;
    }

    static void rewardKarinaHit(ServerPlayer player, String companionName) {
        if (player.isCreative() || player.isSpectator()) return;
        CompoundTag s = state(player);
        if (s.getBoolean("freedom")) return;
        long now = System.currentTimeMillis();
        long readyAt = s.getLong("karinaHitRewardReadyAtMs");
        if (readyAt > now) return;
        s.putLong("karinaHitRewardReadyAtMs", now + 500L);
        int gained = addToleratedDopamine(s, "karina_hit", 2);
        if (gained > 0)
            player.displayClientMessage(Component.literal("Удар по " + companionName + ": +" + gained + " дофамина."), true);
    }

    static void naturalReward(ServerPlayer p, int amount) {
        if (amount <= 0) return;
        CompoundTag s = state(p);
        long now = s.getLong("naturalClock");
        long[] stored = s.getLongArray("naturalRewardTimes");
        long[] recent = new long[stored.length];
        int count = 0;
        for (long timestamp : stored) {
            if (timestamp <= now && now - timestamp < 60) recent[count++] = timestamp;
        }
        int credited = Math.min(Math.max(0, 12 - count), amount);
        if (credited <= 0) {
            if (count != stored.length) s.putLongArray("naturalRewardTimes", java.util.Arrays.copyOf(recent, count));
            return;
        }
        long[] updated = java.util.Arrays.copyOf(recent, count + credited);
        java.util.Arrays.fill(updated, count, updated.length, now);
        s.putLongArray("naturalRewardTimes", updated);
        if (!s.getBoolean("freedom") && !s.getBoolean("diBargain")) addToleratedDopamine(s, "natural", credited);
    }

    // The finish event is fired after actual consumption, not when eating starts.
    @SubscribeEvent public void food(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        if (!event.getItem().has(DataComponents.FOOD)) return;
        if (event.getItem().is(SHAWARMA.get())) FamilyService.playerAteShawarma(p);
        if (p.isCreative()) return;
        NutritionSystem.consume(p, event.getItem());
        if (GreyWorld.inside(p)) return;
        CompoundTag s = state(p);
        if (s.getInt("foodCooldown") > 0) return;
        if (!s.getBoolean("freedom") && !s.getBoolean("diBargain")) addToleratedDopamine(s, "food", 3);
        s.putInt("foodCooldown", 20);
    }

    /** Cake is consumed as a block interaction rather than an item-use event. */
    @SubscribeEvent public void cake(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer p) ||
            p.isCreative() || p.isSpectator() || !p.getFoodData().needsFood() ||
            !event.getLevel().getBlockState(event.getPos()).is(Blocks.CAKE)) return;
        NutritionSystem.consume(p, new ItemStack(Items.CAKE));
    }

    @SubscribeEvent public void eatBlockInAir(PlayerInteractEvent.RightClickItem event) {
        eatHeldBlock(event);
    }

    @SubscribeEvent public void eatBlockOnBlock(PlayerInteractEvent.RightClickBlock event) {
        eatHeldBlock(event);
    }

    /** Any placeable block item can be eaten when hungry; eating takes priority over placement. */
    private static void eatHeldBlock(PlayerInteractEvent event) {
        Player player = event.getEntity();
        if (event instanceof PlayerInteractEvent.RightClickBlock click &&
            click.getLevel().getBlockState(click.getPos()).is(Blocks.CAKE)) return;
        ItemStack stack = player.getItemInHand(event.getHand());
        if (!(stack.getItem() instanceof BlockItem) || !player.getFoodData().needsFood() ||
            player.isCreative() || player.isSpectator() || GreyWorld.inside(player) ||
            NazarArena.inside(player)) return;
        NutritionSystem.BlockMeal meal = NutritionSystem.blockMeal(stack);
        if (meal == null) return;

        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
        if (!(player instanceof ServerPlayer serverPlayer) || player.level().isClientSide) return;


        NutritionSystem.consume(serverPlayer, stack);
        player.getFoodData().eat(meal.hungerPoints(), meal.saturationModifier());
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.level().playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT,
            SoundSource.PLAYERS, 0.8f, 0.9f + player.getRandom().nextFloat() * 0.2f);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        PhoneNetwork.sync(serverPlayer);
    }

    // A deliberately narrow allowlist avoids rewarding reversible packing recipes.
    @SubscribeEvent public void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || GreyWorld.inside(p)) return;
        ItemStack item = event.getCrafting();
        if (item.is(SHAWARMA.get())) {
            if (p.isCreative() || p.isSpectator()) return;
            int count = Math.max(1, item.getCount());
            int proteinCost = 20 * count;
            if (!NutritionSystem.spendProtein(p, proteinCost)) {
                // The output stack is still mutable during ItemCraftedEvent. Remove it
                // and return the two consumed ingredients instead of granting a free meal.
                item.shrink(count);
                refundCraftIngredient(p, Items.CHICKEN, count);
                refundCraftIngredient(p, Items.BREAD, count);
                p.inventoryMenu.broadcastChanges();
                p.sendSystemMessage(Component.literal("Для шаурмы нужно " + proteinCost + " г белка. Курица и хлеб возвращены."));
                PhoneNetwork.sync(p);
                return;
            }
            equipTemporaryShawarmaShield(p, state(p));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false, true));
            p.sendSystemMessage(Component.literal("Шаурма под творожным соусом готова: потрачено " + proteinCost + " г белка. Щит в правой руке и Тьма действуют 4 секунды."));
            PhoneNetwork.sync(p);
            return;
        }
        if (p.isCreative() || p.isSpectator() ||
            !(item.is(Items.CRAFTING_TABLE) || item.is(Items.FURNACE) ||
              item.is(Items.STONE_PICKAXE) || item.is(Items.IRON_PICKAXE) ||
              item.is(Items.SHIELD) || item.is(Items.BOOKSHELF))) return;
        CompoundTag s = state(p);
        if (s.getInt("craftCooldown") > 0) return;
        naturalReward(p, 1);
        s.putInt("craftCooldown", 15);
    }

    private static void refundCraftIngredient(ServerPlayer player, Item item, int count) {
        ItemStack refund = new ItemStack(item, count);
        if (!player.getInventory().add(refund) && !refund.isEmpty()) player.drop(refund, false);
    }

    private static boolean isTemporaryShawarmaShield(ItemStack stack) {
        if (!stack.is(Items.SHIELD)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(SHAWARMA_SHIELD_MARKER);
    }

    private static ItemStack takeTemporaryShawarmaShield(ServerPlayer player) {
        var inventory = player.getInventory();
        ItemStack mainHand = player.getMainHandItem();
        if (isTemporaryShawarmaShield(mainHand)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            inventory.setChanged();
            return mainHand;
        }
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            ItemStack stack = inventory.items.get(slot);
            if (!isTemporaryShawarmaShield(stack)) continue;
            inventory.items.set(slot, ItemStack.EMPTY);
            inventory.setChanged();
            return stack;
        }
        ItemStack offhand = player.getOffhandItem();
        if (isTemporaryShawarmaShield(offhand)) {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            inventory.setChanged();
            return offhand;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack newTemporaryShawarmaShield() {
        ItemStack shield = Items.SHIELD.getDefaultInstance();
        CompoundTag data = new CompoundTag();
        data.putBoolean(SHAWARMA_SHIELD_MARKER, true);
        shield.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return shield;
    }

    private static void equipTemporaryShawarmaShield(ServerPlayer player, CompoundTag state) {
        boolean alreadyActive = state.getBoolean("shawarmaShieldActive");
        ItemStack shield = takeTemporaryShawarmaShield(player);
        ItemStack currentMainHand = player.getMainHandItem().copy();

        if (!alreadyActive) {
            if (!currentMainHand.isEmpty())
                state.put("shawarmaShieldPrevious", currentMainHand.save(player.registryAccess()));
            else state.remove("shawarmaShieldPrevious");
            state.putBoolean("shawarmaShieldActive", true);
        }

        if (shield.isEmpty()) shield = newTemporaryShawarmaShield();
        player.setItemInHand(InteractionHand.MAIN_HAND, shield);
        if (alreadyActive && !currentMainHand.isEmpty() && !isTemporaryShawarmaShield(currentMainHand)) {
            // Keep items selected while the temporary shield is active; the saved
            // pre-craft item remains reserved in player data until the effect expires.
            if (!player.getInventory().add(currentMainHand)) player.drop(currentMainHand, false);
        }
        state.putInt("shawarmaShieldTicks", SHAWARMA_SHIELD_DURATION_TICKS);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void tickTemporaryShawarmaShield(ServerPlayer player, CompoundTag state) {
        if (!state.getBoolean("shawarmaShieldActive")) return;
        int remaining = state.getInt("shawarmaShieldTicks") - 1;
        if (remaining > 0) {
            state.putInt("shawarmaShieldTicks", remaining);
            return;
        }

        boolean shieldWasMainHand = isTemporaryShawarmaShield(player.getMainHandItem());
        takeTemporaryShawarmaShield(player);
        ItemStack previous = ItemStack.parseOptional(player.registryAccess(),
            state.getCompound("shawarmaShieldPrevious"));
        if (shieldWasMainHand && player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, previous);
        } else if (!previous.isEmpty() && !player.getInventory().add(previous)) {
            player.drop(previous, false);
        }

        state.remove("shawarmaShieldPrevious");
        state.remove("shawarmaShieldTicks");
        state.putBoolean("shawarmaShieldActive", false);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void emitShawarmaParticles(ServerPlayer player) {
        if (player.tickCount % 9 != 0) return;
        boolean mainHand = player.getMainHandItem().is(SHAWARMA.get());
        boolean offHand = player.getOffhandItem().is(SHAWARMA.get());
        if (!mainHand && !offHand) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        if (mainHand) emitShawarmaHandParticles(level, player, false);
        if (offHand) emitShawarmaHandParticles(level, player, true);
    }

    private static void emitShawarmaHandParticles(ServerLevel level, ServerPlayer player, boolean offHand) {
        double yaw = Math.toRadians(player.getYRot());
        double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
        double handSide = offHand ? -1.0 : 1.0;
        double handX = player.getX() + forwardX * 0.22 - Math.cos(yaw) * 0.28 * handSide;
        double handY = player.getY() + 0.9;
        double handZ = player.getZ() + forwardZ * 0.22 - Math.sin(yaw) * 0.28 * handSide;
        level.sendParticles(ParticleTypes.WHITE_ASH, handX, handY, handZ,
            4, 0.14, 0.08, 0.14, 0.018);
        level.sendParticles(ParticleTypes.END_ROD, handX, handY + 0.12, handZ,
            1, 0.08, 0.12, 0.08, 0.006);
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
            if (!s.getBoolean("freedom") && !s.getBoolean("diBargain")) addToleratedDopamine(s, "walking", 2);
            int recovery = s.getInt("sugarRecovery") > 0 ? 1 : 2;
            s.putInt("addiction", Math.max(0, s.getInt("addiction") - recovery));
            s.putInt("walkCooldown", 10);
            total = 0;
        }
        s.putDouble("walkDistance", total);
    }

    /** Cosmetic particles only; no exploding rockets, block damage, or dropped items. */
    private static void lipstickFireworks(ServerPlayer p) {
        var level = (net.minecraft.server.level.ServerLevel)p.level();
        double x = p.getX(), y = p.getY() + 2.5, z = p.getZ();
        level.sendParticles(ParticleTypes.FIREWORK, x, y, z, 24, 1.5, 0.8, 1.5, 0.08);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 12, 1.3, 0.6, 1.3, 0.02);
        level.sendParticles(ParticleTypes.WITCH, x, y, z, 12, 1.3, 0.6, 1.3, 0.03);
        p.playNotifySound(SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.35f, 1.1f);
    }

    // Track the actual instances we added, so existing beacon, potion and mod effects
    // are not overwritten or removed. Weak keys do not retain disconnected players.
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> dopamineEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> sparkEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> waveEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> blackEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> nazarPodEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> danilaPodEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> greyEffects = new java.util.WeakHashMap<>();
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> lipstickEffects = new java.util.WeakHashMap<>();

    private static void maintainEffect(Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> owned,
            ServerPlayer p, Holder<MobEffect> effect, int duration, int amplifier) {
        Map<Holder<MobEffect>, MobEffectInstance> effects = owned.computeIfAbsent(p, ignored -> new HashMap<>());
        MobEffectInstance current = p.getEffect(effect);
        MobEffectInstance ours = effects.get(effect);
        if (current == null) {
            MobEffectInstance fresh = new MobEffectInstance(effect, duration, amplifier, true, false, true);
            if (p.addEffect(fresh)) effects.put(effect, p.getEffect(effect));
        } else if (current == ours && current.getAmplifier() == amplifier &&
                   current.getDuration() <= duration && current.isAmbient() && !current.isVisible()) {
            // Refresh before expiry, and retain the refreshed instance so this mod keeps ownership.
            if (current.getDuration() <= duration / 2 &&
                p.addEffect(new MobEffectInstance(effect, duration, amplifier, true, false, true)))
                effects.put(effect, p.getEffect(effect));
        } else {
            effects.remove(effect);
        }
    }

    private static void clearOwnedEffects(Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> owned,
            ServerPlayer p) {
        Map<Holder<MobEffect>, MobEffectInstance> effects = owned.remove(p);
        if (effects == null) return;
        effects.forEach((effect, ours) -> {
            if (p.getEffect(effect) == ours) p.removeEffect(effect);
        });
    }

    static void applyGreySlowness(ServerPlayer player) {
        maintainEffect(greyEffects, player, MobEffects.MOVEMENT_SLOWDOWN, 6, 0);
    }

    @SafeVarargs
    private static void applyEffectSet(Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> owned,
            ServerPlayer player, int remainingSeconds, Holder<MobEffect>... effects) {
        if (remainingSeconds <= 0) {
            clearOwnedEffects(owned, player);
            return;
        }
        for (Holder<MobEffect> effect : effects) maintainEffect(owned, player, effect, 6, 0);
    }

    private static void applyHappinessEffects(ServerPlayer player, CompoundTag state) {
        if (state.getInt("sugarVisionSeconds") <= 0) {
            state.putInt("sparkEffectSeconds", 0);
            state.putInt("waveEffectSeconds", 0);
            state.putInt("blackEffectSeconds", 0);
        }
        applyEffectSet(sparkEffects, player, state.getInt("sparkEffectSeconds"),
            MobEffects.MOVEMENT_SPEED, MobEffects.JUMP);
        applyEffectSet(waveEffects, player, state.getInt("waveEffectSeconds"),
            MobEffects.DIG_SPEED, MobEffects.NIGHT_VISION);
        applyEffectSet(blackEffects, player, state.getInt("blackEffectSeconds"),
            MobEffects.DAMAGE_BOOST, MobEffects.DAMAGE_RESISTANCE);
    }

    private static void applyNazarPodEffects(ServerPlayer player, CompoundTag state) {
        applyEffectSet(nazarPodEffects, player, state.getInt("nazarPodSeconds"),
            MobEffects.MOVEMENT_SPEED, MobEffects.JUMP);
    }

    private static void applyDanilaPodEffects(ServerPlayer player, CompoundTag state) {
        boolean active = state.getBoolean("danilaPodSmoked") &&
            state.getLong("danilaPodExpiresAtMs") > System.currentTimeMillis();
        applyEffectSet(danilaPodEffects, player, active ? 1 : 0,
            MobEffects.DAMAGE_RESISTANCE, MobEffects.NIGHT_VISION);
    }

    private static boolean tickProteinOverload(ServerPlayer player, CompoundTag state) {
        if (player.isCreative() || player.isSpectator() ||
            NutritionSystem.proteinGrams(state) < NutritionSystem.MAX_PROTEIN_GRAMS) {
            state.putInt("proteinExcessTicks", 0);
            return false;
        }

        int elapsed = Math.max(0, state.getInt("proteinExcessTicks"));
        if (elapsed == 0) {
            player.sendSystemMessage(Component.literal(
                "Избыток белка: снижайте запас ниже 200 г в течение двух минут, иначе произойдёт мощный взрыв."));
        }
        elapsed++;
        if (elapsed == PROTEIN_OVERLOAD_DURATION_TICKS - PROTEIN_OVERLOAD_WARNING_TICKS) {
            player.sendSystemMessage(Component.literal("До взрыва из-за избытка белка осталось 30 секунд."));
        }
        if (elapsed < PROTEIN_OVERLOAD_DURATION_TICKS) {
            state.putInt("proteinExcessTicks", elapsed);
            return false;
        }

        state.putInt("proteinExcessTicks", 0);
        player.sendSystemMessage(Component.literal("Избыток белка достиг критического уровня!"));
        ServerLevel level = (ServerLevel)player.level();
        level.explode(player, player.getX(), player.getY() + player.getBbHeight() * 0.5, player.getZ(),
            PROTEIN_OVERLOAD_EXPLOSION_POWER, Level.ExplosionInteraction.TNT);
        if (!player.isDeadOrDying()) player.hurt(player.damageSources().generic(), 1_000.0f);
        return true;
    }

    private static void applyPotassiumScale(ServerPlayer player, CompoundTag state) {
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale == null) return;
        double severity = NutritionSystem.lowPotassiumSeverity(NutritionSystem.potassiumMg(state));
        if (severity <= 0.0) {
            scale.removeModifier(LOW_POTASSIUM_SCALE_MODIFIER);
            return;
        }
        scale.addOrUpdateTransientModifier(new AttributeModifier(LOW_POTASSIUM_SCALE_MODIFIER,
            severity * 0.75, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static void applyPotassiumWidth(ServerPlayer player, CompoundTag state) {
        int potassiumMg = NutritionSystem.potassiumMg(state);
        PotassiumWidth.apply(player, potassiumMg);
        if (!state.contains("potassiumWidthSyncedMg") || state.getInt("potassiumWidthSyncedMg") != potassiumMg) {
            state.putInt("potassiumWidthSyncedMg", potassiumMg);
            PhoneNetwork.broadcastPotassiumWidth(player, potassiumMg);
        }
    }

    private static void applyDopamineEffects(ServerPlayer player, int dopamine) {
        CompoundTag s = state(player);
        boolean enabled = !s.getBoolean("freedom") && !GreyWorld.inside(player) && !player.isCreative() && !player.isSpectator();
        int mask = !enabled ? 0 : (dopamine >= 70 ? 1 : 0) | (dopamine >= 85 ? 2 : 0) |
            (dopamine >= 95 ? 4 : 0) | (dopamine < 9 ? 8 : 0) | (dopamine < 9 ? 16 : 0);
        int newlyActive = mask & ~s.getInt("dopamineEffectNoticeMask");
        String scaleName = happinessActive(s) ? "счастье" : "дофамин";
        if ((newlyActive & 1) != 0) player.sendSystemMessage(Component.literal("Высокий уровень " + scaleName + ": скорость II и прыгучесть I."));
        if ((newlyActive & 2) != 0) player.sendSystemMessage(Component.literal("Очень высокий уровень " + scaleName + ": спешка I и ночное зрение."));
        if ((newlyActive & 4) != 0) player.sendSystemMessage(Component.literal("Пиковый уровень " + scaleName + ": сила I и сопротивление I."));
        if ((newlyActive & 8) != 0) player.sendSystemMessage(Component.literal("Низкий уровень " + scaleName + ": включена слабость."));
        if ((newlyActive & 16) != 0) player.sendSystemMessage(Component.literal("Низкий уровень " + scaleName + ": включены замедление и утомление."));
        s.putInt("dopamineEffectNoticeMask", mask);
        if ((mask & 1) != 0) {
            maintainEffect(dopamineEffects, player, MobEffects.MOVEMENT_SPEED, 45, 1);
            maintainEffect(dopamineEffects, player, MobEffects.JUMP, 45, 0);
        }
        if ((mask & 2) != 0) {
            maintainEffect(dopamineEffects, player, MobEffects.DIG_SPEED, 45, 0);
            maintainEffect(dopamineEffects, player, MobEffects.NIGHT_VISION, 45, 0);
        }
        if ((mask & 4) != 0) {
            maintainEffect(dopamineEffects, player, MobEffects.DAMAGE_BOOST, 45, 0);
            maintainEffect(dopamineEffects, player, MobEffects.DAMAGE_RESISTANCE, 45, 0);
        }
        if ((mask & 8) != 0) maintainEffect(dopamineEffects, player, MobEffects.WEAKNESS, 45, 0);
        if ((mask & 16) != 0) {
            maintainEffect(dopamineEffects, player, MobEffects.MOVEMENT_SLOWDOWN, 45, 0);
            maintainEffect(dopamineEffects, player, MobEffects.DIG_SLOWDOWN, 45, 0);
        }
    }

    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = state(p);
        if (tickProteinOverload(p, s)) return;
        tickTemporaryShawarmaShield(p, s);
        emitShawarmaParticles(p);
        applyPotassiumScale(p, s);
        applyPotassiumWidth(p, s);
        expireDanilaPod(p, s, true);
        applyHappinessEffects(p, s);
        applyNazarPodEffects(p, s);
        applyDanilaPodEffects(p, s);
        if (!GreyWorld.inside(p)) trackWalking(p, s);
        else walking.remove(p.getUUID());
        int happiness = Math.clamp(s.getInt("sugarVisionSeconds"), 0, HAPPINESS_BAR_MAX_SECONDS);
        boolean showHappinessBar = happiness > 0;
        if (showHappinessBar) mirrorHappinessToDopamine(s);
        else s.putBoolean("happinessBarConverted", false);
        ServerBossEvent bar = bars.get(p.getUUID());
        // Freedom removes all phone scales; temporary sugar bars are disabled after the ending.
        if (bar == null && !s.getBoolean("freedom")) {
            bar = new ServerBossEvent(Component.literal("Дофамин"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            bar.addPlayer(p);
            bars.put(p.getUUID(), bar);
        }
        if (bar != null && s.getBoolean("freedom")) {
            bar.removeAllPlayers();
            bars.remove(p.getUUID());
        } else if (bar != null) {
            // Respawn replaces the ServerPlayer instance; reattach this player's personal bar.
            bar.addPlayer(p);
            bar.setName(Component.literal(showHappinessBar ? "Счастье" : "Дофамин"));
            bar.setColor(showHappinessBar ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.PURPLE);
            bar.setProgress(showHappinessBar
                ? happiness / (float)HAPPINESS_BAR_MAX_SECONDS
                : Math.clamp(s.getInt("dopamine") / 100f, 0f, 1f));
        }
        updateAddictionBar(p, s);
        int ticks = s.getInt("ticks") + 1;
        s.putInt("ticks", ticks);
        if (s.getBoolean("spotifyActive") && !s.getBoolean("spotifyPaused") && s.getInt("lipstickLease") > 0 && !GreyWorld.inside(p) && !NazarArena.inside(p)) {
            // Refresh continuously while playing; the short remaining duration expires on pause.
            maintainEffect(lipstickEffects, p, MobEffects.MOVEMENT_SPEED, 6, 1);
            maintainEffect(lipstickEffects, p, MobEffects.DAMAGE_BOOST, 6, 0);
            maintainEffect(lipstickEffects, p, MobEffects.DAMAGE_RESISTANCE, 6, 0);
            if (p.tickCount % 30 == 0 && p.onGround() && !p.isShiftKeyDown() && !p.isPassenger() && !p.isInWater() && !p.isInLava() && !p.getAbilities().flying && p.level().isEmptyBlock(p.blockPosition().above(2))) {
                var motion = p.getDeltaMovement();
                p.setDeltaMovement(motion.x, 0.42, motion.z);
                p.hurtMarked = true;
            }
            if (p.tickCount % 60 == 0) lipstickFireworks(p);
        }
        if (!s.getBoolean("freedom") && !showHappinessBar && !p.isCreative() && !p.isSpectator() && !hasPhone(p)) {
            // Twenty server ticks per second: lose one point every two ticks (0.1 s)
            // while the phone is absent, regardless of any stale local music session.
            if ((ticks & 1) == 0) s.putInt("dopamine", Math.max(0, s.getInt("dopamine") - 1));
        }
        if (ticks % 20 != 0) return;
        applyDopamineEffects(p, s.getInt("dopamine"));
        for (String timer : new String[]{"cooldown", "restCooldown", "foodCooldown", "craftCooldown", "walkCooldown", "sugarCooldown", "sugarRecovery", "sugarConfirmTimer", "sparkEffectSeconds", "waveEffectSeconds", "blackEffectSeconds", "nazarPodSeconds", "doubleWhopperCooldown", "octopusChatCooldown", "lipstickLease", "lipstickCooldown"})
            if (s.getInt(timer) > 0) s.putInt(timer, s.getInt(timer) - 1);
        if (!s.getBoolean("freedom") && !s.getBoolean("diBargain") && !GreyWorld.inside(p) &&
            !NazarArena.inside(p) && hasPhone(p) && s.getInt("addiction") >= 25 && !s.getBoolean("storyAddictionNotice")) {
            s.putBoolean("storyAddictionNotice", true);
            storyOctopus(p, "Обычные впечатления начинают надоедать? Мы всегда рядом, когда захочется чего-то нового.");
        }
        if (s.getBoolean("diBargain") && !GreyWorld.inside(p) && !NazarArena.inside(p)) {
            int timer = s.getInt("octopusMessageTimer");
            if (timer <= 0 && hasPhone(p)) {
                String[] messages = {
                    "Мы знаем, что мир поблек. В нашем магазине есть то, что вернёт ему краски.",
                    "Наш особый состав уже ждёт вас. Закажите его в переписке с нами.",
                    "Немного цвета никогда не помешает. Загляните в наш магазин."
                };
                String text = messages[Math.floorMod(s.getInt("octopusMessageIndex"), messages.length)];
                s.putInt("octopusMessageIndex", s.getInt("octopusMessageIndex") + 1);
                storyOctopus(p, text);
                s.putInt("octopusMessageTimer", 300);
            } else if (timer > 0) s.putInt("octopusMessageTimer", timer - 1);
        }
        if (s.getBoolean("freedom") && !s.getBoolean("storyEpilogueDone") && !GreyWorld.inside(p) && !NazarArena.inside(p)) {
            int elapsed = s.getInt("storyEpilogueSeconds") + 1;
            s.putInt("storyEpilogueSeconds", elapsed);
            if (elapsed >= 60) {
                s.putBoolean("storyEpilogueDone", true);
                p.sendSystemMessage(Component.literal("Прошла минута. Ветер, шаги, обычные звуки мира — и больше никакой шкалы, за которой нужно следить."));
                p.sendSystemMessage(Component.literal("Свобода? Возможно, это только начало."));
                p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.AMBIENT, .3f, 1.2f);
            }
        }
        if (s.getInt("sugarVisionSeconds") > 0) s.putInt("sugarVisionSeconds", s.getInt("sugarVisionSeconds") - 1);
        deliverOrder(p, s);
        advanceSession(p, s);
        // Player-local online clock: rewards expire individually after a sliding 60-second window.
        s.putLong("naturalClock", s.getLong("naturalClock") + 1);
        int seconds = s.getInt("seconds") + 1;
        if (seconds >= 30) seconds = 0;
        s.putInt("seconds", seconds);
        if (GreyWorld.inside(p)) { PhoneNetwork.sync(p); return; }
        boolean spotifyPlaying = s.getBoolean("spotifyActive") &&
            !s.getBoolean("spotifyPaused") && s.getInt("spotifyLease") > 0 && !NazarArena.inside(p);
        boolean phonePresent = hasPhone(p);
        if (s.getBoolean("freedom")) {
            if (!showHappinessBar) s.putInt("dopamine", 60);
        } else if (showHappinessBar) {
            // Happiness temporarily replaces dopamine one-for-one, so normal decay is paused.
            s.putInt("dopamineDrainSeconds", 0);
        } else if (!phonePresent) {
            // The rapid tick-based drain above replaces the normal phone-present decay.
            s.putInt("dopamineDrainSeconds", 0);
        } else if (!spotifyPlaying) {
            // With the phone present, decay remains scaled by addiction and is twice the old rate.
            int addiction = Math.clamp(s.getInt("addiction"), 0, 100);
            int originalInterval = s.getBoolean("diBargain") ? 12 : 12 - 9 * addiction / 100;
            int interval = Math.max(1, (originalInterval + DOPAMINE_DECAY_SPEED_MULTIPLIER - 1) /
                DOPAMINE_DECAY_SPEED_MULTIPLIER);
            int elapsed = s.getInt("dopamineDrainSeconds") + 1;
            if (elapsed >= interval) {
                s.putInt("dopamine", Math.max(0, s.getInt("dopamine") - 1));
                elapsed = 0;
            }
            s.putInt("dopamineDrainSeconds", elapsed);
        }
        if (!s.getBoolean("freedom") && !showHappinessBar) {
            int dopamine = s.getInt("dopamine");
            int band = dopamine < 9 ? 2 : dopamine <= 25 ? 1 : 0;
            int previousBand = s.getInt("dopamineWarningBand");
            if (band > previousBand) p.sendSystemMessage(Component.literal(band == 2
                ? "Дофамин критически низкий: " + dopamine + "%!"
                : "Дофамина осталось мало: " + dopamine + "%."));
            s.putInt("dopamineWarningBand", band);
        } else if (showHappinessBar) {
            s.putInt("dopamineWarningBand", 0);
        }
        PhoneNetwork.sync(p);
        if (ticks >= 1200) s.putInt("ticks", 0);
    }

    static int sugarPrice(int type, CompoundTag s) {
        int base = type == 1 ? 1 : type == 2 ? 2 : type == 3 ? 4 : 0;
        if (base == 0) return 0;
        String key = type == 1 ? "sparkPurchases" : type == 2 ? "wavePurchases" : "blackPurchases";
        int purchases = s.getInt(key);
        return Math.min(32, base + purchases);
    }

    private static void confirmOrder(ServerPlayer p, CompoundTag s) {
        int type = s.getInt("orderConfirm");
        s.putInt("orderConfirm", 0);
        int price = sugarPrice(type, s);
        if (price == 0 || s.getInt("order") != 0) {
            message(p, "Нет доступного заказа для подтверждения.");
            return;
        }
        int total = 0;
        for (ItemStack stack : p.getInventory().items)
            if (stack.is(Items.DIAMOND)) total += stack.getCount();
        if (total < price) { message(p, "Недостаточно алмазов."); return; }
        int remaining = price;
        for (ItemStack stack : p.getInventory().items) {
            if (!stack.is(Items.DIAMOND)) continue;
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            remaining -= take;
            if (remaining == 0) break;
        }
        p.getInventory().setChanged();
        s.putInt("order", type);
        s.putInt("deliveryTimer", 30);
        message(p, s.getBoolean("diBargain") ? "Заказ принят. Скоро сообщим координаты." : "Заказ принят. Доставка через 30 секунд игры.");
        octopusLine(s, s.getBoolean("diBargain") ? "OCTOPUS: Подготовим тайник и пришлём координаты через 30 секунд." : "OCTOPUS: Заказ принят. Доставим через 30 секунд игры.");
        int purchases = s.getInt("octopusPurchases") + 1;
        s.putInt("octopusPurchases", purchases);
        String purchaseKey = type == 1 ? "sparkPurchases" : type == 2 ? "wavePurchases" : "blackPurchases";
        s.putInt(purchaseKey, s.getInt(purchaseKey) + 1);
        String reply = purchases == 1 ? "Спасибо за доверие. Надеемся, тебе станет легче." :
            purchases == 2 ? "С возвращением. Мы уже знаем, что тебе нравится." :
            purchases == 3 ? "Кажется, без нас стало сложнее? Не волнуйся, мы всегда рядом." :
            "OCTOPUS помнит каждый заказ. Мы знаем, что ты вернёшься.";
        storyOctopus(p, reply);
    }

    private static void deliverOrder(ServerPlayer p, CompoundTag s) {
        int type = s.getInt("order");
        if (type == 0) return;
        int time = s.getInt("deliveryTimer");
        if (time > 0) { s.putInt("deliveryTimer", time - 1); return; }
        Item item = switch (type) {
            case 1 -> SPARK.get();
            case 2 -> WAVE.get();
            case 3 -> BLACK.get();
            default -> null;
        };
        if (item == null) return;
        if (s.getBoolean("diBargain")) {
            if (GreyWorld.inside(p) || NazarArena.inside(p)) return;
            var level = (net.minecraft.server.level.ServerLevel)p.level();
            for (int attempt = 0; attempt < 80; attempt++) {
                double angle = p.getRandom().nextDouble() * Math.PI * 2;
                double radius = 12 + p.getRandom().nextDouble() * 12;
                int x = (int)Math.floor(p.getX() + Math.cos(angle) * radius);
                int z = (int)Math.floor(p.getZ() + Math.sin(angle) * radius);
                for (int offset = 0; offset <= 16; offset++) {
                    int dy = offset == 0 ? 0 : (offset % 2 == 1 ? (offset + 1) / 2 : -offset / 2);
                    var pos = new net.minecraft.core.BlockPos(x, p.blockPosition().getY() + dy, z);
                    if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) ||
                        !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above()) ||
                        !level.getBlockState(pos.below()).isSolidRender(level, pos.below())) continue;
                    var parcel = new net.minecraft.world.entity.item.ItemEntity(level, x + .5, pos.getY() + .15, z + .5, new ItemStack(item));
                    parcel.setGlowingTag(true);
                    parcel.setInvulnerable(true);
                    parcel.setUnlimitedLifetime();
                    parcel.setTarget(p.getUUID());
                    if (!level.addFreshEntity(parcel)) continue;
                    s.putInt("order", 0);
                    String location = x + ", " + pos.getY() + ", " + z;
                    String note = "OCTOPUS: Заказ оставлен неподалёку: " + location + " (" + level.dimension().location() + "). Ищите подсвеченную наркоту.";
                    message(p, "Заказ на координатах: " + location);
                    octopusLine(s, note);
                    p.sendSystemMessage(Component.literal(note));
                    p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .3f, 1.2f);
                    return;
                }
            }
            // Keep the paid order and retry when the player reaches suitable loaded terrain.
            s.putInt("deliveryTimer", 10);
            return;
        }
        if (p.getInventory().add(new ItemStack(item))) {
            s.putInt("order", 0);
            message(p, "OCTOPUS доставил ваш заказ.");
            octopusLine(s, "OCTOPUS: Заказ доставлен в инвентарь. Спасибо, что выбрали нас.");
        }
    }

    private static final String DANILA_POD_TOKEN_TAG = "dfcraftDanilaToken";
    private static final String DANILA_POD_OWNER_TAG = "dfcraftDanilaOwner";
    private static final String DANILA_POD_EXPIRY_TAG = "dfcraftDanilaExpiry";
    private static final String DANILA_POD_TOKEN_STATE = "danilaPodToken";
    private static final String DANILA_POD_EXPIRY_STATE = "danilaPodExpiresAtMs";

    private static CompoundTag danilaPodData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    private static boolean matchesDanilaPod(ItemStack stack, UUID token) {
        if (!stack.is(DANILA_POD.get())) return false;
        if (token == null) return true;
        CompoundTag data = danilaPodData(stack);
        return data.hasUUID(DANILA_POD_TOKEN_TAG) && token.equals(data.getUUID(DANILA_POD_TOKEN_TAG));
    }

    private static void removeDanilaPodStacks(ServerPlayer player, UUID token) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            if (!matchesDanilaPod(player.getInventory().items.get(slot), token)) continue;
            player.getInventory().items.set(slot, ItemStack.EMPTY);
            changed = true;
        }
        if (matchesDanilaPod(player.getOffhandItem(), token)) {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            changed = true;
        }
        if (matchesDanilaPod(player.containerMenu.getCarried(), token)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    private static boolean expireDanilaPod(ServerPlayer player, CompoundTag s, boolean notify) {
        long expiresAt = s.getLong(DANILA_POD_EXPIRY_STATE);
        if (expiresAt <= 0 || System.currentTimeMillis() < expiresAt) return false;
        UUID token = s.hasUUID(DANILA_POD_TOKEN_STATE) ? s.getUUID(DANILA_POD_TOKEN_STATE) : null;
        removeDanilaPodStacks(player, token);
        s.remove(DANILA_POD_TOKEN_STATE);
        s.remove(DANILA_POD_EXPIRY_STATE);
        s.putBoolean("danilaPodSmoked", false);
        clearOwnedEffects(danilaPodEffects, player);
        if (notify) message(player, "Срок кремового «Подика Данила» истёк; предмет убран.");
        return true;
    }

    private static int requestDanilaPod(ServerPlayer player) {
        CompoundTag s = state(player);
        long now = System.currentTimeMillis();
        expireDanilaPod(player, s, false);
        long activeExpiry = s.getLong(DANILA_POD_EXPIRY_STATE);
        if (activeExpiry > now) {
            long remaining = Math.max(1L, (activeExpiry - now + 999L) / 1000L);
            message(player, "Подик Данила уже выдан; до окончания срока осталось " + remaining + " с.");
            return 0;
        }

        // A stale or duplicated stack cannot become valid when another one is issued.
        removeDanilaPodStacks(player, null);
        UUID token = UUID.randomUUID();
        long expiresAt = now + 60_000L;
        ItemStack pod = new ItemStack(DANILA_POD.get());
        CustomData.update(DataComponents.CUSTOM_DATA, pod, data -> {
            data.putUUID(DANILA_POD_OWNER_TAG, player.getUUID());
            data.putUUID(DANILA_POD_TOKEN_TAG, token);
            data.putLong(DANILA_POD_EXPIRY_TAG, expiresAt);
        });
        if (!player.getInventory().add(pod)) {
            message(player, "Освободите место в инвентаре, чтобы получить Подик Данила.");
            return 0;
        }
        s.putUUID(DANILA_POD_TOKEN_STATE, token);
        s.putLong(DANILA_POD_EXPIRY_STATE, expiresAt);
        s.putBoolean("danilaPodSmoked", false);
        message(player, "Вы получили кремовый «Подик Данила». Срок — 60 секунд с выдачи. Одно курение: до +40 дофамина и примерно +13,33 п.п. зависимости, сопротивление I и ночное зрение до конца срока; восстановление замедлится вдвое на 5 минут.");
        return 1;
    }

    private static void smokePod(ServerPlayer player) {
        var level = (net.minecraft.server.level.ServerLevel)player.level();
        level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.4, player.getZ(),
            10, 0.18, 0.22, 0.18, 0.015);
        player.playNotifySound(SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.2f, 1.25f);
    }

    private static final class OctopusSugar extends Item {
        private final int dopamine;
        private final int addiction;
        private final int kind;
        private OctopusSugar(int dopamine, int addiction, int kind) {
            super(new Item.Properties());
            this.dopamine = dopamine;
            this.addiction = addiction;
            this.kind = kind;
        }
        @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            String key = switch (kind) {
                case 0 -> "item.dfcraft.sugar_spark.tooltip";
                case 1 -> "item.dfcraft.sugar_wave.tooltip";
                default -> "item.dfcraft.sugar_black.tooltip";
            };
            tooltip.add(Component.translatable(key));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            CompoundTag s = state(p);
            if (GreyWorld.inside(p)) { message(p, "Наркота здесь не действует."); return InteractionResultHolder.fail(stack); }
            if (s.getInt("sugarCooldown") > 0) {
                message(p, "Наркоту пока нельзя использовать снова.");
                return InteractionResultHolder.fail(stack);
            }
            if (s.getInt("sugarConfirmTimer") <= 0 || s.getInt("sugarConfirmKind") != kind + 1) {
                s.putInt("sugarConfirmKind", kind + 1);
                s.putInt("sugarConfirmTimer", 10);
                message(p, "Наркота затруднит восстановление. Используйте ещё раз в течение 10 секунд для подтверждения.");
                return InteractionResultHolder.consume(stack);
            }
            s.putInt("sugarConfirmTimer", 0);
            s.putInt("sugarConfirmKind", 0);
            if (!s.getBoolean("freedom")) addToleratedDopamine(s, "sugar", dopamine);
            addAddiction(s, addiction);
            s.putInt("sugarCooldown", 90);
            s.putInt("sugarRecovery", 300);

            int boostedSeconds = switch (kind) {
                case 0 -> 20 * SUGAR_EFFECT_DURATION_MULTIPLIER;
                case 1 -> 30 * SUGAR_EFFECT_DURATION_MULTIPLIER;
                default -> 60 * SUGAR_EFFECT_DURATION_MULTIPLIER;
            };
            int happiness = Math.clamp(s.getInt("sugarVisionSeconds"), 0, HAPPINESS_BAR_MAX_SECONDS);
            happiness = Math.min(HAPPINESS_BAR_MAX_SECONDS, happiness + boostedSeconds);
            s.putInt("sugarVisionSeconds", happiness);
            mirrorHappinessToDopamine(s);
            String effectTimer = switch (kind) {
                case 0 -> "sparkEffectSeconds";
                case 1 -> "waveEffectSeconds";
                default -> "blackEffectSeconds";
            };
            s.putInt(effectTimer, Math.min(HAPPINESS_BAR_MAX_SECONDS,
                Math.max(0, s.getInt(effectTimer)) + boostedSeconds));
            s.putBoolean("happinessBarConverted", false);
            applyHappinessEffects(p, s);
            if (!p.getAbilities().instabuild) stack.shrink(1);
            String effectName = switch (kind) {
                case 0 -> "скорость и прыгучесть";
                case 1 -> "спешка и ночное зрение";
                default -> "сила и сопротивление";
            };
            message(p, "Счастье: " + happiness + " из " + HAPPINESS_BAR_MAX_SECONDS + " секунд. Эффект наркоты — " +
                effectName + " на " + boostedSeconds + " с; он не прерывается при переключении шкалы.");
            PhoneNetwork.sync(p);
            return InteractionResultHolder.consume(stack);
        }
    }

    private static final class Shawarma extends Item {
        private Shawarma() {
            super(new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8f).alwaysEdible().build()));
        }
        @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                              List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("item.dfcraft.shawarma.tooltip"));
        }
    }

    private static final class Banana extends Item {
        private Banana() {
            super(new Item.Properties().food(new FoodProperties.Builder()
                .nutrition(20).saturationModifier(1.0f).alwaysEdible().build()));
        }
        @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                              List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("item.dfcraft.banana.tooltip").withStyle(ChatFormatting.GREEN));
        }
    }

    private static final class NazarPod extends Item {
        private NazarPod(Properties properties) { super(properties); }
        @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("item.dfcraft.nazar_pod.tooltip"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            if (GreyWorld.inside(p)) {
                message(p, "Подик здесь не действует.");
                return InteractionResultHolder.fail(stack);
            }
            CompoundTag s = state(p);
            PodikReward reward = applyPodikReward(s, "nazar_pod", NAZAR_POD_DOPAMINE_BASE, NAZAR_POD_ADDICTION_BASE);
            int seconds = Math.min(180, Math.max(0, s.getInt("nazarPodSeconds")) + 30);
            s.putInt("nazarPodSeconds", seconds);
            applyNazarPodEffects(p, s);
            if (!p.getAbilities().instabuild)
                stack.hurtAndBreak(1, p, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            smokePod(p);
            String notice = "Затяжка Подика Назара: скорость I и прыгучесть I ещё " + seconds + " с. " + podikRewardText(reward);
            podikNotice(p, notice);
            PhoneNetwork.sync(p);
            return InteractionResultHolder.consume(stack);
        }
    }

    private static final class DanilaPod extends Item {
        private DanilaPod(Properties properties) { super(properties); }
        @Override public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
            if (entity.level().isClientSide()) return false;
            long expiresAt = danilaPodData(stack).getLong(DANILA_POD_EXPIRY_TAG);
            if (expiresAt > 0 && expiresAt > System.currentTimeMillis()) return false;
            entity.discard();
            return true;
        }
        @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
            super.inventoryTick(stack, level, entity, slotId, isSelected);
            if (level.isClientSide() || !(entity instanceof ServerPlayer player)) return;
            CompoundTag data = danilaPodData(stack);
            CompoundTag s = state(player);
            long itemExpiry = data.getLong(DANILA_POD_EXPIRY_TAG);
            long issuedExpiry = s.getLong(DANILA_POD_EXPIRY_STATE);
            boolean ownedIssue = data.hasUUID(DANILA_POD_OWNER_TAG) &&
                player.getUUID().equals(data.getUUID(DANILA_POD_OWNER_TAG)) &&
                data.hasUUID(DANILA_POD_TOKEN_TAG) && s.hasUUID(DANILA_POD_TOKEN_STATE) &&
                data.getUUID(DANILA_POD_TOKEN_TAG).equals(s.getUUID(DANILA_POD_TOKEN_STATE));
            if (!ownedIssue || issuedExpiry <= System.currentTimeMillis()) {
                stack.shrink(stack.getCount());
                player.getInventory().setChanged();
            } else if (itemExpiry != issuedExpiry) {
                // Player persistent state is the source of truth. Repair a mismatched
                // item-side expiry rather than silently deleting the only valid copy.
                CustomData.update(DataComponents.CUSTOM_DATA, stack,
                    tag -> tag.putLong(DANILA_POD_EXPIRY_TAG, issuedExpiry));
                player.getInventory().setChanged();
            }
        }
        @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("item.dfcraft.danila_pod.tooltip"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            CompoundTag s = state(p);
            if (GreyWorld.inside(p)) {
                message(p, "Подик здесь не действует.");
                return InteractionResultHolder.fail(stack);
            }
            if (expireDanilaPod(p, s, true)) return InteractionResultHolder.fail(stack);
            CompoundTag data = danilaPodData(stack);
            long now = System.currentTimeMillis();
            boolean current = data.hasUUID(DANILA_POD_OWNER_TAG) && p.getUUID().equals(data.getUUID(DANILA_POD_OWNER_TAG)) &&
                data.hasUUID(DANILA_POD_TOKEN_TAG) && s.hasUUID(DANILA_POD_TOKEN_STATE) &&
                data.getUUID(DANILA_POD_TOKEN_TAG).equals(s.getUUID(DANILA_POD_TOKEN_STATE)) &&
                data.getLong(DANILA_POD_EXPIRY_TAG) == s.getLong(DANILA_POD_EXPIRY_STATE) &&
                data.getLong(DANILA_POD_EXPIRY_TAG) > now;
            if (!current) {
                message(p, "Этот Подик Данила просрочен или выдан другому игроку. Запросите новый через /podik danila.");
                return InteractionResultHolder.fail(stack);
            }
            if (s.getBoolean("danilaPodSmoked")) {
                message(p, "Этот Подик Данила уже раскурен; его срок всё равно истечёт через минуту после выдачи.");
                return InteractionResultHolder.fail(stack);
            }
            PodikReward reward = applyPodikReward(s, "danila_pod", DANILA_POD_DOPAMINE_BASE, DANILA_POD_ADDICTION_BASE);
            s.putBoolean("danilaPodSmoked", true);
            applyDanilaPodEffects(p, s);
            smokePod(p);
            long remaining = Math.max(1L, (s.getLong(DANILA_POD_EXPIRY_STATE) - now + 999L) / 1000L);
            String notice = "Подик Данила: сопротивление I и ночное зрение ещё " + remaining + " с. " + podikRewardText(reward);
            podikNotice(p, notice);
            PhoneNetwork.sync(p);
            return InteractionResultHolder.consume(stack);
        }
    }

    private static final class Phone extends Item {
        private Phone(Properties properties) { super(properties); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (level.isClientSide()) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> PhoneScreen::open);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
    }
}
