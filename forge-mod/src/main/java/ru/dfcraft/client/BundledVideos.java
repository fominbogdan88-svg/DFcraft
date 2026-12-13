package ru.dfcraft.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Installs videos packaged inside the mod into the client folders used by FFmpeg. */
final class BundledVideos {
    static final List<String> CLIP_IDS = List.of(
        "tiktok_video_7564137395197627659",
        "tiktok_video_7556591345406627105"
    );
    private static final String RESOURCE_PREFIX = "/assets/dfcraft/videos/";

    private BundledVideos() { }

    /** Adds missing built-in clips to a video folder while preserving user files and edits. */
    static void installAll(Path folder) throws IOException {
        Files.createDirectories(folder);
        for (String clipId : CLIP_IDS) installIfMissing(folder, clipId);
    }

    /** Supplies one built-in YouTube video only when the user has not added any video yet. */
    static void installYouTubeDefault(Path folder) throws IOException {
        Files.createDirectories(folder);
        try (Stream<Path> files = Files.walk(folder)) {
            boolean hasExistingVideo = files.anyMatch(VideoFeed::isVideoFile);
            if (hasExistingVideo) return;
        }
        installIfMissing(folder, CLIP_IDS.get(0));
    }

    private static void installIfMissing(Path folder, String clipId) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            boolean alreadyInstalled = files.filter(VideoFeed::isVideoFile)
                .map(path -> path.getFileName().toString().toLowerCase(Locale.ROOT))
                .anyMatch(name -> name.startsWith(clipId));
            if (alreadyInstalled) return;
        }
        String resourcePath = RESOURCE_PREFIX + clipId + ".mp4";
        try (InputStream input = BundledVideos.class.getResourceAsStream(resourcePath)) {
            if (input == null) throw new IOException("Missing bundled video resource: " + resourcePath);
            Files.copy(input, folder.resolve(clipId + ".mp4"));
        }
    }

}
