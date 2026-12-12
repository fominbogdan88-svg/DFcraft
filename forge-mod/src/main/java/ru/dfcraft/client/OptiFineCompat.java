package ru.dfcraft.client;

/** Detect OptiFine without making it a compile-time dependency. */
final class OptiFineCompat {
    private OptiFineCompat() {}

    private static final boolean PRESENT = detectPresent();

    static boolean isPresent() {
        return PRESENT;
    }

    /**
     * OptiFine replaces and wraps parts of Minecraft's framebuffer pipeline.
     * Disable DFcraft's PostChain even when no OptiFine shader pack is active;
     * the bridge also avoids loading any PostChain-referencing code in this case.
     */
    static boolean shouldDisableOwnPostProcessing() {
        return isPresent();
    }

    private static boolean detectPresent() {
        String[] classes = {
            "net.optifine.Config",
            "optifine.Config",
            "net.optifine.shaders.Shaders"
        };
        ClassLoader[] classLoaders = {
            OptiFineCompat.class.getClassLoader(),
            Thread.currentThread().getContextClassLoader()
        };
        for (ClassLoader classLoader : classLoaders) {
            if (classLoader == null) continue;
            for (String className : classes) {
                try {
                    Class.forName(className, false, classLoader);
                    return true;
                } catch (ClassNotFoundException | LinkageError ignored) {
                    String resource = className.replace('.', '/') + ".class";
                    if (classLoader.getResource(resource) != null) return true;
                }
            }
        }
        return false;
    }
}
