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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/** Independent full-screen Dota replay; it does not stop TikTok, YouTube, or Spotify. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class DotaVideoPlayer {
    private static final int FRAME_WIDTH = 640;
    private static final int FRAME_HEIGHT = 360;
    private static final int FRAME_BYTES = FRAME_WIDTH * FRAME_HEIGHT * 4;
    private static final int VIDEO_FPS = 20;
    private static final ResourceLocation TEXTURE_ID = ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "dota_replay_video");
    private static final List<String> VIDEO_IDS = List.of(
        "tiktok_video_7564137395197627659",
        "tiktok_video_7556591345406627105"
    );
    private static final AtomicLong FRAME_SEQUENCE = new AtomicLong();
    private static final Object FRAME_LOCK = new Object();
    private static final Object PROCESS_LOCK = new Object();
    private static final ArrayDeque<byte[]> FRAME_POOL = new ArrayDeque<>(3);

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

    /** Start the server-selected local replay, falling back to the other listed file if it is absent. */
    public static void start(int preferredClip) {
        if (active) stop();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Path folder = mc.gameDirectory.toPath().resolve("config").resolve("dfcraft").resolve("videos");
        List<Path> clips;
        try {
            installBundledClips(folder);
            clips = findListedClips(folder);
        } catch (IOException exception) {
            showNotice("Не удалось прочитать config/dfcraft/videos.");
            return;
        }
        if (clips.isEmpty()) {
            showNotice("Не найдены видео для повтора Dota в config/dfcraft/videos.");
            return;
        }
        if (!commandAvailable()) {
            showNotice("Для повтора Dota установите FFmpeg и добавьте ffmpeg в PATH.");
            return;
        }

        Path file = clips.get(Math.floorMod(preferredClip, clips.size()));
        generation++;
        int run = generation;
        active = true;
        clearLatestFrame();
        PhoneScreen.closeForDotaVideo();
        Thread worker = new Thread(() -> play(run, file), "DFcraft-dota-replay");
        worker.setDaemon(true);
        worker.start();
    }

    private static List<Path> findListedClips(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.walk(folder)) {
            List<Path> allFiles = files.filter(Files::isRegularFile)
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .sorted(Comparator.comparing(path -> path.toString().toLowerCase(Locale.ROOT)))
                .toList();
            List<Path> matches = new ArrayList<>(VIDEO_IDS.size());
            for (String id : VIDEO_IDS) {
                allFiles.stream()
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(id))
                    .findFirst()
                    .ifPresent(matches::add);
            }
            return List.copyOf(matches);
        }
    }

    private static void installBundledClips(Path folder) throws IOException {
        Files.createDirectories(folder);
        for (String id : VIDEO_IDS) {
            boolean alreadyInstalled;
            try (Stream<Path> files = Files.walk(folder)) {
                alreadyInstalled = files.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString().toLowerCase(Locale.ROOT))
                    .anyMatch(name -> name.startsWith(id));
            }
            if (alreadyInstalled) continue;
            String resourcePath = "/assets/dfcraft/videos/" + id + ".mp4";
            try (InputStream input = DotaVideoPlayer.class.getResourceAsStream(resourcePath)) {
                if (input != null) Files.copy(input, folder.resolve(id + ".mp4"));
            }
        }
    }

    private static String ffmpeg() {
        String override = System.getProperty("dfcraft.ffmpeg");
        if (override != null && !override.isBlank()) return override;
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "ffmpeg.exe" : "ffmpeg";
    }

    private static boolean commandAvailable() {
        Process process = null;
        try {
            process = new ProcessBuilder(ffmpeg(), "-version")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
            if (!process.waitFor(4, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            if (process != null) process.destroyForcibly();
            return false;
        }
    }

    private static void play(int run, Path file) {
        String notice = null;
        try {
            if (!playClip(run, file)) notice = "Не удалось воспроизвести локальный повтор Dota.";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            notice = "Ошибка воспроизведения повтора Dota.";
        } finally {
            String finalNotice = notice;
            Minecraft.getInstance().execute(() -> {
                if (generation != run) return;
                active = false;
                clearLatestFrameIfCurrent(run);
                if (finalNotice != null && Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.displayClientMessage(Component.literal(finalNotice), true);
            });
        }
    }

    private static boolean playClip(int run, Path file) throws IOException, InterruptedException {
        Process video = null;
        Process audio = null;
        Thread audioThread = null;
        try {
            List<String> videoCommand = List.of(ffmpeg(), "-nostdin", "-hide_banner", "-loglevel", "error",
                "-re", "-i", file.toString(), "-map", "0:v:0", "-an", "-sn", "-dn", "-vf",
                "fps=" + VIDEO_FPS + ",scale=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                    ":force_original_aspect_ratio=decrease,pad=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                    ":(ow-iw)/2:(oh-ih)/2,format=rgba",
                "-f", "rawvideo", "-pix_fmt", "rgba", "pipe:1");
            video = new ProcessBuilder(videoCommand)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
            if (!attachProcess(run, video, true)) return false;

            List<String> audioCommand = List.of(ffmpeg(), "-nostdin", "-hide_banner", "-loglevel", "error",
                "-re", "-i", file.toString(), "-map", "0:a:0?", "-vn", "-sn", "-dn", "-ac", "2", "-ar", "44100",
                "-c:a", "pcm_s16le", "-f", "s16le", "pipe:1");
            try {
                audio = new ProcessBuilder(audioCommand)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
                if (attachProcess(run, audio, false)) {
                    Process audioForThread = audio;
                    audioThread = new Thread(() -> streamAudio(run, audioForThread), "DFcraft-dota-replay-audio");
                    audioThread.setDaemon(true);
                    audioThread.start();
                } else {
                    audio = null;
                }
            } catch (IOException ignored) { }

            byte[] frame;
            while (isCurrent(run) && (frame = readFrame(video.getInputStream())) != null) {
                long frameDelay = DiAftermath.frameDelayMillis();
                if (frameDelay > 0) Thread.sleep(frameDelay);
                if (!publishFrame(run, frame)) return false;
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
        byte[] frame;
        synchronized (FRAME_LOCK) { frame = FRAME_POOL.pollFirst(); }
        if (frame == null) frame = new byte[FRAME_BYTES];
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
                    int outputLength = slow
                        ? DiAftermath.transformPcm16Stereo(buffer, aligned, stretchedBuffer)
                        : aligned;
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
        } catch (Exception exception) {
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

    public static void stop() {
        if (!active && videoProcess == null && audioProcess == null && audioLine == null) return;
        active = false;
        generation++;
        clearLatestFrame();
        stopProcesses();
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
