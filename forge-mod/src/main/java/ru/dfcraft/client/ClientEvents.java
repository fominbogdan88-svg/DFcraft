package ru.dfcraft.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

@Mod.EventBusSubscriber(modid = DFcraft.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() { }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DFcraft.DI.get(), DiRenderer::new);
        event.registerEntityRenderer(DFcraft.NAZAR.get(), NazarRenderer::new);
        event.registerEntityRenderer(DFcraft.MOMO_TAXI.get(), MomoTaxiRenderer::new);
        event.registerEntityRenderer(DFcraft.KARINA.get(), KarinaRenderer::new);
        event.registerEntityRenderer(DFcraft.MOMO.get(), MomoRenderer::new);
        event.registerEntityRenderer(DFcraft.SON.get(), SonRenderer::new);
        event.registerEntityRenderer(DFcraft.MAMO.get(), MamoRenderer::new);
    }
    @SubscribeEvent public static void layerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MomoTaxiModel.LAYER_LOCATION, MomoTaxiModel::createBodyLayer);
    }
    @SubscribeEvent public static void keyMappings(RegisterKeyMappingsEvent event) {
        event.register(VideoFeed.CLOSE_KEY);
        event.register(VideoFeed.SKIP_KEY);
        event.register(KarinaSignalClient.SIGNAL_KEY);
    }
    @SubscribeEvent public static void guiLayers(AddGuiOverlayLayersEvent event) {
        // Keep the full-screen Dota replay behind both independently rendered feed windows.
        event.getLayeredDraw().add(ForgeLayeredDraw.VANILLA_ROOT,
            ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "dota_replay_video"),
            (graphics, deltaTracker) -> DotaVideoPlayer.render(graphics));
        event.getLayeredDraw().add(ForgeLayeredDraw.VANILLA_ROOT,
            ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "video_feed_windows"),
            (graphics, deltaTracker) -> VideoFeed.render(graphics));
        event.getLayeredDraw().add(ForgeLayeredDraw.VANILLA_ROOT,
            ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "lipstick_domain_alert"),
            (graphics, deltaTracker) -> LipstickAlert.render(graphics));
        event.getLayeredDraw().add(ForgeLayeredDraw.VANILLA_ROOT,
            ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "nutrition_meters"),
            (graphics, deltaTracker) -> NutritionHud.render(graphics));
        event.getLayeredDraw().add(ForgeLayeredDraw.VANILLA_ROOT,
            ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "di_aftermath"),
            (graphics, deltaTracker) -> DiAftermath.render(graphics));
    }
}
