package ru.dfcraft.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;
import ru.dfcraft.ClientConfig;

/** Renderer-specific implementation, deliberately loaded reflectively by GreyWorldEffect. */
final class GreyWorldPostProcessor {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation GREY = ResourceLocation.fromNamespaceAndPath("dfcraft", "shaders/post/grey_world.json");
    private static final ResourceLocation COLOR = ResourceLocation.fromNamespaceAndPath("dfcraft", "shaders/post/color_world.json");
    private static final ResourceLocation DIMENSION = ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_pit");
    private static PostChain chain;
    private static ResourceLocation loaded;
    private static ResourceLocation failed;
    private static int width, height;
    private static float amount;

    private GreyWorldPostProcessor() { }

    static void reset() {
        close();
        failed = null;
    }

    private static void close() {
        if (chain != null) chain.close();
        chain = null;
        loaded = null;
        width = height = 0;
        amount = 0;
    }

    static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) reset();
    }

    static void render(RenderLevelStageEvent event) {
        if (OptiFineCompat.shouldDisableOwnPostProcessing()) {
            reset();
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { reset(); return; }
        boolean grey = mc.level.dimension().location().equals(DIMENSION);
        int dopamine = PhoneClientState.get().dopamine();
        boolean bargain = PhoneClientState.get().diBargain();
        boolean sugar = PhoneClientState.get().sugarVision() && !grey;
        boolean low = !grey && dopamine >= 0 && dopamine < 9;
        ResourceLocation desired = sugar ? null : (bargain || grey || low) && ClientConfig.GREY_ENABLED.get() && ClientConfig.GREY_INTENSITY.get() > 0
            ? GREY
            : !grey && ClientConfig.COLOR_ENABLED.get() && dopamine > 75 ? COLOR : null;
        if (desired == null) {
            close();
            failed = null;
            return;
        }
        if (!desired.equals(loaded)) {
            close();
            if (desired.equals(failed)) return;
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), desired);
                loaded = desired;
                failed = null;
            } catch (Exception e) {
                failed = desired;
                LOGGER.error("DFcraft: failed to load post effect {}. Check resource packs and graphics mods.", desired, e);
                return;
            }
        }
        int w = mc.getMainRenderTarget().width, h = mc.getMainRenderTarget().height;
        try {
            if (w != width || h != height) { chain.resize(w, h); width = w; height = h; }
            float target = sugar ? 1f : bargain ? 1f : (grey || low) ? ClientConfig.GREY_INTENSITY.get().floatValue() : 1f;
            amount = Math.min(target, amount + 0.025f);
            chain.setUniform("Intensity", amount);
            chain.process(event.getPartialTick());
            mc.getMainRenderTarget().bindWrite(true);
        } catch (RuntimeException e) {
            LOGGER.error("DFcraft: post effect {} failed during rendering.", desired, e);
            close();
            failed = desired;
            mc.getMainRenderTarget().bindWrite(true);
        }
    }
}
