package ru.dfcraft;

import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/** Offline-mode UUID for the exact nickname supplied by the owner. */
final class OwnerAccess {
    private static final UUID OWNER = UUID.fromString("ff3ada44-d065-39ef-b22b-bff5504b91e8");
    private OwnerAccess() { }
    static boolean allowed(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer p && OWNER.equals(p.getUUID())
            && p.getGameProfile().getName().equals("wendis");
    }
}
