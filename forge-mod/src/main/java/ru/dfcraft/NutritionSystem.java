package ru.dfcraft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.food.FoodProperties;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/** Server-authoritative game-only protein and potassium balances. */
public final class NutritionSystem {
    public static final int MAX_PROTEIN_GRAMS = 200;
    public static final int MAX_POTASSIUM_MG = 5_000;
    public static final int HIGH_PROTEIN_GRAMS = 150;
    public static final int INITIAL_PROTEIN_GRAMS = 0;
    public static final int INITIAL_POTASSIUM_MG = 2_500;
    private static final int LOW_POTASSIUM_ONSET_MG = INITIAL_POTASSIUM_MG;
    private static final String PROTEIN_KEY = "nutritionProteinGrams";
    private static final String POTASSIUM_KEY = "nutritionPotassiumMg";

    /** Values are approximate per edible item; a positive drain amount is a game-only K+ penalty. */
    public record Profile(int proteinGrams, int potassiumMg, int potassiumDrainMg) {
        public int potassiumChangeMg() { return potassiumMg - potassiumDrainMg; }
    }

    /** Calculated hunger and nutrient values for any placeable block item. */
    public record BlockMeal(int hungerPoints, float saturationModifier, Profile nutrients) { }

    private static final Map<String, Profile> VANILLA_PROFILES = Map.ofEntries(
        Map.entry("apple", new Profile(0, 107, 0)),
        Map.entry("golden_apple", new Profile(0, 120, 0)),
        Map.entry("enchanted_golden_apple", new Profile(0, 160, 0)),
        Map.entry("bread", new Profile(8, 115, 0)),
        Map.entry("baked_potato", new Profile(4, 535, 0)),
        Map.entry("potato", new Profile(2, 421, 0)),
        Map.entry("poisonous_potato", new Profile(2, 300, 0)),
        Map.entry("carrot", new Profile(1, 320, 0)),
        Map.entry("golden_carrot", new Profile(1, 200, 0)),
        Map.entry("beetroot", new Profile(2, 325, 0)),
        Map.entry("beetroot_soup", new Profile(5, 550, 0)),
        Map.entry("melon_slice", new Profile(1, 112, 0)),
        Map.entry("sweet_berries", new Profile(1, 77, 0)),
        Map.entry("glow_berries", new Profile(1, 100, 0)),
        Map.entry("chorus_fruit", new Profile(1, 250, 0)),
        Map.entry("dried_kelp", new Profile(3, 440, 0)),
        Map.entry("mushroom_stew", new Profile(5, 550, 0)),
        Map.entry("suspicious_stew", new Profile(4, 350, 0)),
        Map.entry("rabbit_stew", new Profile(20, 900, 0)),
        Map.entry("pumpkin_pie", new Profile(4, 350, 500)),
        Map.entry("cake", new Profile(2, 90, 240)),
        Map.entry("cookie", new Profile(1, 35, 100)),
        Map.entry("honey_bottle", new Profile(0, 10, 50)),
        Map.entry("beef", new Profile(22, 318, 0)),
        Map.entry("cooked_beef", new Profile(26, 384, 0)),
        Map.entry("porkchop", new Profile(21, 350, 0)),
        Map.entry("cooked_porkchop", new Profile(27, 410, 0)),
        Map.entry("chicken", new Profile(20, 240, 0)),
        Map.entry("cooked_chicken", new Profile(26, 270, 0)),
        Map.entry("shawarma", new Profile(20, 350, 0)),
        Map.entry("banana", new Profile(MAX_PROTEIN_GRAMS, MAX_POTASSIUM_MG, 0)),
        Map.entry("mutton", new Profile(21, 310, 0)),
        Map.entry("cooked_mutton", new Profile(25, 330, 0)),
        Map.entry("rabbit", new Profile(29, 380, 0)),
        Map.entry("cooked_rabbit", new Profile(32, 430, 0)),
        Map.entry("cod", new Profile(18, 413, 0)),
        Map.entry("cooked_cod", new Profile(23, 413, 0)),
        Map.entry("salmon", new Profile(20, 490, 0)),
        Map.entry("cooked_salmon", new Profile(25, 526, 0)),
        Map.entry("tropical_fish", new Profile(17, 380, 0)),
        Map.entry("pufferfish", new Profile(17, 300, 0)),
        Map.entry("rotten_flesh", new Profile(6, 340, 0)),
        Map.entry("spider_eye", new Profile(1, 40, 0))
    );

    private NutritionSystem() { }

    static void initialize(CompoundTag state) {
        if (!state.contains(PROTEIN_KEY)) state.putInt(PROTEIN_KEY, INITIAL_PROTEIN_GRAMS);
        if (!state.contains(POTASSIUM_KEY)) state.putInt(POTASSIUM_KEY, INITIAL_POTASSIUM_MG);
        state.putInt(PROTEIN_KEY, Math.clamp(state.getInt(PROTEIN_KEY), 0, MAX_PROTEIN_GRAMS));
        state.putInt(POTASSIUM_KEY, Math.clamp(state.getInt(POTASSIUM_KEY), 0, MAX_POTASSIUM_MG));
    }

    public static int proteinGrams(CompoundTag state) {
        initialize(state);
        return state.getInt(PROTEIN_KEY);
    }

    public static int potassiumMg(CompoundTag state) {
        initialize(state);
        return state.getInt(POTASSIUM_KEY);
    }

    /** Spend stored protein for a crafting action without allowing the balance to go negative. */
    public static boolean spendProtein(ServerPlayer player, int grams) {
        if (grams < 0) return false;
        CompoundTag state = DFcraft.state(player);
        initialize(state);
        int current = state.getInt(PROTEIN_KEY);
        if (current < grams) return false;
        int remaining = current - grams;
        state.putInt(PROTEIN_KEY, remaining);
        if (remaining < MAX_PROTEIN_GRAMS) state.putInt("proteinExcessTicks", 0);
        return true;
    }

    /** Continuous low-potassium severity: zero at the starting reserve and one at depletion. */
    public static double lowPotassiumSeverity(int potassiumMg) {
        int safe = Math.clamp(potassiumMg, 0, MAX_POTASSIUM_MG);
        return Math.clamp((LOW_POTASSIUM_ONSET_MG - safe) / (double)LOW_POTASSIUM_ONSET_MG, 0.0, 1.0);
    }

    /** Horizontal player width multiplier: unchanged at the starting reserve, 30% narrower at the cap. */
    public static double potassiumWidthScale(int potassiumMg) {
        int safe = Math.clamp(potassiumMg, 0, MAX_POTASSIUM_MG);
        double severity = Math.clamp((safe - INITIAL_POTASSIUM_MG) /
            (double)(MAX_POTASSIUM_MG - INITIAL_POTASSIUM_MG), 0.0, 1.0);
        return 1.0 - severity * 0.30;
    }

    /** Returns a profile for every item with Minecraft's food component, including modded foods. */
    public static Profile profile(ItemStack stack) {
        if (stack.is(Items.CAKE)) return VANILLA_PROFILES.get("cake");
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null) {
            BlockMeal blockMeal = blockMeal(stack);
            return blockMeal == null ? null : blockMeal.nutrients();
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String path = key == null ? "" : key.getPath();
        Profile known = VANILLA_PROFILES.get(path);
        if (known != null) return known;

        int nutrition = Math.max(1, food.nutrition());
        boolean proteinRich = hasAny(path, "beef", "pork", "chicken", "mutton", "rabbit", "cod", "salmon", "fish", "meat", "egg");
        int protein = proteinRich ? 4 + nutrition * 3 : hasAny(path, "stew", "soup", "bread")
            ? nutrition * 2 : Math.max(1, nutrition / 2);
        int potassium = nutrition * 110 + (hasAny(path, "fruit", "berry", "berries", "vegetable", "carrot", "potato") ? 100 : 0);
        int drain = hasAny(path, "cookie", "cake", "pie", "honey", "candy", "sweet")
            ? Math.max(80, nutrition * 60) : 0;
        return new Profile(protein, potassium, drain);
    }

    public static BlockMeal blockMeal(ItemStack stack) {
        if (stack.is(Items.CAKE)) return new BlockMeal(2, 0.1f, VANILLA_PROFILES.get("cake"));
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) return new BlockMeal(food.nutrition(), food.saturation(), profile(stack));
        if (!(stack.getItem() instanceof BlockItem)) return null;

        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String path = key == null ? "" : key.getPath();
        boolean richPlant = hasAny(path, "hay", "wheat", "mushroom", "fungus", "kelp", "bamboo",
            "melon", "pumpkin", "carrot", "potato", "beetroot", "nether_wart", "cocoa", "sugar_cane");
        boolean plant = richPlant || hasAny(path, "leaves", "moss", "grass", "flower", "vine", "root",
            "cactus", "sapling", "bush", "berry", "wood", "log", "planks", "sponge", "wool", "honey");
        boolean mineral = hasAny(path, "stone", "deepslate", "ore", "iron", "gold", "copper", "diamond",
            "emerald", "lapis", "redstone", "quartz", "amethyst", "netherite", "obsidian", "andesite",
            "diorite", "granite", "blackstone", "basalt", "tuff", "calcite");
        boolean softNatural = hasAny(path, "dirt", "sand", "clay", "mud", "snow", "ice", "slime");

        int hunger = richPlant ? 4 : plant || softNatural ? 2 : 1;
        int protein = hasAny(path, "wool", "honey") ? 4 : richPlant ? 2 + hunger * 2 : plant ? 2 : 0;
        int potassium = plant ? 120 + hunger * 100 : mineral ? 15 : 25 + hunger * 25;
        float saturation = richPlant ? 0.35f : plant ? 0.20f : softNatural ? 0.10f : 0.05f;
        return new BlockMeal(hunger, saturation, new Profile(protein, potassium, 0));
    }

    static void consume(ServerPlayer player, ItemStack stack) {
        Profile profile = profile(stack);
        if (profile == null) return;
        CompoundTag state = DFcraft.state(player);
        initialize(state);
        // Protein never has a negative food modifier: meals may add it or leave it unchanged.
        int protein = Math.clamp(state.getInt(PROTEIN_KEY) + Math.max(0, profile.proteinGrams()),
            0, MAX_PROTEIN_GRAMS);
        state.putInt(PROTEIN_KEY, protein);
        if (protein < MAX_PROTEIN_GRAMS) state.putInt("proteinExcessTicks", 0);
        state.putInt(POTASSIUM_KEY, Math.clamp(state.getInt(POTASSIUM_KEY) + profile.potassiumChangeMg(),
            0, MAX_POTASSIUM_MG));
    }

    private static boolean hasAny(String text, String... parts) {
        for (String part : parts) if (text.contains(part)) return true;
        return false;
    }
}
