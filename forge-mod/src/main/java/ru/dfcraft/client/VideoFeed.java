package ru.dfcraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import ru.dfcraft.DFcraft;
import ru.dfcraft.PhoneNetwork;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;

/** Client-side TikTok and YouTube player for embedded clips and optional local files. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class VideoFeed {
    private static final int FRAME_WIDTH = BundledVideos.FRAME_WIDTH;
    private static final int FRAME_HEIGHT = BundledVideos.FRAME_HEIGHT;
    private static final int FRAME_BYTES = FRAME_WIDTH * FRAME_HEIGHT * 4;
    private static final int VIDEO_FPS = 20;
    private static final int FEED_WIDTH = 320;
    private static final int HEADER_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 24;
    private static final int MIN_REWARD_DURATION_MS = 250;
    private static final long MAX_REWARD_DURATION_MS = Duration.ofHours(24).toMillis();
    private static final int MAX_FFMPEG_PROBE_OUTPUT_BYTES = 64 * 1024;
    private static final Pattern FFMPEG_DURATION = Pattern.compile("(?m)^\\s*Duration:\\s*(\\d+):(\\d{2}):(\\d{2}(?:\\.\\d+)?)");
    private static final Pattern FFMPEG_VIDEO_STREAM = Pattern.compile("(?i)\\bVideo:");
    private static final Pattern FFMPEG_AUDIO_STREAM = Pattern.compile("(?i)\\bAudio:");
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("3g2", "3gp", "amv", "asf", "avi", "divx", "dv",
        "f4v", "flv", "gif", "ivf", "m1v", "m2ts", "m2v", "m4v", "mjpeg", "mkv", "mov", "mp4",
        "mpe", "mpeg", "mpg", "mts", "mxf", "nut", "ogv", "qt", "rm", "rmvb", "roq", "ts", "vob",
        "webm", "wmv", "y4m", "yuv");
    private static final ResourceLocation NAZAR_ARENA = ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "nazar_arena");
    private static final ResourceLocation GREY_PIT = ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "grey_pit");
    private static final ResourceLocation LEGACY_GREY_WORLD = ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "grey_world");
    public static final KeyMapping CLOSE_KEY = new KeyMapping("key.dfcraft.video_close", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_V, "key.categories.dfcraft");
    public static final KeyMapping SKIP_KEY = new KeyMapping("key.dfcraft.video_skip", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_B, "key.categories.dfcraft");
    private enum FeedMode { TIKTOK, YOUTUBE }

    /** A mod-bundled clip works without external tools; local files use FFmpeg only when available. */
    private record VideoSource(BundledVideos.Clip bundled, Path localFile) {
        static VideoSource embedded(BundledVideos.Clip clip) { return new VideoSource(clip, null); }
        static VideoSource local(Path path) { return new VideoSource(null, path); }
        boolean isBundled() { return bundled != null; }
        String title() {
            return isBundled() ? bundled.id().replace("tiktok_video_", "Видео ") : localFile.getFileName().toString();
        }
    }

    private static final Player TIKTOK = new Player(FeedMode.TIKTOK);
    private static final Player YOUTUBE = new Player(FeedMode.YOUTUBE);
    private static volatile Player focusedPlayer = TIKTOK;
    private static volatile Player lastAttempt = TIKTOK;

    private VideoFeed() { }

    public static boolean isActive() { return TIKTOK.active || YOUTUBE.active; }
    public static String lastError() { return lastAttempt.lastError; }
    public static boolean start() {
        focusedPlayer = TIKTOK;
        lastAttempt = TIKTOK;
        return TIKTOK.start();
    }
    public static boolean startYouTube() {
        focusedPlayer = YOUTUBE;
        lastAttempt = YOUTUBE;
        return YOUTUBE.start();
    }
    public static void skip() { inputTarget().skip(); }
    public static void close() { inputTarget().close(); }
    public static void closeAllForAftermath() {
        TIKTOK.close();
        YOUTUBE.close();
    }
    private static Player inputTarget() {
        if (focusedPlayer.active) return focusedPlayer;
        if (TIKTOK.active) return TIKTOK;
        if (YOUTUBE.active) return YOUTUBE;
        return focusedPlayer;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        boolean closePressed = CLOSE_KEY.consumeClick();
        boolean skipPressed = SKIP_KEY.consumeClick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) {
            Player target = inputTarget();
            if (closePressed) target.close();
            else if (skipPressed) target.skip();
        }
        TIKTOK.tickLifecycle();
        YOUTUBE.tickLifecycle();
    }

    public static void render(GuiGraphics graphics) {
        TIKTOK.render(graphics);
        YOUTUBE.render(graphics);
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Pre event) {
        TIKTOK.mouse(event);
        YOUTUBE.mouse(event);
    }

    static boolean isVideoFile(Path path) {
        if (!Files.isRegularFile(path)) return false;
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int extensionStart = name.lastIndexOf('.');
        return !name.startsWith(".") && extensionStart >= 0 &&
            VIDEO_EXTENSIONS.contains(name.substring(extensionStart + 1));
    }

    private static final class Player {

        private Player(FeedMode mode) {
            this.mode = mode;
            this.textureId = ResourceLocation.fromNamespaceAndPath(DFcraft.ID,
                mode == FeedMode.TIKTOK ? "video_feed" : "youtube_video_feed");
        }

        private final AtomicLong FRAME_SEQUENCE = new AtomicLong();
        private final AtomicLong CLIP_SEQUENCE = new AtomicLong();
        private final Object FRAME_LOCK = new Object();
        private final ArrayDeque<byte[]> FRAME_POOL = new ArrayDeque<>(3);
        private final Object PROCESS_LOCK = new Object();

        private volatile boolean active;
        private volatile boolean ffprobeAvailable;
        private volatile boolean skipRequested;
        private volatile int generation;
        private volatile String lastError = "";
        private volatile String status = "";
        private volatile String audioNotice = "";
        private volatile String currentTitle = "";
        private volatile int currentIndex;
        private volatile int totalVideos;
        private volatile int initialViews;
        private volatile int completedCount;
        private volatile long currentStartedAt;
        private volatile long currentDurationMs;
        private final VideoAudioPlayer videoAudio = VideoAudioPlayer.create();
        private volatile byte[] latestFrame;
        private volatile Process probeProcess;
        private volatile Process videoProcess;
        private volatile Process audioProcess;
        private volatile SourceDataLine audioLine;

        private DynamicTexture texture;
        private NativeImage textureImage;
        private long uploadedSequence = -1;
        private int overlayX, overlayY, overlayWidth, overlayHeight;
        private int closeX, closeY, skipX, skipY;

        private record ProbeInfo(long durationMs, boolean hasAudio) { }
        private enum ClipResult { COMPLETED, SKIPPED, FAILED, STOPPED }

        private final FeedMode mode;
        private final ResourceLocation textureId;

        private boolean start() {
            if (active) return true;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) {
                lastError = "Видео можно открыть только в игровом мире.";
                return false;
            }

            String folderName = mode == FeedMode.TIKTOK ? "videos" : "youtube";
            Path folder = mc.gameDirectory.toPath().resolve("config").resolve("dfcraft").resolve(folderName);
            List<Path> localVideos;
            try {
                Files.createDirectories(folder);
                localVideos = findVideos(folder);
            } catch (IOException exception) {
                // Built-in clips do not depend on the game config folder being writable.
                localVideos = List.of();
            }

            boolean canPlayLocal = !localVideos.isEmpty() && MediaTools.commandAvailable("ffmpeg");
            ffprobeAvailable = canPlayLocal && MediaTools.commandAvailable("ffprobe");
            List<VideoSource> videos = new ArrayList<>();
            List<BundledVideos.Clip> bundled = BundledVideos.all();
            if (mode == FeedMode.YOUTUBE) {
                if (canPlayLocal) videos.add(VideoSource.local(localVideos.get(0)));
                if (!bundled.isEmpty()) videos.add(VideoSource.embedded(bundled.get(0)));
            } else {
                if (canPlayLocal) localVideos.forEach(path -> videos.add(VideoSource.local(path)));
                bundled.forEach(clip -> videos.add(VideoSource.embedded(clip)));
            }
            if (videos.isEmpty()) {
                lastError = "В ресурсах мода не найдены встроенные видео.";
                return false;
            }
            if (mode == FeedMode.TIKTOK && PhoneClientState.get().views() >= 40) {
                lastError = "Лента больше не радует. Проверьте сообщения OCTOPUS.";
                return false;
            }

            generation++;
            int run = generation;
            active = true;
            skipRequested = false;
            lastError = "";
            status = "Запуск видео…";
            audioNotice = "";
            currentTitle = "";
            currentIndex = 0;
            totalVideos = videos.size();
            initialViews = Math.max(0, PhoneClientState.get().views());
            completedCount = 0;
            currentStartedAt = 0;
            currentDurationMs = 0;
            clearLatestFrame();

            // The media stays on this client; the server tracks time and rewards only.
            PhoneNetwork.send(mode == FeedMode.TIKTOK ? "tiktok" : "youtube", "");
            List<VideoSource> playlist = List.copyOf(videos);
            Thread worker = new Thread(() -> playPlaylist(run, playlist),
                mode == FeedMode.TIKTOK ? "DFcraft-tiktok-video" : "DFcraft-youtube-video");
            worker.setDaemon(true);
            worker.start();
            return true;
        }

        /** Skip the current TikTok clip; YouTube has one selected clip, so its skip button closes the player. */
        public void skip() {
            if (!active) return;
            if (mode == FeedMode.YOUTUBE) { close(); return; }
            skipRequested = true;
            CLIP_SEQUENCE.incrementAndGet();
            status = "Пропуск…";
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null)
                PhoneNetwork.send(mode == FeedMode.TIKTOK ? "tiktok_video_abort" : "youtube_video_abort", "");
            stopCurrentProcesses();
            stopCurrentAudio();
        }

        /** Close the overlay and tell the server to discard any unfinished clip. */
        public void close() {
            if (!active) return;
            active = false;
            generation++;
            CLIP_SEQUENCE.incrementAndGet();
            skipRequested = false;
            status = "";
            audioNotice = "";
            currentTitle = "";
            clearLatestFrame();
            stopCurrentProcesses();
            stopCurrentAudio();
            if (Minecraft.getInstance().player != null && Minecraft.getInstance().level != null)
                PhoneNetwork.send(mode == FeedMode.TIKTOK ? "tiktok_video_stop" : "youtube_video_stop", "");
        }

        private List<Path> findVideos(Path folder) throws IOException {
            try (Stream<Path> paths = Files.walk(folder)) {
                return paths.filter(VideoFeed::isVideoFile)
                    .sorted(Comparator.comparing(path -> path.toString().toLowerCase(Locale.ROOT)))
                    .toList();
            }
        }

        private boolean isCurrent(int run) {
            return active && generation == run;
        }

        private boolean isCurrentClip(int run, long clip) {
            return isCurrent(run) && CLIP_SEQUENCE.get() == clip;
        }

        private String videoAction(String tikTokAction, String youtubeAction) {
            return mode == FeedMode.TIKTOK ? tikTokAction : youtubeAction;
        }

        private void playPlaylist(int run, List<VideoSource> videos) {
            int index = 0;
            int failedInARow = 0;
            String terminalMessage = "";
            try {
                while (isCurrent(run) && (mode == FeedMode.TIKTOK ? initialViews + completedCount < 40 : completedCount == 0)) {
                    index = Math.floorMod(index, videos.size());
                    currentIndex = index;
                    VideoSource source = videos.get(index);
                    currentTitle = source.title();
                    currentStartedAt = 0;
                    long clipDuration;
                    clearLatestFrame();
                    audioNotice = "";
                    skipRequested = false;

                    ClipResult result;
                    if (source.isBundled()) {
                        BundledVideos.Clip clip = source.bundled();
                        clipDuration = clip.durationMs();
                        currentDurationMs = clipDuration;
                        status = "Загрузка встроенного видео…";
                        result = playBundledClip(run, clip);
                    } else {
                        stopCurrentAudio();
                        status = "Проверка локального видео…";
                        ProbeInfo probe = probe(run, source.localFile());
                        if (!isCurrent(run)) break;
                        if (skipRequested) {
                            index = (index + 1) % videos.size();
                            continue;
                        }
                        if (probe == null) {
                            failedInARow++;
                            status = "Не удалось открыть · следующий ролик";
                            if (failedInARow >= videos.size()) {
                                terminalMessage = "Не удалось открыть ни один локальный ролик. Проверьте файлы и FFmpeg.";
                                break;
                            }
                            index = (index + 1) % videos.size();
                            continue;
                        }
                        clipDuration = probe.durationMs();
                        currentDurationMs = clipDuration;
                        status = probe.hasAudio() ? "Загрузка видео и звука…" : "Загрузка видео…";
                        result = playClip(run, source.localFile(), probe);
                    }

                    long clipToken = CLIP_SEQUENCE.get();
                    if (result == ClipResult.STOPPED) break;
                    if (result == ClipResult.SKIPPED) {
                        sendAction(run, videoAction("tiktok_video_abort", "youtube_video_abort"), "");
                        if (mode == FeedMode.YOUTUBE) break;
                        failedInARow = 0;
                        index = (index + 1) % videos.size();
                        continue;
                    }
                    if (result == ClipResult.FAILED) {
                        stopAudioForClip(run, clipToken);
                        sendAction(run, videoAction("tiktok_video_abort", "youtube_video_abort"), "");
                        failedInARow++;
                        status = "Ошибка чтения/декодирования · следующий ролик";
                        if (failedInARow >= videos.size()) {
                            terminalMessage = "Не удалось воспроизвести видео. Проверьте локальные файлы и их FFmpeg-кодеки.";
                            break;
                        }
                        index = (index + 1) % videos.size();
                        continue;
                    }

                    long rewardDuration = Math.max(MIN_REWARD_DURATION_MS, clipDuration);
                    if (!waitUntilComplete(run, rewardDuration)) {
                        if (!isCurrent(run)) break;
                        if (skipRequested) {
                            sendAction(run, videoAction("tiktok_video_abort", "youtube_video_abort"), "");
                            if (mode == FeedMode.YOUTUBE) break;
                            failedInARow = 0;
                            index = (index + 1) % videos.size();
                            continue;
                        }
                        break;
                    }
                    if (!isCurrent(run) || skipRequested) break;

                    stopAudioForClip(run, clipToken);
                    sendAction(run, videoAction("tiktok_video_complete", "youtube_video_complete"), "");
                    completedCount++;
                    if (mode == FeedMode.YOUTUBE) {
                        status = "Видео завершено.";
                        break;
                    }
                    failedInARow = 0;
                    if (initialViews + completedCount >= 40) {
                        status = "Лимит просмотров достигнут.";
                        break;
                    }
                    index = (index + 1) % videos.size();
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (Exception exception) {
                terminalMessage = "Ошибка видеоленты. Проверьте локальные видео и FFmpeg; встроенные клипы доступны без них.";
            } finally {
                stopCurrentProcesses();
                stopCurrentAudio();
                if (generation == run) {
                    if (!terminalMessage.isBlank()) scheduleClose(run, terminalMessage);
                    else if (mode == FeedMode.YOUTUBE || initialViews + completedCount >= 40) scheduleClose(run, "");
                }
            }
        }

        private ClipResult playBundledClip(int run, BundledVideos.Clip clip) throws IOException, InterruptedException {
            stopCurrentProcesses();
            long clipToken = CLIP_SEQUENCE.incrementAndGet();
            long frameDeadline = System.nanoTime();
            byte[] frame = acquireFrame();
            int decodedFrames = 0;
            try (ZipInputStream archive = BundledVideos.openFrames(clip)) {
                while (decodedFrames < clip.frameCount()) {
                    if (!isCurrentClip(run, clipToken) || skipRequested)
                        return skipRequested ? ClipResult.SKIPPED : ClipResult.STOPPED;
                    if (!BundledVideos.readNextFrame(archive, frame)) return ClipResult.FAILED;

                    if (decodedFrames > 0) {
                        long frameInterval = Math.round(1_000_000_000.0 / clip.fps() / DiAftermath.playbackSpeed());
                        frameDeadline += frameInterval;
                        sleepUntilFrame(run, clipToken, frameDeadline);
                        if (!isCurrentClip(run, clipToken) || skipRequested)
                            return skipRequested ? ClipResult.SKIPPED : ClipResult.STOPPED;
                    }

                    boolean published = publishFrame(run, frame);
                    frame = null;
                    if (!published) return ClipResult.STOPPED;
                    if (decodedFrames == 0) {
                        if (!startAudioOnClientThread(run, clipToken, clip)) audioNotice = "Звук недоступен";
                        currentStartedAt = System.currentTimeMillis();
                        currentDurationMs = clip.durationMs();
                        status = "Сейчас играет";
                        frameDeadline = System.nanoTime();
                        sendAction(run, videoAction("tiktok_video_begin", "youtube_video_begin"),
                            Long.toString(Math.max(MIN_REWARD_DURATION_MS, clip.durationMs())));
                    }
                    decodedFrames++;
                    if (decodedFrames < clip.frameCount()) frame = acquireFrame();
                }
            } finally {
                if (frame != null) recycleFrame(frame);
            }
            if (!isCurrent(run)) return ClipResult.STOPPED;
            return skipRequested ? ClipResult.SKIPPED : ClipResult.COMPLETED;
        }

        private byte[] acquireFrame() {
            synchronized (FRAME_LOCK) {
                byte[] frame = FRAME_POOL.pollFirst();
                return frame == null ? new byte[FRAME_BYTES] : frame;
            }
        }

        private void sleepUntilFrame(int run, long clipToken, long deadline) throws InterruptedException {
            while (isCurrentClip(run, clipToken) && !skipRequested) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) return;
                TimeUnit.NANOSECONDS.sleep(Math.min(remaining, 50_000_000L));
            }
        }

        private boolean startAudioOnClientThread(int run, long clipToken, BundledVideos.Clip clip)
            throws InterruptedException {
            CountDownLatch latch = new CountDownLatch(1);
            boolean[] started = { false };
            Minecraft.getInstance().execute(() -> {
                try {
                    if (isCurrentClip(run, clipToken) && !skipRequested) started[0] = videoAudio.start(clip);
                } finally {
                    latch.countDown();
                }
            });
            return latch.await(5, TimeUnit.SECONDS) && started[0];
        }

        private void stopAudioForClip(int run, long clipToken) {
            Minecraft.getInstance().execute(() -> {
                if (generation == run && CLIP_SEQUENCE.get() == clipToken) videoAudio.stop();
            });
        }

        private void stopCurrentAudio() {
            Minecraft.getInstance().execute(videoAudio::stop);
        }

        private boolean waitUntilComplete(int run, long durationMs) throws InterruptedException {
            long deadline = currentStartedAt + durationMs;
            while (isCurrent(run) && !skipRequested) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) return true;
                Thread.sleep(Math.min(50L, remaining));
            }
            return false;
        }

        private ProbeInfo probe(int run, Path file) throws IOException, InterruptedException {
            if (!isCurrent(run) || skipRequested) return null;
            if (ffprobeAvailable) {
                try {
                    ProbeInfo info = probeWithFfprobe(run, file);
                    if (info != null || !isCurrent(run) || skipRequested) return info;
                } catch (IOException exception) {
                    ffprobeAvailable = false;
                }
            }
            return probeWithFfmpeg(run, file);
        }

        private ProbeInfo probeWithFfprobe(int run, Path file) throws IOException, InterruptedException {
            Process process = new ProcessBuilder(MediaTools.executable("ffprobe"), "-v", "error",
                "-show_entries", "format=duration:stream=codec_type,duration",
                "-of", "default=noprint_wrappers=0:nokey=0", file.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
            synchronized (PROCESS_LOCK) {
                if (!isCurrent(run) || skipRequested) {
                    process.destroyForcibly();
                    return null;
                }
                probeProcess = process;
            }
            try {
                if (!process.waitFor(20, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    return null;
                }
                byte[] output = process.getInputStream().readNBytes(16_384);
                if (process.exitValue() != 0) return null;

                String section = "";
                boolean currentVideo = false;
                boolean hasVideo = false;
                boolean hasAudio = false;
                long currentStreamDurationMs = 0;
                long videoDurationMs = 0;
                long formatDurationMs = 0;
                for (String line : new String(output, StandardCharsets.UTF_8).split("\\R")) {
                    if (line.equals("[STREAM]")) {
                        section = "stream";
                        currentVideo = false;
                        currentStreamDurationMs = 0;
                        continue;
                    }
                    if (line.equals("[/STREAM]")) { section = ""; currentVideo = false; continue; }
                    if (line.equals("[FORMAT]")) { section = "format"; continue; }
                    if (line.equals("[/FORMAT]")) { section = ""; continue; }
                    if (line.equals("codec_type=video")) {
                        currentVideo = true;
                        hasVideo = true;
                        if (videoDurationMs == 0) videoDurationMs = currentStreamDurationMs;
                    } else if (line.equals("codec_type=audio")) hasAudio = true;
                    else if (line.startsWith("duration=")) {
                        try {
                            double seconds = Double.parseDouble(line.substring("duration=".length()));
                            if (Double.isFinite(seconds) && seconds > 0) {
                                long duration = Math.round(seconds * 1000.0);
                                if (section.equals("stream")) {
                                    currentStreamDurationMs = duration;
                                    if (currentVideo && videoDurationMs == 0) videoDurationMs = duration;
                                } else if (section.equals("format") && formatDurationMs == 0) {
                                    formatDurationMs = duration;
                                }
                            }
                        } catch (NumberFormatException ignored) { }
                    }
                }
                long durationMs = videoDurationMs > 0 ? videoDurationMs : formatDurationMs;
                if (!hasVideo || durationMs < 1 || durationMs > MAX_REWARD_DURATION_MS) return null;
                return new ProbeInfo(durationMs, hasAudio);
            } finally {
                clearProbeReference(process);
                closeProcess(process);
            }
        }

        /** ffmpeg prints container duration and stream types when probed without an output target. */
        private ProbeInfo probeWithFfmpeg(int run, Path file) throws IOException, InterruptedException {
            Process process = new ProcessBuilder(MediaTools.executable("ffmpeg"), "-nostdin", "-hide_banner",
                "-i", file.toString())
                .redirectErrorStream(true)
                .start();
            synchronized (PROCESS_LOCK) {
                if (!isCurrent(run) || skipRequested) {
                    process.destroyForcibly();
                    return null;
                }
                probeProcess = process;
            }

            ByteArrayOutputStream captured = new ByteArrayOutputStream();
            Thread outputReader = new Thread(() -> {
                byte[] buffer = new byte[4096];
                try (InputStream stream = process.getInputStream()) {
                    int count;
                    while ((count = stream.read(buffer)) >= 0) {
                        int remaining = MAX_FFMPEG_PROBE_OUTPUT_BYTES - captured.size();
                        if (remaining > 0) captured.write(buffer, 0, Math.min(count, remaining));
                    }
                } catch (IOException ignored) { }
            }, "DFcraft-video-probe-output");
            outputReader.setDaemon(true);
            try {
                outputReader.start();
                if (!process.waitFor(20, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    return null;
                }
                outputReader.join(1_000L);
                if (outputReader.isAlive() || !isCurrent(run) || skipRequested) return null;

                String output = captured.toString(StandardCharsets.UTF_8);
                Matcher duration = FFMPEG_DURATION.matcher(output);
                if (!duration.find() || !FFMPEG_VIDEO_STREAM.matcher(output).find()) return null;
                double totalSeconds;
                try {
                    totalSeconds = Double.parseDouble(duration.group(1)) * 3_600.0 +
                        Integer.parseInt(duration.group(2)) * 60.0 + Double.parseDouble(duration.group(3));
                } catch (NumberFormatException exception) {
                    return null;
                }
                if (!Double.isFinite(totalSeconds) || totalSeconds <= 0.0 ||
                    totalSeconds * 1_000.0 > MAX_REWARD_DURATION_MS) return null;
                return new ProbeInfo(Math.round(totalSeconds * 1_000.0),
                    FFMPEG_AUDIO_STREAM.matcher(output).find());
            } finally {
                clearProbeReference(process);
                closeProcess(process);
                if (outputReader.isAlive()) outputReader.join(250L);
            }
        }

        private ClipResult playClip(int run, Path file, ProbeInfo probe) throws IOException, InterruptedException {
            Process video = null;
            Process audio = null;
            Thread audioThread = null;
            long clip = CLIP_SEQUENCE.incrementAndGet();
            try {
                List<String> videoCommand = List.of(MediaTools.executable("ffmpeg"), "-nostdin", "-hide_banner", "-loglevel", "error",
                    "-re", "-i", file.toString(), "-map", "0:v:0", "-an", "-sn", "-dn", "-vf",
                    "fps=" + VIDEO_FPS + ",scale=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                        ":force_original_aspect_ratio=decrease,pad=" + FRAME_WIDTH + ":" + FRAME_HEIGHT +
                        ":(ow-iw)/2:(oh-ih)/2,format=rgba",
                    "-f", "rawvideo", "-pix_fmt", "rgba", "pipe:1");
                video = new ProcessBuilder(videoCommand)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
                if (!attachProcess(run, video, true)) return skipRequested ? ClipResult.SKIPPED : ClipResult.STOPPED;

                if (probe.hasAudio()) {
                    List<String> audioCommand = List.of(MediaTools.executable("ffmpeg"), "-nostdin", "-hide_banner", "-loglevel", "error",
                        "-re", "-i", file.toString(), "-map", "0:a:0", "-vn", "-sn", "-dn", "-ac", "2", "-ar", "44100",
                        "-c:a", "pcm_s16le", "-f", "s16le", "pipe:1");
                    try {
                        audio = new ProcessBuilder(audioCommand)
                            .redirectError(ProcessBuilder.Redirect.DISCARD)
                            .start();
                        if (attachProcess(run, audio, false)) {
                            Process audioProcessForThread = audio;
                            audioThread = new Thread(() -> streamAudio(run, clip, audioProcessForThread), "DFcraft-video-audio");
                            audioThread.setDaemon(true);
                            audioThread.start();
                        } else {
                            audio = null;
                        }
                    } catch (IOException exception) {
                        audioNotice = "Звук недоступен";
                    }
                }

                byte[] frame = readFrame(video.getInputStream());
                if (frame == null) {
                    int exitCode = waitForProcess(video, 3);
                    return isCurrent(run) && !skipRequested && exitCode == 0 ? ClipResult.FAILED :
                        skipRequested ? ClipResult.SKIPPED : ClipResult.STOPPED;
                }
                if (skipRequested) { recycleFrame(frame); return ClipResult.SKIPPED; }
                if (!isCurrent(run)) { recycleFrame(frame); return ClipResult.STOPPED; }
                if (!publishFrame(run, frame)) return ClipResult.STOPPED;
                currentStartedAt = System.currentTimeMillis();
                currentDurationMs = probe.durationMs();
                status = "Сейчас играет";
                long serverDuration = Math.max(MIN_REWARD_DURATION_MS, probe.durationMs());
                sendAction(run, videoAction("tiktok_video_begin", "youtube_video_begin"), Long.toString(serverDuration));

                while (isCurrent(run) && !skipRequested) {
                    frame = readFrame(video.getInputStream());
                    if (frame == null) break;
                    long frameDelay = DiAftermath.frameDelayMillis();
                    if (frameDelay > 0) Thread.sleep(frameDelay);
                    if (!publishFrame(run, frame)) return ClipResult.STOPPED;
                }
                if (!isCurrent(run)) return ClipResult.STOPPED;
                if (skipRequested) return ClipResult.SKIPPED;

                int exitCode = waitForProcess(video, 3);
                if (audio != null && audioThread != null) {
                    audioThread.join(2_000);
                    if (audioThread.isAlive()) {
                        audio.destroyForcibly();
                        SourceDataLine line = audioLine;
                        if (line != null) closeLine(line);
                        audioThread.join(500);
                    }
                }
                return exitCode == 0 ? ClipResult.COMPLETED : ClipResult.FAILED;
            } catch (IOException exception) {
                if (skipRequested) return ClipResult.SKIPPED;
                return isCurrent(run) ? ClipResult.FAILED : ClipResult.STOPPED;
            } finally {
                closeProcess(video);
                closeProcess(audio);
                clearProcessReference(video, true);
                clearProcessReference(audio, false);
                SourceDataLine line = audioLine;
                if (line != null && (!isCurrent(run) || skipRequested)) closeLine(line);
                if (audioThread != null && audioThread != Thread.currentThread()) audioThread.join(250);
            }
        }

        private byte[] readFrame(InputStream input) throws IOException {
            byte[] frame;
            synchronized (FRAME_LOCK) {
                frame = FRAME_POOL.pollFirst();
            }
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

        private boolean publishFrame(int run, byte[] frame) {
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

        private void recycleFrame(byte[] frame) {
            synchronized (FRAME_LOCK) { recycleFrameLocked(frame); }
        }

        private void recycleFrameLocked(byte[] frame) {
            if (frame != null && frame != latestFrame && FRAME_POOL.size() < 3) FRAME_POOL.addLast(frame);
        }

        private void clearLatestFrame() {
            synchronized (FRAME_LOCK) {
                byte[] previous = latestFrame;
                latestFrame = null;
                recycleFrameLocked(previous);
            }
        }

        private boolean attachProcess(int run, Process process, boolean video) {
            synchronized (PROCESS_LOCK) {
                if (!isCurrent(run) || skipRequested) {
                    process.destroyForcibly();
                    return false;
                }
                if (video) videoProcess = process;
                else audioProcess = process;
                return true;
            }
        }

        private int waitForProcess(Process process, int seconds) throws InterruptedException {
            if (process.waitFor(seconds, TimeUnit.SECONDS)) return process.exitValue();
            process.destroyForcibly();
            process.waitFor(1, TimeUnit.SECONDS);
            return -1;
        }

        private void streamAudio(int run, long clip, Process process) {
            SourceDataLine line = null;
            try {
                AudioFormat format = new AudioFormat(44_100, 16, 2, true, false);
                DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
                line = (SourceDataLine)AudioSystem.getLine(info);
                line.open(format, 44_100 * 2 * 2 / 5);
                synchronized (PROCESS_LOCK) {
                    if (!isCurrentClip(run, clip) || skipRequested || process != audioProcess) {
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
                    while (isCurrentClip(run, clip) && !skipRequested &&
                        (count = input.read(buffer, pending, buffer.length - pending)) >= 0) {
                        int total = pending + count;
                        int aligned = total - total % 4;
                        boolean slow = DiAftermath.active();
                        byte[] output = slow ? stretchedBuffer : buffer;
                        int outputLength = slow
                            ? DiAftermath.transformPcm16Stereo(buffer, aligned, stretchedBuffer)
                            : aligned;
                        int offset = 0;
                        while (offset < outputLength && isCurrentClip(run, clip) && !skipRequested) {
                            int written = line.write(output, offset, outputLength - offset);
                            if (written <= 0) break;
                            offset += written;
                        }
                        pending = total - aligned;
                        if (pending > 0) System.arraycopy(buffer, aligned, buffer, 0, pending);
                    }
                }
                if (isCurrentClip(run, clip) && !skipRequested) line.drain();
            } catch (Exception exception) {
                if (isCurrentClip(run, clip) && !skipRequested) audioNotice = "Звук недоступен";
                process.destroyForcibly();
            } finally {
                if (line != null) closeLine(line);
                synchronized (PROCESS_LOCK) {
                    if (audioLine == line) audioLine = null;
                }
            }
        }

        private void sendAction(int run, String action, String text) {
            Minecraft.getInstance().execute(() -> {
                if (isCurrent(run) && !skipRequested) PhoneNetwork.send(action, text);
            });
        }

        private void scheduleClose(int run, String notice) {
            Minecraft.getInstance().execute(() -> {
                if (generation != run || !active) return;
                if (!notice.isBlank() && Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.displayClientMessage(Component.literal(notice), true);
                close();
            });
        }

        private void stopCurrentProcesses() {
            synchronized (PROCESS_LOCK) {
                Process probe = probeProcess;
                Process video = videoProcess;
                Process audio = audioProcess;
                SourceDataLine line = audioLine;
                probeProcess = null;
                videoProcess = null;
                audioProcess = null;
                audioLine = null;
                closeProcess(probe);
                closeProcess(video);
                closeProcess(audio);
                if (line != null) closeLine(line);
            }
        }

        private void closeProcess(Process process) {
            if (process == null) return;
            if (process.isAlive()) process.destroyForcibly();
            try { process.getInputStream().close(); } catch (IOException ignored) { }
            try { process.getErrorStream().close(); } catch (IOException ignored) { }
            try { process.getOutputStream().close(); } catch (IOException ignored) { }
        }

        private void clearProcessReference(Process process, boolean video) {
            synchronized (PROCESS_LOCK) {
                if (video && videoProcess == process) videoProcess = null;
                if (!video && audioProcess == process) audioProcess = null;
            }
        }

        private void clearProbeReference(Process process) {
            synchronized (PROCESS_LOCK) {
                if (probeProcess == process) probeProcess = null;
            }
        }

        private void closeLine(SourceDataLine line) {
            try { line.stop(); } catch (Exception ignored) { }
            try { line.flush(); } catch (Exception ignored) { }
            try { line.close(); } catch (Exception ignored) { }
        }

        private void tickLifecycle() {
            videoAudio.tick();
            Minecraft mc = Minecraft.getInstance();
            if (!active) return;
            if (mc.player == null || mc.level == null) { close(); return; }
            ResourceLocation dimension = mc.level.dimension().location();
            if (NAZAR_ARENA.equals(dimension) || GREY_PIT.equals(dimension) || LEGACY_GREY_WORLD.equals(dimension)) {
                close();
                return;
            }
            boolean hasPhone = mc.player.getInventory().items.stream().anyMatch(stack -> stack.is(DFcraft.PHONE.get())) ||
                mc.player.getOffhandItem().is(DFcraft.PHONE.get());
            if (!hasPhone || (mode == FeedMode.TIKTOK && PhoneClientState.get().views() >= 40)) close();
        }

        public void render(GuiGraphics graphics) {
            if (!active) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;

            updateTexture(mc);
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();
            int width = Math.max(1, Math.min(FEED_WIDTH, screenWidth - 16));
            int videoWidth = Math.max(1, width - 4);
            int videoHeight = videoWidth * 9 / 16;
            int height = videoHeight + HEADER_HEIGHT + FOOTER_HEIGHT;
            int x = mode == FeedMode.YOUTUBE ? 8 : Math.max(4, screenWidth - width - 8);
            int y = mode == FeedMode.YOUTUBE ? 8 : Math.max(4, screenHeight - height - 8);
            overlayX = x;
            overlayY = y;
            overlayWidth = width;
            overlayHeight = height;

            graphics.fill(x - 2, y - 2, x + width + 2, y + height + 2, 0xff53e6df);
            graphics.fill(x, y, x + width, y + height, 0xf00b1020);
            graphics.fill(x + 1, y + 1, x + width - 1, y + HEADER_HEIGHT, 0xff17152b);

            String title = currentTitle.isBlank() ? (mode == FeedMode.TIKTOK ? "TikTok" : "YouTube") :
                fitText(mc, currentTitle, width - 82);
            graphics.drawString(mc.font, title, x + 7, y + 6, 0xfff7eaff, true);
            String count = totalVideos <= 0 ? "" : (currentIndex + 1) + "/" + totalVideos;
            int countWidth = mc.font.width(count);
            graphics.drawString(mc.font, count, x + width - 48 - countWidth, y + 6, 0xffa8e9ea, true);
            closeX = x + width - 19;
            closeY = y + 3;
            graphics.fill(closeX - 1, closeY - 1, closeX + 14, closeY + 14, 0xff59304e);
            graphics.drawCenteredString(mc.font, "×", closeX + 6, closeY + 2, 0xffffffff);

            int videoX = x + 2;
            int videoY = y + HEADER_HEIGHT;
            if (texture != null && latestFrame != null) {
                graphics.blit(textureId, videoX, videoY, 0, 0, videoWidth, videoHeight, FRAME_WIDTH, FRAME_HEIGHT);
            } else {
                graphics.fill(videoX, videoY, videoX + videoWidth, videoY + videoHeight, 0xff080b14);
                graphics.drawCenteredString(mc.font, status.isBlank() ? "Подготовка видео…" : status,
                    videoX + videoWidth / 2, videoY + videoHeight / 2 - 4, 0xffd9d3ea);
            }

            int footerY = videoY + videoHeight;
            graphics.fill(x + 1, footerY, x + width - 1, footerY + FOOTER_HEIGHT - 1, 0xff11172a);
            int progressX = x + 7;
            int progressY = footerY + 5;
            int progressWidth = width - 48;
            graphics.fill(progressX, progressY, progressX + progressWidth, progressY + 3, 0xff34364a);
            float progress = currentDurationMs <= 0 || currentStartedAt <= 0 ? 0f :
                Math.clamp((System.currentTimeMillis() - currentStartedAt) / (float)currentDurationMs, 0f, 1f);
            graphics.fill(progressX, progressY, progressX + Math.round(progressWidth * progress), progressY + 3, 0xffff559b);
            String controls = mode == FeedMode.TIKTOK ? "V закрыть · B/» следующий" : "V/× закрыть · B/» закрыть";
            String footer = audioNotice.isBlank() ? controls : audioNotice;
            graphics.drawString(mc.font, fitText(mc, footer, width - 52), x + 7, footerY + 11, 0xffced6ed, false);
            skipX = x + width - 30;
            skipY = footerY + 5;
            graphics.fill(skipX, skipY, skipX + 22, skipY + 16, 0xff254b58);
            graphics.drawCenteredString(mc.font, "»", skipX + 11, skipY + 4, 0xffffffff);
        }

        private String fitText(Minecraft mc, String text, int maxWidth) {
            if (maxWidth <= 0) return "";
            String result = text;
            while (!result.isEmpty() && mc.font.width(result) > maxWidth) {
                result = result.substring(0, result.length() - 1);
            }
            return result.equals(text) ? result : result.isEmpty() ? "" : result.substring(0, Math.max(0, result.length() - 1)) + "…";
        }

        private void updateTexture(Minecraft mc) {
            try {
                synchronized (FRAME_LOCK) {
                    byte[] frame = latestFrame;
                    long sequence = FRAME_SEQUENCE.get();
                    if (frame == null || sequence == uploadedSequence) return;
                    if (texture == null) {
                        textureImage = new NativeImage(NativeImage.Format.RGBA, FRAME_WIDTH, FRAME_HEIGHT, false);
                        texture = new DynamicTexture(textureImage);
                        mc.getTextureManager().register(textureId, texture);
                    }
                    copyRgbaFrame(frame, textureImage);
                    texture.upload();
                    uploadedSequence = sequence;
                }
            } catch (RuntimeException exception) {
                status = "Не удалось обновить текстуру видео";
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

        private void mouse(InputEvent.MouseButton.Pre event) {
            if (!active) return;
            Minecraft mc = Minecraft.getInstance();
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();
            double[] mouseX = new double[1];
            double[] mouseY = new double[1];
            GLFW.glfwGetCursorPos(mc.getWindow().getWindow(), mouseX, mouseY);
            int x = (int)(mouseX[0] * screenWidth / Math.max(1, mc.getWindow().getWidth()));
            int y = (int)(mouseY[0] * screenHeight / Math.max(1, mc.getWindow().getHeight()));
            if (x < overlayX || x > overlayX + overlayWidth || y < overlayY || y > overlayY + overlayHeight) return;
            event.setCanceled(true);
            if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT || event.getAction() != GLFW.GLFW_PRESS) return;
            if (x >= closeX && x <= closeX + 14 && y >= closeY && y <= closeY + 14) close();
            else if (x >= skipX && x <= skipX + 24 && y >= skipY && y <= skipY + 14) skip();
        }
    }
}
