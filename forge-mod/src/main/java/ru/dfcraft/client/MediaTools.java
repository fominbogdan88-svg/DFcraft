package ru.dfcraft.client;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Resolves FFmpeg executables supplied by the client user for local video playback. */
final class MediaTools {
    private MediaTools() { }

    static String executable(String tool) {
        String explicit = nonBlank(System.getProperty("dfcraft." + tool));
        if (explicit != null) return explicit;

        String environment = nonBlank(System.getenv("DFCRAFT_" + tool.toUpperCase(Locale.ROOT)));
        if (environment != null) return environment;

        String name = executableName(tool);
        Path config = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("dfcraft");
        Path inBin = config.resolve("bin").resolve(name);
        if (Files.isRegularFile(inBin)) return inBin.toAbsolutePath().toString();
        Path besideConfig = config.resolve(name);
        if (Files.isRegularFile(besideConfig)) return besideConfig.toAbsolutePath().toString();

        String sibling = siblingOfConfiguredTool(tool, name);
        if (sibling != null) return sibling;
        return name;
    }

    static boolean commandAvailable(String tool) {
        Process process = null;
        try {
            process = new ProcessBuilder(executable(tool), "-version")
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

    static String installHint(boolean needsProbe) {
        return needsProbe
            ? "Не найдены ffmpeg и ffprobe. Положите оба файла в config/dfcraft/bin или добавьте в PATH."
            : "Не найден ffmpeg. Положите его в config/dfcraft/bin или добавьте в PATH.";
    }

    private static String siblingOfConfiguredTool(String requestedTool, String requestedName) {
        String otherTool = requestedTool.equals("ffmpeg") ? "ffprobe" : "ffmpeg";
        String other = nonBlank(System.getProperty("dfcraft." + otherTool));
        if (other == null) other = nonBlank(System.getenv("DFCRAFT_" + otherTool.toUpperCase(Locale.ROOT)));
        if (other == null) return null;
        try {
            Path otherPath = Path.of(other).toAbsolutePath();
            Path parent = otherPath.getParent();
            if (parent == null) return null;
            Path sibling = parent.resolve(requestedName);
            return Files.isRegularFile(sibling) ? sibling.toString() : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String executableName(String tool) {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
            ? tool + ".exe" : tool;
    }

    private static String nonBlank(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
