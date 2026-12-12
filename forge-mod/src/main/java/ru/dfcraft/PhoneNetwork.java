package ru.dfcraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import ru.dfcraft.client.PhoneClientState;
import ru.dfcraft.client.TrialScreen;

/** Client UI requests are validated against server-side player state. */
public final class PhoneNetwork {
    public record Action(String action, String text) { }
    public record Trial(String[] options, String feedback, boolean close) { }
    public record State(int dopamine, String status, String session, int timer, int cooldown, int views,
                        int dotaChoice, int dotaStep, boolean dotaCompleted, String chat, String octopusChat,
                        String doubleWhopperChat, boolean nazarEligible, boolean nazarStartAllowed,
                        boolean spotifyActive, boolean spotifyPaused,
                        boolean diBargain, boolean sugarVision, int sparkPrice, int wavePrice, int blackPrice) { }
    private static final SimpleChannel CHANNEL = ChannelBuilder.named("dfcraft:phone")
        .networkProtocolVersion(9).simpleChannel();
    static {
        CHANNEL.messageBuilder(Action.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder((msg, buf) -> { buf.writeUtf(msg.action(), 32); buf.writeUtf(msg.text(), 160); })
            .decoder(buf -> new Action(buf.readUtf(32), buf.readUtf(160)))
            .consumerMainThread((msg, ctx) -> {
                ServerPlayer p = ctx.getSender();
                if (p == null) return;
                if (msg.action().equals("trial_answer")) { GreyWorld.answer(p, msg.text()); return; }
                if (msg.action().equals("nazar_join")) { DFcraft.joinNazar(p, msg.text()); sync(p); return; }
                if (msg.action().equals("chat_message")) DFcraft.chat(p, msg.text());
                else if (msg.action().equals("group_message")) DFcraft.doubleWhopperChat(p, msg.text());
                else if (msg.action().equals("octo_message")) DFcraft.octopusChat(p, msg.text());
                else if (!msg.action().equals("sync")) DFcraft.action(p, msg.action());
                sync(p);
            }).add();
        CHANNEL.messageBuilder(State.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> {
                buf.writeVarInt(msg.dopamine()); buf.writeUtf(msg.status(), 512); buf.writeUtf(msg.session(), 32);
                buf.writeVarInt(msg.timer()); buf.writeVarInt(msg.cooldown()); buf.writeVarInt(msg.views());
                buf.writeVarInt(msg.dotaChoice()); buf.writeVarInt(msg.dotaStep()); buf.writeBoolean(msg.dotaCompleted());
                buf.writeUtf(msg.chat(), 2048); buf.writeUtf(msg.octopusChat(), 2048); buf.writeUtf(msg.doubleWhopperChat(), 2048);
                buf.writeBoolean(msg.nazarEligible()); buf.writeBoolean(msg.nazarStartAllowed());
                buf.writeBoolean(msg.spotifyActive()); buf.writeBoolean(msg.spotifyPaused());
                buf.writeBoolean(msg.diBargain()); buf.writeBoolean(msg.sugarVision());
                buf.writeVarInt(msg.sparkPrice()); buf.writeVarInt(msg.wavePrice()); buf.writeVarInt(msg.blackPrice());
            })
            .decoder(buf -> new State(buf.readVarInt(), buf.readUtf(512), buf.readUtf(32), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readUtf(2048), buf.readUtf(2048),
                buf.readUtf(2048), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt()))
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PhoneClientState.receive(msg)))
            .add();
        CHANNEL.messageBuilder(Trial.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> {
                buf.writeBoolean(msg.close()); buf.writeUtf(msg.feedback(), 128);
                for (String option : msg.options()) buf.writeUtf(option, 128);
            })
            .decoder(buf -> {
                boolean close = buf.readBoolean(); String feedback = buf.readUtf(128);
                String[] options = new String[5];
                for (int i = 0; i < 5; i++) options[i] = buf.readUtf(128);
                return new Trial(options, feedback, close);
            })
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TrialScreen.receive(msg)))
            .add();
        CHANNEL.build();
    }
    private PhoneNetwork() { }
    public static void init() { }
    public static void send(String action, String text) { CHANNEL.send(new Action(action, text), PacketDistributor.SERVER.noArg()); }
    static void openTrial(ServerPlayer p, String[] options, String feedback) {
        CHANNEL.send(new Trial(options, feedback, false), PacketDistributor.PLAYER.with(p));
    }
    static void closeTrial(ServerPlayer p) {
        CHANNEL.send(new Trial(new String[]{"", "", "", "", ""}, "", true), PacketDistributor.PLAYER.with(p));
    }
    public static void sync(ServerPlayer p) {
        var s = DFcraft.state(p);
        CHANNEL.send(new State(s.getBoolean("freedom") ? -1 : s.getInt("dopamine"), s.getString("phoneStatus"), s.getString("session"),
            s.getInt("sessionTimer"), s.getInt("cooldown"), s.getInt("views"), s.getInt("dotaChoice"),
            s.getInt("dotaStep"), s.getBoolean("dotaCompleted"), s.getString("phoneChat"), s.getString("octopusChat"),
            s.getString("doubleWhopperChat"), s.getInt("addiction") >= NazarArena.REQUIRED_ADDICTION || NazarArena.hasActiveEncounter(p),
            s.getBoolean("nazarAutoEncountered") && s.getInt("addiction") >= NazarArena.REQUIRED_ADDICTION,
            s.getBoolean("spotifyActive"), s.getBoolean("spotifyPaused"), s.getBoolean("diBargain"),
            s.getInt("sugarVisionSeconds") > 0,
            DFcraft.sugarPrice(1, s), DFcraft.sugarPrice(2, s), DFcraft.sugarPrice(3, s)),
            PacketDistributor.PLAYER.with(p));
    }
}
