package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

/** Ten-second, local-media slowdown and fade after leaving Di's trial unresolved. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class DiAftermath {
    private static final int DEFAULT_DURATION_TICKS = 200;
    private static final long SLOW_FRAME_DELAY_MS = 50L;
    private static volatile int remainingTicks;
    private static volatile int durationTicks = DEFAULT_DURATION_TICKS;

    private DiAftermath() { }

    public static void start(int ticks) {
        durationTicks = Math.clamp(ticks, 1, 1_200);
        remainingTicks = durationTicks;
        SpotifyPlayer.startAfterDi();
    }

    public static boolean active() { return remainingTicks > 0; }

    public static void stop() {
        remainingTicks = 0;
        durationTicks = DEFAULT_DURATION_TICKS;
        VideoFeed.closeAllForAftermath();
        DotaVideoPlayer.stop();
        SpotifyPlayer.stopAfterDi();
    }

    /** 1.0 at the start, declining linearly to silence/black at the end. */
    public static float fadeVolume() {
        int remaining = remainingTicks;
        return remaining <= 0 ? 0.0f : Math.clamp(remaining / (float)durationTicks, 0.0f, 1.0f);
    }

    /** Playback speed for embedded video frames. */
    public static double playbackSpeed() { return active() ? 0.5 : 1.0; }

    /** Back-pressure local FFmpeg output so the video timeline advances at half speed. */
    public static long frameDelayMillis() { return active() ? SLOW_FRAME_DELAY_MS : 0L; }

    /** Stretch local 44.1 kHz signed 16-bit stereo PCM by two and fade it to silence. */
    public static int transformPcm16Stereo(byte[] source, int length, byte[] target) {
        int aligned = length - length % 4;
        float volume = fadeVolume();
        int output = 0;
        for (int input = 0; input < aligned; input += 4) {
            int left = (short)((source[input + 1] & 0xff) << 8 | (source[input] & 0xff));
            int right = (short)((source[input + 3] & 0xff) << 8 | (source[input + 2] & 0xff));
            int scaledLeft = Math.clamp(Math.round(left * volume), Short.MIN_VALUE, Short.MAX_VALUE);
            int scaledRight = Math.clamp(Math.round(right * volume), Short.MIN_VALUE, Short.MAX_VALUE);
            byte leftLow = (byte)(scaledLeft & 0xff), leftHigh = (byte)(scaledLeft >> 8);
            byte rightLow = (byte)(scaledRight & 0xff), rightHigh = (byte)(scaledRight >> 8);
            for (int repeat = 0; repeat < 2; repeat++) {
                target[output++] = leftLow;
                target[output++] = leftHigh;
                target[output++] = rightLow;
                target[output++] = rightHigh;
            }
        }
        return output;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            remainingTicks = 0;
            durationTicks = DEFAULT_DURATION_TICKS;
            return;
        }
        if (remainingTicks <= 0) return;
        remainingTicks--;
        if (remainingTicks == 0) stop();
    }

    public static void render(GuiGraphics graphics) {
        int remaining = remainingTicks;
        if (remaining <= 0) return;
        Minecraft minecraft = Minecraft.getInstance();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        float progress = 1.0f - fadeVolume();
        int shade = Math.clamp(Math.round(255.0f * progress), 0, 255);
        if (shade > 0) graphics.fill(0, 0, width, height, (shade << 24));
        int textAlpha = progress < 0.85f ? 255 : Math.clamp(Math.round(255.0f * (1.0f - progress) / 0.15f), 0, 255);
        int color = (textAlpha << 24) | 0x00f0e6df;
        graphics.drawCenteredString(minecraft.font, Component.translatable("ui.dfcraft.di_aftermath"),
            width / 2, height / 2 - 6, color);
        int smallAlpha = Math.min(textAlpha, 160);
        graphics.drawCenteredString(minecraft.font, Component.literal("…"),
            width / 2, height / 2 + 12, (smallAlpha << 24) | 0x00c6b9ae);
    }
}
