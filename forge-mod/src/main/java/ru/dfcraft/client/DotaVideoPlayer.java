package ru.dfcraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;

/** Independent full-screen Dota replay using bundled clips or optional local overrides. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class DotaVideoPlayer {
    private static final int FRAME_WIDTH = BundledVideos.FRAME_WIDTH;
    private static final int FRAME_HEIGHT = BundledVideos.FRAME_HEIGHT;
    private static final int FRAME_BYTES = FRAME_WIDTH * FRAME_HEIGHT * 4;
    private static final int VIDEO_FPS = 20;
    private static final ResourceLocation TEXTURE_ID = ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "dota_replay_video");
    private static final AtomicLong FRAME_SEQUENCE = new AtomicLong();
    private static final Object FRAME_LOCK = new Object();
    private static final Object PROCESS_LOCK = new Object();
    private static final ArrayDeque<byte[]> FRAME_POOL = new ArrayDeque<>(3);
    private static final VideoAudioPlayer VIDEO_AUDIO = VideoAudioPlayer.create();

    private static volatile boolean active;
    private static volatile int generation;
    private static volatile byte[] latestFrame;
    private static volatile Process videoProcess;
    private static volatile Process audioProcess;
    private static volatile SourceDataLine audioLine;

    private static DynamicTexture texture;
    private static NativeImage textureImage;
    private static long uploadedSequence = -1;

    private DotaVideoPlayer() { }

    /** Start the selected bundled replay, honoring an optional local override when FFmpeg is available. */
    public static void start(int preferredClip) {
        if (active) stop();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        List<BundledVideos.Clip> clips = BundledVideos.all();
        if (clips.isEmpty()) {
            showNotice("В ресурсах мода не найдены видео для повтора Dota.");
            return;
        }

        BundledVideos.Clip clip = clips.get(Math.floorMod(preferredClip, clips.size()));
        Path localOverride = findLocalOverride(mc.gameDirectory.toPath().resolve("config").resolve("dfcraft").resolve("videos"), clip.id());
        if (localOverride != null && !MediaTools.commandAvailable("ffmpeg")) localOverride = null;
        generation++;
        int run = generation;
        active = true;
        clearLatestFrame();
        mc.execute(VIDEO_AUDIO::stop);
        PhoneScreen.closeForDotaVideo();
        Path selectedLocalFile = localOverride;
        Thread worker = new Thread(() -> play(run, clip, selectedLocalFile), "DFcraft-dota-replay");
        worker.setDaemon(true);
        worker.start();
    }

    private static Path findLocalOverride(Path folder, String clipId) {
        if (!Files.isDirectory(folder)) return null;
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(VideoFeed::isVideoFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(clipId))
                .sorted(Comparator.comparing(path -> path.toString().toLowerCase(Locale.ROOT)))
                .findFirst().orElse(null);
        } catch (IOException exception) {
            return null;
        }
    }

    private static void play(int run, BundledVideos.Clip clip, Path localFile) {
        String notice = null;
        try {
            boolean played;
            if (localFile == null) {
                played = playClip(run, clip);
            } else {
                try {
                    played = playLocalClip(run, localFile);
                } catch (IOException exception) {
                    played = false;
                }
                if (!played && isCurrent(run)) {
                    clearLatestFrame();
                    played = playClip(run, clip);
                    if (played) notice = "Локальный повтор недоступен; запущено встроенное видео Dota.";
                }
            }
            if (!played && isCurrent(run) && notice == null)
                notice = "Не удалось воспроизвести повтор Dota.";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (IOException exception) {
            notice = localFile == null
                ? "Не удалось прочитать встроенный повтор Dota из ресурсов мода."
                : "Не удалось прочитать локальный повтор Dota.";
        } catch (Exception exception) {
            notice = "Ошибка встроенного повтора Dota.";
        } finally {
            String finalNotice = notice;
            Minecraft.getInstance().execute(() -> {
                if (generation != run) return;
                active = false;
                stopProcesses();
                VIDEO_AUDIO.stop();
                clearLatestFrameIfCurrent(run);
                if (finalNotice != null && Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.displayClientMessage(Component.literal(finalNotice), true);
            });
        }
    }

    private static boolean playClip(int run, BundledVideos.Clip clip) throws IOException, InterruptedException {
        long frameDeadline = System.nanoTime();
        byte[] frame = acquireFrame();
        try (ZipInputStream archive = BundledVideos.openFrames(clip)) {
            for (int frameIndex = 0; frameIndex < clip.frameCount(); frameIndex++) {
                if (!isCurrent(run)) return false;
                if (!BundledVideos.readNextFrame(archive, frame)) return false;

                if (frameIndex > 0) {
                    long frameInterval = Math.round(1_000_000_000.0 / clip.fps() / DiAftermath.playbackSpeed());
                    frameDeadline += frameInterval;
                    sleepUntilFrame(run, frameDeadline);
                    if (!isCurrent(run)) return false;
                }

                boolean published = publishFrame(run, frame);
                frame = null;
                if (!published) return false;
                if (frameIndex == 0) {
                    startAudioOnClientThread(run, clip);
                    frameDeadline = System.nanoTime();
                }
                if (frameIndex + 1 < clip.frameCount()) frame = acquireFrame();
            }
        } finally {
            if (frame != null) recycleFrame(frame);
        }
        return isCurrent(run);
    }

    private static boolean playLocalClip(int run, Path file) throws IOException, InterruptedException {
        Process video = null;
        Process audio = null;
        Thread audioThread = null;
        try {
            List<String> videoCommand = List.of(MediaTools.executable("ffmpeg"), "-nostdin", "-hide_banner", "-loglevel", "error",
                "-re", "-i", file.toString(), "-map", "0:v:0", "-an", "-sn", "-dn", "-vf",
                "fps=" + VIDEO_FPS + ",scale=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                    ":force_original_aspect_ratio=decrease,pad=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                    ":(ow-iw)/2:(oh-ih)/2,format=rgba",
                "-f", "rawvideo", "-pix_fmt", "rgba", "pipe:1");
            video = new ProcessBuilder(videoCommand).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!attachProcess(run, video, true)) return false;

            List<String> audioCommand = List.of(MediaTools.executable("ffmpeg"), "-nostdin", "-hide_banner", "-loglevel", "error",
                "-re", "-i", file.toString(), "-map", "0:a:0?", "-vn", "-sn", "-dn", "-ac", "2", "-ar", "44100",
                "-c:a", "pcm_s16le", "-f", "s16le", "pipe:1");
            try {
                audio = new ProcessBuilder(audioCommand).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                if (attachProcess(run, audio, false)) {
                    Process audioForThread = audio;
                    audioThread = new Thread(() -> streamAudio(run, audioForThread), "DFcraft-dota-local-audio");
                    audioThread.setDaemon(true);
                    audioThread.start();
                } else {
                    audio = null;
                }
            } catch (IOException ignored) { }

            InputStream frames = video.getInputStream();
            while (isCurrent(run)) {
                byte[] frame = readFrame(frames);
                if (frame == null) break;
                boolean handedOff = false;
                boolean published;
                try {
                    long delay = DiAftermath.frameDelayMillis();
                    if (delay > 0) Thread.sleep(delay);
                    published = publishFrame(run, frame);
                    handedOff = true;
                } finally {
                    if (!handedOff) recycleFrame(frame);
                }
                if (!published) return false;
            }
            if (!isCurrent(run)) return false;

            int exitCode = waitForProcess(video, 3);
            if (audio != null && audioThread != null) {
                audioThread.join(2_000L);
                if (audioThread.isAlive()) {
                    audio.destroyForcibly();
                    SourceDataLine line = audioLine;
                    if (line != null) closeLine(line);
                    audioThread.join(500L);
                }
            }
            return exitCode == 0;
        } finally {
            closeProcess(video);
            closeProcess(audio);
            clearProcessReference(video, true);
            clearProcessReference(audio, false);
            if (audioThread != null && audioThread != Thread.currentThread()) audioThread.join(250L);
        }
    }

    private static byte[] readFrame(InputStream input) throws IOException {
        byte[] frame = acquireFrame();
        int offset = 0;
        try {
            while (offset < frame.length) {
                int count = input.read(frame, offset, frame.length - offset);
                if (count < 0) {
                    recycleFrame(frame);
                    return null;
                }
                offset += count;
            }
            return frame;
        } catch (IOException exception) {
            recycleFrame(frame);
            throw exception;
        }
    }

    private static boolean attachProcess(int run, Process process, boolean video) {
        synchronized (PROCESS_LOCK) {
            if (!isCurrent(run)) {
                closeProcess(process);
                return false;
            }
            if (video) videoProcess = process;
            else audioProcess = process;
            return true;
        }
    }

    private static int waitForProcess(Process process, int seconds) throws InterruptedException {
        if (process.waitFor(seconds, TimeUnit.SECONDS)) return process.exitValue();
        process.destroyForcibly();
        process.waitFor(1, TimeUnit.SECONDS);
        return -1;
    }

    private static void streamAudio(int run, Process process) {
        SourceDataLine line = null;
        try {
            AudioFormat format = new AudioFormat(44_100, 16, 2, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            line = (SourceDataLine)AudioSystem.getLine(info);
            line.open(format, 44_100 * 2 * 2 / 5);
            synchronized (PROCESS_LOCK) {
                if (!isCurrent(run) || process != audioProcess) {
                    closeLine(line);
                    return;
                }
                audioLine = line;
            }
            line.start();
            byte[] buffer = new byte[16_384];
            byte[] stretchedBuffer = new byte[buffer.length * 2];
            try (InputStream input = process.getInputStream()) {
                int pending = 0;
                int count;
                while (isCurrent(run) && (count = input.read(buffer, pending, buffer.length - pending)) >= 0) {
                    int total = pending + count;
                    int aligned = total - total % 4;
                    boolean slow = DiAftermath.active();
                    byte[] output = slow ? stretchedBuffer : buffer;
                    int outputLength = slow ? DiAftermath.transformPcm16Stereo(buffer, aligned, stretchedBuffer) : aligned;
                    int offset = 0;
                    while (offset < outputLength && isCurrent(run)) {
                        int written = line.write(output, offset, outputLength - offset);
                        if (written <= 0) break;
                        offset += written;
                    }
                    pending = total - aligned;
                    if (pending > 0) System.arraycopy(buffer, aligned, buffer, 0, pending);
                }
            }
            if (isCurrent(run)) line.drain();
        } catch (Exception ignored) {
            process.destroyForcibly();
        } finally {
            if (line != null) closeLine(line);
            synchronized (PROCESS_LOCK) {
                if (audioLine == line) audioLine = null;
            }
        }
    }

    private static void stopProcesses() {
        synchronized (PROCESS_LOCK) {
            Process video = videoProcess;
            Process audio = audioProcess;
            SourceDataLine line = audioLine;
            videoProcess = null;
            audioProcess = null;
            audioLine = null;
            closeProcess(video);
            closeProcess(audio);
            if (line != null) closeLine(line);
        }
    }

    private static void closeProcess(Process process) {
        if (process == null) return;
        if (process.isAlive()) process.destroyForcibly();
        try { process.getInputStream().close(); } catch (IOException ignored) { }
        try { process.getErrorStream().close(); } catch (IOException ignored) { }
        try { process.getOutputStream().close(); } catch (IOException ignored) { }
    }

    private static void clearProcessReference(Process process, boolean video) {
        synchronized (PROCESS_LOCK) {
            if (video && videoProcess == process) videoProcess = null;
            if (!video && audioProcess == process) audioProcess = null;
        }
    }

    private static void closeLine(SourceDataLine line) {
        try { line.stop(); } catch (Exception ignored) { }
        try { line.flush(); } catch (Exception ignored) { }
        try { line.close(); } catch (Exception ignored) { }
    }

    private static void startAudioOnClientThread(int run, BundledVideos.Clip clip) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        Minecraft.getInstance().execute(() -> {
            try {
                if (isCurrent(run)) VIDEO_AUDIO.start(clip);
            } finally {
                latch.countDown();
            }
        });
        latch.await(5, TimeUnit.SECONDS);
    }

    private static void sleepUntilFrame(int run, long deadline) throws InterruptedException {
        while (isCurrent(run)) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) return;
            TimeUnit.NANOSECONDS.sleep(Math.min(remaining, 50_000_000L));
        }
    }

    private static byte[] acquireFrame() {
        synchronized (FRAME_LOCK) {
            byte[] frame = FRAME_POOL.pollFirst();
            return frame == null ? new byte[FRAME_BYTES] : frame;
        }
    }

    private static boolean publishFrame(int run, byte[] frame) {
        synchronized (FRAME_LOCK) {
            if (!isCurrent(run)) {
                recycleFrameLocked(frame);
                return false;
            }
            byte[] previous = latestFrame;
            latestFrame = frame;
            if (previous != null && previous != frame) recycleFrameLocked(previous);
            FRAME_SEQUENCE.incrementAndGet();
            return true;
        }
    }

    private static void recycleFrame(byte[] frame) {
        synchronized (FRAME_LOCK) { recycleFrameLocked(frame); }
    }

    private static void recycleFrameLocked(byte[] frame) {
        if (frame != null && frame != latestFrame && FRAME_POOL.size() < 3) FRAME_POOL.addLast(frame);
    }

    private static void clearLatestFrame() {
        synchronized (FRAME_LOCK) {
            byte[] previous = latestFrame;
            latestFrame = null;
            recycleFrameLocked(previous);
        }
    }

    private static void clearLatestFrameIfCurrent(int run) {
        synchronized (FRAME_LOCK) {
            if (generation != run) return;
            byte[] previous = latestFrame;
            latestFrame = null;
            recycleFrameLocked(previous);
        }
    }

    private static boolean isCurrent(int run) { return active && generation == run; }

    public static void stop() {
        active = false;
        generation++;
        clearLatestFrame();
        stopProcesses();
        Minecraft.getInstance().execute(VIDEO_AUDIO::stop);
    }

    public static void render(GuiGraphics graphics) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        updateTexture(mc);
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        graphics.fill(0, 0, width, height, 0xff000000);
        if (texture != null && latestFrame != null) {
            float scale = Math.min(width / (float)FRAME_WIDTH, height / (float)FRAME_HEIGHT);
            int videoWidth = Math.max(1, Math.round(FRAME_WIDTH * scale));
            int videoHeight = Math.max(1, Math.round(FRAME_HEIGHT * scale));
            int x = (width - videoWidth) / 2;
            int y = (height - videoHeight) / 2;
            graphics.blit(TEXTURE_ID, x, y, 0, 0, videoWidth, videoHeight, FRAME_WIDTH, FRAME_HEIGHT);
        } else {
            graphics.drawCenteredString(mc.font, "Загрузка повтора Dota…", width / 2, height / 2 - 4, 0xffeeeeee);
        }
    }

    private static void updateTexture(Minecraft mc) {
        synchronized (FRAME_LOCK) {
            byte[] frame = latestFrame;
            long sequence = FRAME_SEQUENCE.get();
            if (frame == null || sequence == uploadedSequence) return;
            if (texture == null) {
                textureImage = new NativeImage(NativeImage.Format.RGBA, FRAME_WIDTH, FRAME_HEIGHT, false);
                texture = new DynamicTexture(textureImage);
                mc.getTextureManager().register(TEXTURE_ID, texture);
            }
            copyRgbaFrame(frame, textureImage);
            texture.upload();
            uploadedSequence = sequence;
        }
    }

    private static void copyRgbaFrame(byte[] frame, NativeImage image) {
        int offset = 0;
        for (int y = 0; y < FRAME_HEIGHT; y++) {
            for (int x = 0; x < FRAME_WIDTH; x++) {
                int red = frame[offset++] & 0xff;
                int green = frame[offset++] & 0xff;
                int blue = frame[offset++] & 0xff;
                int alpha = frame[offset++] & 0xff;
                image.setPixelRGBA(x, y, alpha << 24 | blue << 16 | green << 8 | red);
            }
        }
    }

    private static void showNotice(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        VIDEO_AUDIO.tick();
        if (!active) return;
        if (mc.player == null || mc.level == null) {
            stop();
            return;
        }
        boolean hasPhone = mc.player.getInventory().items.stream().anyMatch(stack -> stack.is(DFcraft.PHONE.get())) ||
            mc.player.getOffhandItem().is(DFcraft.PHONE.get());
        if (!hasPhone) stop();
    }
}
