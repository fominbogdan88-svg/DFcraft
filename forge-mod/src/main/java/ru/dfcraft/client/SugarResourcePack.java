package ru.dfcraft.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import ru.dfcraft.DFcraft;

/** Temporarily select a separately installed pack, without changing the saved pack list. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class SugarResourcePack {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PACK_ID = "file/tooniverse_32x_v1.3.3_for_1.20.6-1.21.zip";
    private static final String PACK_NAME = "tooniverse_32x_v1.3.3_for_1.20.6-1.21.zip";
    private static boolean addedByMod, attempted, reloading;
    private SugarResourcePack() { }

    private static void refresh(Minecraft mc) {
        reloading = true;
        mc.reloadResourcePacks().whenComplete((ignored, error) -> mc.execute(() -> {
            reloading = false;
            if (error != null) {
                LOGGER.error("DFcraft: resource-pack reload failed", error);
                if (mc.player != null) mc.player.sendSystemMessage(Component.literal("DFcraft: не удалось загрузить ресурспак Tooniverse."));
            }
        }));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean desired = mc.level != null && mc.player != null && PhoneClientState.get().sugarVision() &&
            !mc.level.dimension().location().equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_pit"));
        if (reloading) return;
        var repository = mc.getResourcePackRepository();
        if (!desired) {
            attempted = false;
            if (addedByMod) {
                addedByMod = false;
                if (repository.removePack(PACK_ID)) refresh(mc);
            }
            return;
        }
        if (attempted) return;
        attempted = true;
        repository.reload();
        if (!repository.isAvailable(PACK_ID)) {
            mc.player.sendSystemMessage(Component.literal("DFcraft: для сахарного эффекта положите " + PACK_NAME + " в папку resourcepacks, не включая его вручную."));
            return;
        }
        // Respect a pack that the player selected before this effect.
        if (repository.getSelectedIds().contains(PACK_ID)) return;
        if (repository.addPack(PACK_ID)) {
            addedByMod = true;
            refresh(mc);
        }
    }
}
