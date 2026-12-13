package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.ResourceLocation;

/** Plays the bundled OGG track for a video through Minecraft's built-in sound engine. */
final class VideoAudioPlayer {
    private SoundInstance playing;
    private float appliedPitch = 1.0f;
    private float appliedVolume = 1.0f;

    private VideoAudioPlayer() { }

    static VideoAudioPlayer create() {
        return new VideoAudioPlayer();
    }

    boolean start(BundledVideos.Clip clip) {
        stop();
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation audio = BundledVideos.audioResource(clip);
        ResourceLocation event = BundledVideos.audioEvent(clip);
        try {
            if (mc.getResourceManager().getResource(audio).isEmpty() || mc.getSoundManager().getSoundEvent(event) == null)
                return false;

            playing = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(event));
            mc.getSoundManager().play(playing);
            appliedPitch = 1.0f;
            appliedVolume = 1.0f;
            return true;
        } catch (RuntimeException exception) {
            stop();
            return false;
        }
    }

    void tick() {
        if (playing == null) return;
        Minecraft mc = Minecraft.getInstance();
        var handle = mc.getSoundManager().soundEngine.instanceToChannel.get(playing);
        if (handle == null || handle.isStopped()) return;

        float pitch = DiAftermath.active() ? 0.5f : 1.0f;
        float volume = DiAftermath.active() ? DiAftermath.fadeVolume() : 1.0f;
        if (Math.abs(appliedPitch - pitch) < 0.001f && Math.abs(appliedVolume - volume) < 0.01f) return;
        handle.execute(channel -> {
            channel.setPitch(pitch);
            channel.setVolume(volume);
        });
        appliedPitch = pitch;
        appliedVolume = volume;
    }

    void stop() {
        if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
        playing = null;
        appliedPitch = 1.0f;
        appliedVolume = 1.0f;
    }
}
