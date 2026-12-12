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
     * DFcraft's own PostChain is therefore disabled whenever OptiFine is loaded,
     * regardless of whether an OptiFine shader pack is currently enabled.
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
