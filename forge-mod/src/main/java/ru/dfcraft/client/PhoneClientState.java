package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.PhoneNetwork;

@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class PhoneClientState {
    private static PhoneNetwork.State current = empty();
    private PhoneClientState() { }
    private static PhoneNetwork.State empty() { return new PhoneNetwork.State(60, "", "", 0, 0, 0, 0, 0, false, "", "", false, false, false, false, 0, 0, 0, false, 0, false, 0, 0, 0, 2500); }
    public static void receive(PhoneNetwork.State state) { current = state; }
    public static PhoneNetwork.State get() { return current; }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) current = empty();
    }
}
