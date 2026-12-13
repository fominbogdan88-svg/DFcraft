package ru.dfcraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ru.dfcraft.DFcraft;
import ru.dfcraft.NutritionSystem;
import ru.dfcraft.PhoneNetwork;

/** G-key cue used to call a nearby seated companion when protein is high. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class KarinaSignalClient {
    public static final KeyMapping SIGNAL_KEY = new KeyMapping(
        "key.dfcraft.karina_signal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.dfcraft");

    private KarinaSignalClient() { }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        if (!SIGNAL_KEY.consumeClick()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        if (PhoneClientState.get().proteinGrams() < NutritionSystem.HIGH_PROTEIN_GRAMS) return;
        PhoneNetwork.send("karina_signal", "");
    }
}
