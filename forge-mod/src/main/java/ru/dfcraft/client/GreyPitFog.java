package ru.dfcraft.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

/** Local ash-grey, distance-limited atmosphere, only in the dopamine pit. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class GreyPitFog {
    private static final ResourceLocation PIT = ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_pit");
    private GreyPitFog() { }
    private static boolean active() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension().location().equals(PIT);
    }
    @SubscribeEvent public static void color(ViewportEvent.ComputeFogColor e) {
        if (!active() || e.getCamera().getFluidInCamera() != FogType.NONE) return;
        e.setRed(0.31f); e.setGreen(0.31f); e.setBlue(0.32f);
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e) {
        if (!active() || e.getType() != FogType.NONE) return;
        e.setNearPlaneDistance(4f);
        e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(), 36f));
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }
}
