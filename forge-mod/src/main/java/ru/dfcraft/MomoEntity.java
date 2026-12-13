package ru.dfcraft;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** Unlocked human companion; shares Karina's feeding, follow, sit, and trail behavior. */
public final class MomoEntity extends KarinaEntity {
    public MomoEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setCustomName(Component.translatable("entity.dfcraft.momo"));
        setCustomNameVisible(true);
    }

    @Override protected String companionName() { return "Момо"; }
}
