package ru.dfcraft.client;

import com.mojang.logging.LogUtils;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import ru.dfcraft.DFcraft;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client event bridge. The renderer-specific implementation is loaded only when
 * OptiFine is absent, so OptiFine never links DFcraft's PostChain code at startup.
 */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class GreyWorldEffect {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROCESSOR = "ru.dfcraft.client.GreyWorldPostProcessor";
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static volatile Class<?> processorClass;
    private static volatile boolean processorUnavailable;

    private GreyWorldEffect() { }

    @Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        @SubscribeEvent public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> invoke("reset", new Class<?>[0]));
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        if (OptiFineCompat.shouldDisableOwnPostProcessing()) return;
        invoke("tick", new Class<?>[]{TickEvent.ClientTickEvent.Post.class}, event);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (OptiFineCompat.shouldDisableOwnPostProcessing()) return;
        invoke("render", new Class<?>[]{RenderLevelStageEvent.class}, event);
    }

    private static void invoke(String name, Class<?>[] parameterTypes, Object... arguments) {
        if (OptiFineCompat.shouldDisableOwnPostProcessing() || processorUnavailable) return;
        try {
            Method method = processorMethod(name, parameterTypes);
            method.invoke(null, arguments);
        } catch (InvocationTargetException e) {
            LOGGER.error("DFcraft: client post-processing {} failed.", name, e.getCause());
        } catch (ReflectiveOperationException | LinkageError e) {
            processorUnavailable = true;
            METHODS.clear();
            LOGGER.error("DFcraft: client post-processing could not be loaded; its visual filters are disabled.", e);
        }
    }

    private static Method processorMethod(String name, Class<?>[] parameterTypes) throws ReflectiveOperationException {
        Method cached = METHODS.get(name);
        if (cached != null) return cached;
        Class<?> type = processorClass;
        if (type == null) {
            synchronized (GreyWorldEffect.class) {
                type = processorClass;
                if (type == null) {
                    type = Class.forName(PROCESSOR, true, GreyWorldEffect.class.getClassLoader());
                    processorClass = type;
                }
            }
        }
        Method resolved = type.getDeclaredMethod(name, parameterTypes);
        Method previous = METHODS.putIfAbsent(name, resolved);
        return previous == null ? resolved : previous;
    }
}
