package ru.dfcraft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Stores a cosmetic stage on the phone item so the owner sees it in their inventory. */
public final class PhoneGrowth {
    private static final String STAGE_KEY = "dfcraftGrowStage";

    public static int stage(ItemStack stack) {
        if (!stack.is(DFcraft.PHONE.get())) return 0;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.clamp(data.copyTag().getInt(STAGE_KEY), 0, 3);
    }
    private static void writeStage(ItemStack stack, int stage) {
        if (stage(stack) == stage) return;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        if (stage == 0) tag.remove(STAGE_KEY); else tag.putInt(STAGE_KEY, stage);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        CompoundTag state = DFcraft.state(p);
        int stage = Math.clamp(state.getInt("phoneGrowStage"), 0, 3);
        boolean low = state.getInt("dopamine") <= 15 && !GreyWorld.inside(p);
        int direction = low ? 1 : -1;
        int time = state.getInt("phoneGrowTimer");
        if (state.getInt("phoneGrowDirection") != direction) time = 0;
        state.putInt("phoneGrowDirection", direction);
        boolean hasPhone = p.getInventory().items.stream().anyMatch(item -> item.is(DFcraft.PHONE.get()));
        if (low && hasPhone && stage < 3) {
            time++;
            int limit = stage == 0 ? 10 : stage == 1 ? 20 : 30;
            if (time >= limit) { stage++; time = 0; }
        } else if (!low && stage > 0) {
            if (++time >= 10) { stage--; time = 0; }
        } else time = 0;
        state.putInt("phoneGrowStage", stage);
        state.putInt("phoneGrowTimer", time);
        // Keep the same marked phone when there are several; do not silently bind a
        // replacement if the locked phone is temporarily outside the main inventory.
        ItemStack selected = ItemStack.EMPTY;
        if (stage > 0) {
            for (ItemStack stack : p.getInventory().items) {
                if (stage(stack) > 0) { selected = stack; break; }
            }
            if (selected.isEmpty() && !state.contains("lockedPhoneSlot")) {
                for (ItemStack stack : p.getInventory().items) {
                    if (stack.is(DFcraft.PHONE.get())) { selected = stack; break; }
                }
            }
        }
        for (ItemStack stack : p.getInventory().items) {
            if (stack.is(DFcraft.PHONE.get())) writeStage(stack, stack == selected ? stage : 0);
        }
        p.getInventory().setChanged();
    }
}
