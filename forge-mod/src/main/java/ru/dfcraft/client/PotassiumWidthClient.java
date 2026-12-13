package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.NutritionSystem;
import ru.dfcraft.PotassiumWidth;

import java.util.HashMap;
import java.util.Map;

/** Mirrors server potassium width state to player hitboxes and rendered player models. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class PotassiumWidthClient {
    private static final Map<Integer, Integer> POTASSIUM_BY_ENTITY = new HashMap<>();

    private PotassiumWidthClient() { }

    public static void receive(int entityId, int potassiumMg) {
        POTASSIUM_BY_ENTITY.put(entityId, potassiumMg);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            POTASSIUM_BY_ENTITY.clear();
            return;
        }
        for (Player player : client.level.players()) {
            PotassiumWidth.apply(player, POTASSIUM_BY_ENTITY.getOrDefault(
                player.getId(), NutritionSystem.INITIAL_POTASSIUM_MG));
        }
    }

    @SubscribeEvent
    public static void renderPre(RenderPlayerEvent.Pre event) {
        float scale = (float)widthScale(event.getEntity());
        if (scale < 1.0F) event.getPoseStack().scale(scale, 1.0F, scale);
    }

    @SubscribeEvent
    public static void renderPost(RenderPlayerEvent.Post event) {
        float scale = (float)widthScale(event.getEntity());
        if (scale < 1.0F) {
            PoseStack pose = event.getPoseStack();
            pose.scale(1.0F / scale, 1.0F, 1.0F / scale);
        }
    }

    private static double widthScale(Player player) {
        return NutritionSystem.potassiumWidthScale(POTASSIUM_BY_ENTITY.getOrDefault(
            player.getId(), NutritionSystem.INITIAL_POTASSIUM_MG));
    }
}
