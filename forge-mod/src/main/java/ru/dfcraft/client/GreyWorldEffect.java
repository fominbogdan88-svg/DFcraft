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

/** Never replaces effects belonging to vanilla or another mod. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class GreyWorldEffect {
    private static final ResourceLocation GREY = ResourceLocation.fromNamespaceAndPath("dfcraft", "shaders/post/grey_world.json");
    private static final ResourceLocation COLOR = ResourceLocation.fromNamespaceAndPath("dfcraft", "shaders/post/color_world.json");
    private static final ResourceLocation DIMENSION = ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_world");
    private static ResourceLocation attempted;
    private static float amount;
    private GreyWorldEffect() { }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean connected = mc.player != null && mc.level != null;
        boolean grey = connected && mc.level.dimension().location().equals(DIMENSION);
        ResourceLocation desired = grey && ClientConfig.GREY_ENABLED.get() ? GREY :
            connected && !grey && ClientConfig.COLOR_ENABLED.get() && PhoneClientState.get().dopamine() >= 85 ? COLOR : null;
        PostChain current = mc.gameRenderer.currentEffect();
        boolean ours = current != null && (GREY.toString().equals(current.getName()) || COLOR.toString().equals(current.getName()));
        boolean same = ours && desired != null && desired.toString().equals(current.getName());
        if (ours && !same) {
            amount = Math.max(0, amount - 0.05f);
            current.setUniform("Intensity", amount);
            if (amount == 0) { mc.gameRenderer.shutdownEffect(); attempted = null; }
            return;
        }
        if (desired == null) { attempted = null; amount = 0; return; }
        if (current == null && !desired.equals(attempted)) {
            attempted = desired;
            mc.gameRenderer.loadEffect(desired);
            current = mc.gameRenderer.currentEffect();
            same = current != null && desired.toString().equals(current.getName());
        }
        if (same) {
            float target = desired.equals(GREY) ? ClientConfig.GREY_INTENSITY.get().floatValue() : 1f;
            amount = amount < target ? Math.min(target, amount + 0.025f) : Math.max(target, amount - 0.025f);
            current.setUniform("Intensity", amount);
        } else amount = 0;
    }
}
