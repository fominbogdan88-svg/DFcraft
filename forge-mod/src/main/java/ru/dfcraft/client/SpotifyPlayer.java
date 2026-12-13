package ru.dfcraft.client;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.PhoneNetwork;

/** Local resource-pack player. Server state and reward timers remain server-side. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class SpotifyPlayer {
    private static final ResourceLocation GREY = ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_pit");
    private static SoundInstance playing;
    private static Boolean pendingPause, channelPaused;
    private static int warmup, heartbeat, previous = -1, requestedTrack = -1, startupWait;
    private static boolean lipstick, lipstickResumePending, lipstickAnnounced, greySilenced, firstTrack = true, waitingForStart;
    private SpotifyPlayer() { }
    private static ResourceLocation id(int i) { return ResourceLocation.fromNamespaceAndPath("dfcraft", i == 0 ? "spotify_lipstick" : "spotify_" + i); }
    private static ResourceLocation file(int i) { return ResourceLocation.fromNamespaceAndPath("dfcraft", "sounds/music/" + (i == 0 ? "lipstick" : "spotify_" + i) + ".ogg"); }
    private static List<Integer> availableTracks(Minecraft mc) {
        List<Integer> tracks = new ArrayList<>();
        for (int i = 0; i <= 20; i++)
            if (mc.getResourceManager().getResource(file(i)).isPresent() && mc.getSoundManager().getSoundEvent(id(i)) != null)
                tracks.add(i);
        return tracks;
    }
    public static boolean available() { return !availableTracks(Minecraft.getInstance()).isEmpty(); }
    public static boolean lipstickAvailable() { return availableTracks(Minecraft.getInstance()).contains(0); }
    public static boolean paused() { return pendingPause != null ? pendingPause : PhoneClientState.get().spotifyPaused(); }

    /** Called only from the play/pause button, never changes the selected track. */
    public static void toggle() {
        if (!PhoneClientState.get().spotifyActive()) {
            if (available()) PhoneNetwork.send("spotify_start", "");
            return;
        }
        boolean pause = !paused();
        pendingPause = pause;
        if (pause) {
            if (lipstick) lipstickResumePending = true;
            lipstickAnnounced = false;
            setChannelPaused(Minecraft.getInstance(), true);
        }
        PhoneNetwork.send(pause ? "spotify_pause" : "spotify_resume", "");
    }

    /** Switch immediately to the built-in LIPSTICK track, starting or resuming playback if needed. */
    public static void playLipstickNow() {
        Minecraft mc = Minecraft.getInstance();
        if (!availableTracks(mc).contains(0)) return;
        if (lipstickAnnounced) PhoneNetwork.send("spotify_track_normal", "");
        lipstickAnnounced = false;
        lipstickResumePending = false;
        if (playing != null) mc.getSoundManager().stop(playing);
        playing = null;
        warmup = 0;
        heartbeat = 0;
        channelPaused = null;
        lipstick = false;
        requestedTrack = 0;
        firstTrack = false;
        if (!PhoneClientState.get().spotifyActive()) {
            pendingPause = null;
            waitingForStart = true;
            startupWait = 0;
            PhoneNetwork.send("spotify_start", "");
        } else if (paused()) {
            pendingPause = false;
            PhoneNetwork.send("spotify_resume", "");
        }
    }

    private static void setChannelPaused(Minecraft mc, boolean pause) {
        // A streaming source may start asynchronously after the first pause request.
        // Repeat pause while requested rather than assuming that one early call stuck.
        if (playing == null || (!pause && Boolean.FALSE.equals(channelPaused))) return;
        var handle = mc.getSoundManager().soundEngine.instanceToChannel.get(playing);
        if (handle == null || handle.isStopped()) return;
        handle.execute(pause ? Channel::pause : Channel::unpause);
        channelPaused = pause;
    }
    private static void stop(Minecraft mc) {
        if (playing != null) mc.getSoundManager().stop(playing);
        playing = null; warmup = 0; heartbeat = 0; lipstick = false; lipstickResumePending = false;
        lipstickAnnounced = false; pendingPause = null; channelPaused = null;
        firstTrack = true; requestedTrack = -1; waitingForStart = false; startupWait = 0;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && (mc.level.dimension().location().equals(GREY) || PhoneClientState.get().diBargain())) {
            stop(mc);
            // Stop vanilla background music and jukebox sounds on this client, without muting other sound categories.
            if (mc.player != null && (!greySilenced || mc.player.tickCount % 20 == 0)) {
                mc.getMusicManager().stopPlaying();
                mc.getSoundManager().stop(null, SoundSource.RECORDS);
            }
            greySilenced = true;
            return;
        }
        greySilenced = false;
        if (mc.player == null || mc.level == null) {
            stop(mc); return;
        }
        if (!PhoneClientState.get().spotifyActive()) {
            // Keep a forced LIPSTICK selection briefly while the server acknowledges startup.
            if (waitingForStart && requestedTrack >= 0 && ++startupWait < 100) return;
            stop(mc); return;
        }
        waitingForStart = false;
        startupWait = 0;
        // Vanilla background music is separate from the phone sound and otherwise
        // can keep playing when the phone track is paused.
        mc.getMusicManager().stopPlaying();
        boolean serverPaused = PhoneClientState.get().spotifyPaused();
        if (pendingPause != null && pendingPause == serverPaused) pendingPause = null;
        boolean pause = pendingPause != null ? pendingPause : serverPaused;
        if (pause) { setChannelPaused(mc, true); return; }
        // Wait for server acknowledgement before resuming playback or LIPSTICK effects.
        if (serverPaused) return;
        if (Boolean.TRUE.equals(channelPaused)) {
            setChannelPaused(mc, false);
            if (!Boolean.TRUE.equals(channelPaused)) warmup = Math.max(warmup, 40);
        }

        boolean audioActive = playing != null && mc.getSoundManager().isActive(playing);
        if (audioActive) warmup = 0;
        else if (warmup > 0) warmup--;
        if (playing == null || (warmup == 0 && !audioActive)) {
            // The prior sound has actually ended. Release LIPSTICK before choosing
            // another track so its server-side territory begins contracting now.
            boolean releasedLipstick = lipstickAnnounced;
            if (releasedLipstick) {
                PhoneNetwork.send("spotify_track_normal", "");
                lipstickAnnounced = false;
                lipstickResumePending = false;
            }
            List<Integer> candidates = availableTracks(mc);
            if (candidates.isEmpty()) { stop(mc); PhoneNetwork.send("spotify_stop", ""); return; }
            int selected;
            if (requestedTrack >= 0 && candidates.contains(requestedTrack)) {
                selected = requestedTrack;
            } else {
                if (firstTrack && candidates.size() > 1) candidates.remove(Integer.valueOf(0));
                if (candidates.size() > 1) candidates.remove(Integer.valueOf(previous));
                selected = candidates.get(mc.player.getRandom().nextInt(candidates.size()));
            }
            requestedTrack = -1;
            previous = selected;
            firstTrack = false;
            lipstick = selected == 0;
            if (!lipstick && !releasedLipstick) PhoneNetwork.send("spotify_track_normal", "");
            heartbeat = 0;
            playing = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(id(selected)));
            mc.getSoundManager().play(playing);
            channelPaused = null;
            warmup = 40;
            audioActive = mc.getSoundManager().isActive(playing);
            if (audioActive) warmup = 0;
        }

        audioActive = playing != null && mc.getSoundManager().isActive(playing);
        if (audioActive) {
            if (lipstick && !lipstickAnnounced) {
                PhoneNetwork.send(lipstickResumePending ? "lipstick_resume" : "lipstick_start", "");
                lipstickAnnounced = true;
                lipstickResumePending = false;
            }
            if (++heartbeat >= 200) {
                heartbeat = 0;
                PhoneNetwork.send(lipstick ? "lipstick_heartbeat" : "spotify_heartbeat", "");
            }
        }
    }
}
