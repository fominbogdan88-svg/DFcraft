package ru.dfcraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import ru.dfcraft.client.DotaVideoPlayer;
import ru.dfcraft.client.LipstickAlert;
import ru.dfcraft.client.PhoneClientState;
import ru.dfcraft.client.PotassiumWidthClient;
import ru.dfcraft.client.TrialScreen;

/** Client UI requests are validated against server-side player state. */
public final class PhoneNetwork {
    public record Action(String action, String text) { }
    public record Trial(String[] options, String feedback, boolean close) { }
    public record DotaVideoCue(int preferredClip) { }
    public record ScreenAlert(int durationTicks) { }
    public record AftermathCue(int durationTicks) { }
    public record PotassiumWidthSync(int entityId, int potassiumMg) { }
    public record State(int dopamine, String status, String session, int timer, int cooldown, int views,
                        int dotaChoice, int dotaStep, boolean dotaCompleted, String octopusChat,
                        String doubleWhopperChat, boolean spotifyActive, boolean spotifyPaused,
                        boolean diBargain, boolean sugarVision, int sparkPrice, int wavePrice, int blackPrice,
                        boolean adultActive, int adultTimer, boolean taxiActive, int taxiX, int taxiZ,
                        int proteinGrams, int potassiumMg) { }
    private static final SimpleChannel CHANNEL = ChannelBuilder.named("dfcraft:phone")
        .networkProtocolVersion(18).simpleChannel();
    static {
        CHANNEL.messageBuilder(Action.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder((msg, buf) -> { buf.writeUtf(msg.action(), 32); buf.writeUtf(msg.text(), 160); })
            .decoder(buf -> new Action(buf.readUtf(32), buf.readUtf(160)))
            .consumerMainThread((msg, ctx) -> {
                ServerPlayer p = ctx.getSender();
                if (p == null) return;
                if (msg.action().equals("trial_answer")) { GreyWorld.answer(p, msg.text()); return; }
                if (msg.action().equals("taxi_request")) MomoTaxiService.request(p, msg.text());
                else if (msg.action().equals("taxi_cancel")) MomoTaxiService.cancel(p);
                else if (msg.action().equals("group_message")) DFcraft.doubleWhopperChat(p, msg.text());
                else if (msg.action().equals("octo_message")) DFcraft.octopusChat(p, msg.text());
                else if (!msg.action().equals("sync")) DFcraft.action(p, msg.action(), msg.text());
                sync(p);
            }).add();
        CHANNEL.messageBuilder(State.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> {
                buf.writeVarInt(msg.dopamine()); buf.writeUtf(msg.status(), 512); buf.writeUtf(msg.session(), 32);
                buf.writeVarInt(msg.timer()); buf.writeVarInt(msg.cooldown()); buf.writeVarInt(msg.views());
                buf.writeVarInt(msg.dotaChoice()); buf.writeVarInt(msg.dotaStep()); buf.writeBoolean(msg.dotaCompleted());
                buf.writeUtf(msg.octopusChat(), 2048); buf.writeUtf(msg.doubleWhopperChat(), 2048);
                buf.writeBoolean(msg.spotifyActive()); buf.writeBoolean(msg.spotifyPaused());
                buf.writeBoolean(msg.diBargain()); buf.writeBoolean(msg.sugarVision());
                buf.writeVarInt(msg.sparkPrice()); buf.writeVarInt(msg.wavePrice()); buf.writeVarInt(msg.blackPrice());
                buf.writeBoolean(msg.adultActive()); buf.writeVarInt(msg.adultTimer());
                buf.writeBoolean(msg.taxiActive()); buf.writeVarInt(msg.taxiX()); buf.writeVarInt(msg.taxiZ());
                buf.writeVarInt(msg.proteinGrams()); buf.writeVarInt(msg.potassiumMg());
            })
            .decoder(buf -> new State(buf.readVarInt(), buf.readUtf(512), buf.readUtf(32), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readUtf(2048),
                buf.readUtf(2048), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
                buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()))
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
        CHANNEL.messageBuilder(DotaVideoCue.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> buf.writeVarInt(msg.preferredClip()))
            .decoder(buf -> new DotaVideoCue(buf.readVarInt()))
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> DotaVideoPlayer.start(msg.preferredClip())))
            .add();
        CHANNEL.messageBuilder(ScreenAlert.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> buf.writeVarInt(msg.durationTicks()))
            .decoder(buf -> new ScreenAlert(buf.readVarInt()))
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> LipstickAlert.show(msg.durationTicks())))
            .add();
        CHANNEL.messageBuilder(AftermathCue.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> buf.writeVarInt(msg.durationTicks()))
            .decoder(buf -> new AftermathCue(buf.readVarInt()))
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                if (msg.durationTicks() <= 0) ru.dfcraft.client.DiAftermath.stop();
                else ru.dfcraft.client.DiAftermath.start(msg.durationTicks());
            }))
            .add();
        CHANNEL.messageBuilder(PotassiumWidthSync.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg, buf) -> { buf.writeVarInt(msg.entityId()); buf.writeVarInt(msg.potassiumMg()); })
            .decoder(buf -> new PotassiumWidthSync(buf.readVarInt(), buf.readVarInt()))
            .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> PotassiumWidthClient.receive(msg.entityId(), msg.potassiumMg())))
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
    static void broadcastPotassiumWidth(ServerPlayer target, int potassiumMg) {
        CHANNEL.send(new PotassiumWidthSync(target.getId(), potassiumMg),
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(target));
    }
    static void sendPotassiumWidthToTracker(ServerPlayer viewer, ServerPlayer target) {
        int potassiumMg = NutritionSystem.potassiumMg(DFcraft.state(target));
        CHANNEL.send(new PotassiumWidthSync(target.getId(), potassiumMg), PacketDistributor.PLAYER.with(viewer));
    }
    static void cueDotaVideo(ServerPlayer p, int preferredClip) {
        CHANNEL.send(new DotaVideoCue(Math.floorMod(preferredClip, 2)), PacketDistributor.PLAYER.with(p));
    }
    static void lipstickAlert(ServerPlayer p, int durationTicks) {
        CHANNEL.send(new ScreenAlert(Math.clamp(durationTicks, 1, 200)), PacketDistributor.PLAYER.with(p));
    }
    static void startDiAftermath(ServerPlayer p, int durationTicks) {
        CHANNEL.send(new AftermathCue(Math.clamp(durationTicks, 1, 1_200)), PacketDistributor.PLAYER.with(p));
    }
    static void stopDiAftermath(ServerPlayer p) {
        CHANNEL.send(new AftermathCue(0), PacketDistributor.PLAYER.with(p));
    }
    public static void sync(ServerPlayer p) {
        var s = DFcraft.state(p);
        String visibleSession = s.getString("session");
        int visibleTimer = s.getInt("sessionTimer");
        var sessions = s.getCompound("sessions");
        if (sessions.contains("dota")) {
            visibleSession = "dota";
            visibleTimer = sessions.getInt("dota");
        } else if (sessions.contains("adult")) {
            visibleSession = "adult";
            visibleTimer = sessions.getInt("adult");
        } else if (s.getBoolean("spotifyActive")) {
            visibleSession = "spotify";
            visibleTimer = s.getInt("spotifyTimer");
        }
        boolean adultActive = sessions.contains("adult") || s.getString("session").equals("adult");
        int adultTimer = sessions.contains("adult") ? sessions.getInt("adult") :
            s.getString("session").equals("adult") ? s.getInt("sessionTimer") : 0;
        MomoTaxiService.TaxiView taxi = MomoTaxiService.view(p);
        CHANNEL.send(new State(s.getBoolean("freedom") ? -1 : s.getInt("dopamine"), s.getString("phoneStatus"), visibleSession,
            visibleTimer, s.getInt("cooldown"), s.getInt("views"), s.getInt("dotaChoice"),
            s.getInt("dotaStep"), s.getBoolean("dotaCompleted"), s.getString("octopusChat"),
            s.getString("doubleWhopperChat"), s.getBoolean("spotifyActive"), s.getBoolean("spotifyPaused"),
            s.getBoolean("diBargain"), s.getInt("sugarVisionSeconds") > 0,
            DFcraft.sugarPrice(1, s), DFcraft.sugarPrice(2, s), DFcraft.sugarPrice(3, s),
            adultActive, adultTimer, taxi.active(), taxi.x(), taxi.z(),
            NutritionSystem.proteinGrams(s), NutritionSystem.potassiumMg(s)),
            PacketDistributor.PLAYER.with(p));
    }
}
