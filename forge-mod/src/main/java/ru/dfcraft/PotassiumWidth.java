package ru.dfcraft;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Applies the potassium-driven horizontal-only hitbox change without altering player height. */
public final class PotassiumWidth {
    private PotassiumWidth() { }

    public static void apply(Player player, int potassiumMg) {
        double halfWidth = player.getBbWidth() * NutritionSystem.potassiumWidthScale(potassiumMg) * 0.5;
        AABB current = player.getBoundingBox();
        player.setBoundingBox(new AABB(
            player.getX() - halfWidth, current.minY, player.getZ() - halfWidth,
            player.getX() + halfWidth, current.maxY, player.getZ() + halfWidth));
    }
}
