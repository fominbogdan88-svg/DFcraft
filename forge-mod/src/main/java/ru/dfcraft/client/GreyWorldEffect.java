package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.ClientConfig;
import ru.dfcraft.DFcraft;

/** Applies only our own post chain and never replaces another mod's active effect. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class GreyWorldEffect {
    private static final ResourceLocation EFFECT = ResourceLocation.fromNamespaceAndPath("dfcraft", "shaders/post/grey_world.json");
    private static final ResourceLocation DIMENSION = ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_world");
    private static float amount;
    private static boolean attempted;
    private GreyWorldEffect() { }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        boolean connected = client.player != null && client.level != null;
        boolean inGrey = connected && client.level.dimension().location().equals(DIMENSION);
        float target = inGrey && ClientConfig.GREY_ENABLED.get() ? ClientConfig.GREY_INTENSITY.get().floatValue() : 0f;
        PostChain current = client.gameRenderer.currentEffect();
        boolean ours = current != null && EFFECT.toString().equals(current.getName());
        if (!connected) {
            if (ours) client.gameRenderer.shutdownEffect();
            amount = 0f;
            attempted = false;
            return;
        }
        if (target > 0f && current == null && !attempted) {
            attempted = true;
            client.gameRenderer.loadEffect(EFFECT);
            current = client.gameRenderer.currentEffect();
            ours = current != null && EFFECT.toString().equals(current.getName());
        }
        if (ours) {
            float step = 1f / 40f;
            amount = amount < target ? Math.min(target, amount + step) : Math.max(target, amount - step);
            current.setUniform("Intensity", amount);
            if (target == 0f && amount <= 0f) {
                client.gameRenderer.shutdownEffect();
                attempted = false;
            }
        } else {
            amount = 0f;
        }
        if (!inGrey) attempted = false;
    }
}
