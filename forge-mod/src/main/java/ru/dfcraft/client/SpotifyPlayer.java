package ru.dfcraft.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.PhoneNetwork;

/** Local resource-pack player. Server state and reward timers remain server-side. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class SpotifyPlayer {
    private static SoundInstance playing;
    private static int warmup, heartbeat;
    private static int previous = -1;
    private static boolean lipstick;
    private SpotifyPlayer() { }
    private static ResourceLocation id(int i) { return ResourceLocation.fromNamespaceAndPath("dfcraft", i == 0 ? "spotify_lipstick" : "spotify_" + i); }
    private static ResourceLocation file(int i) { return ResourceLocation.fromNamespaceAndPath("dfcraft", "sounds/music/" + (i == 0 ? "lipstick" : "spotify_" + i) + ".ogg"); }
    private static List<Integer> availableTracks(Minecraft mc) {
        List<Integer> tracks = new ArrayList<>();
        for (int i = 0; i <= 10; i++)
            if (mc.getResourceManager().getResource(file(i)).isPresent() && mc.getSoundManager().getSoundEvent(id(i)) != null)
                tracks.add(i);
        return tracks;
    }
    public static boolean available() { return !availableTracks(Minecraft.getInstance()).isEmpty(); }
    private static void stop(Minecraft mc) {
        if (playing != null) mc.getSoundManager().stop(playing);
        playing = null; warmup = 0; heartbeat = 0; lipstick = false;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !PhoneClientState.get().session().equals("spotify")) {
            stop(mc); return;
        }
        if (warmup > 0) warmup--;
        if (playing == null || (warmup == 0 && !mc.getSoundManager().isActive(playing))) {
            List<Integer> candidates = availableTracks(mc);
            if (candidates.isEmpty()) { stop(mc); PhoneNetwork.send("spotify_stop", ""); return; }
            if (candidates.size() > 1) candidates.remove(Integer.valueOf(previous));
            int selected = candidates.get(mc.player.getRandom().nextInt(candidates.size()));
            previous = selected;
            lipstick = selected == 0;
            PhoneNetwork.send(lipstick ? "lipstick_start" : "spotify_track_normal", "");
            heartbeat = 0;
            playing = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(id(selected)));
            mc.getSoundManager().play(playing);
            warmup = 40;
        }
        if (++heartbeat >= 200) { heartbeat = 0; PhoneNetwork.send(lipstick ? "lipstick_heartbeat" : "spotify_heartbeat", ""); }
    }
}
