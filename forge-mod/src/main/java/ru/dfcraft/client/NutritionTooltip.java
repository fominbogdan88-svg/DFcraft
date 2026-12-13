package ru.dfcraft.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.NutritionSystem;

/** Adds the nutrition values to every vanilla or modded edible item's tooltip. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class NutritionTooltip {
    private NutritionTooltip() { }

    @SubscribeEvent public static void itemTooltip(ItemTooltipEvent event) {
        NutritionSystem.Profile profile = NutritionSystem.profile(event.getItemStack());
        if (profile == null) return;
        var tooltip = event.getToolTip();
        NutritionSystem.BlockMeal blockMeal = NutritionSystem.blockMeal(event.getItemStack());
        if (blockMeal != null) tooltip.add(Component.translatable(
            "tooltip.dfcraft.nutrition.block_food", blockMeal.hungerPoints()).withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.dfcraft.nutrition.protein", profile.proteinGrams())
            .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.dfcraft.nutrition.potassium", profile.potassiumMg())
            .withStyle(ChatFormatting.AQUA));
        int change = profile.potassiumChangeMg();
        String signedChange = (change < 0 ? "−" : "+") + Math.abs(change);
        int color = change < 0 ? 0xffff7777 : 0xff72e8b2;
        tooltip.add(Component.translatable("tooltip.dfcraft.nutrition.balance", signedChange)
            .withStyle(style -> style.withColor(color)));
    }
}
