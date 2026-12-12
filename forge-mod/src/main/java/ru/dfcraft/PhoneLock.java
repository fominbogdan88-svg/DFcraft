package ru.dfcraft;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Iterator;

/** Best-effort server guard for vanilla player inventory slots while the phone is growing. */
public final class PhoneLock {
    private static boolean locked(ItemStack stack) { return PhoneGrowth.stage(stack) > 0; }

    private static final class GuardedSlot extends Slot {
        GuardedSlot(Slot original) {
            super(original.container, original.getContainerSlot(), original.x, original.y);
            this.index = original.index;
        }
        @Override public boolean mayPickup(Player player) { return !locked(getItem()) && super.mayPickup(player); }
        @Override public boolean mayPlace(ItemStack stack) { return !locked(getItem()) && super.mayPlace(stack); }
    }
    private static void guard(ServerPlayer p, AbstractContainerMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            // Leave modded/special slots untouched: replacing them would discard their custom behaviour.
            if (slot.getClass() == Slot.class && slot.container == p.getInventory())
                menu.slots.set(i, new GuardedSlot(slot));
        }
    }
    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) guard(p, p.inventoryMenu);
    }
    @SubscribeEvent public void opened(PlayerContainerEvent.Open e) {
        if (e.getEntity() instanceof ServerPlayer p) guard(p, e.getContainer());
    }
    @SubscribeEvent public void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) guard(p, p.inventoryMenu);
    }

    private static int indexOfPhone(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().items.size(); i++)
            if (locked(p.getInventory().getItem(i))) return i;
        return -1;
    }
    private static void restore(ServerPlayer p, CompoundTag s) {
        int current = indexOfPhone(p);
        if (current < 0) return;
        if (!s.contains("lockedPhoneSlot")) { s.putInt("lockedPhoneSlot", current); return; }
        int bound = s.getInt("lockedPhoneSlot");
        if (bound < 0 || bound >= p.getInventory().items.size()) { s.putInt("lockedPhoneSlot", current); return; }
        if (current == bound) return;
        // Restore the displaced stack as a swap; never drop or delete the player's items.
        ItemStack displaced = p.getInventory().getItem(bound);
        ItemStack phone = p.getInventory().getItem(current);
        p.getInventory().setItem(bound, phone);
        p.getInventory().setItem(current, displaced);
        p.containerMenu.broadcastFullState();
    }
    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (s.getInt("phoneGrowStage") <= 0) {
            s.remove("lockedPhoneSlot");
        } else {
            restore(p, s);
        }
        // Return a phone saved from death only after there is room; the stored stack is never duplicated.
        if (p.tickCount % 20 != 0 || !s.contains("lockedPhoneRecovery")) return;
        ItemStack recovery = ItemStack.parse(p.registryAccess(), s.get("lockedPhoneRecovery")).orElse(ItemStack.EMPTY);
        if (recovery.isEmpty()) return; // Preserve the original tag for an administrator to inspect.
        if (p.getInventory().getFreeSlot() < 0) return;
        if (p.getInventory().add(recovery)) s.remove("lockedPhoneRecovery");
    }
    @SubscribeEvent public void toss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p) || !locked(event.getEntity().getItem())) return;
        ItemStack returned = event.getEntity().getItem().copy();
        CompoundTag s = DFcraft.state(p);
        int slot = s.contains("lockedPhoneSlot") ? s.getInt("lockedPhoneSlot") : -1;
        if (slot >= 0 && slot < p.getInventory().items.size() && p.getInventory().getItem(slot).isEmpty()) {
            p.getInventory().setItem(slot, returned);
            event.setCanceled(true);
        } else if (p.getInventory().add(returned)) {
            event.setCanceled(true);
        }
    }
    @SubscribeEvent public void drops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (s.contains("lockedPhoneRecovery")) return;
        Iterator<ItemEntity> iterator = event.getDrops().iterator();
        while (iterator.hasNext()) {
            ItemStack stack = iterator.next().getItem();
            if (!locked(stack)) continue;
            s.put("lockedPhoneRecovery", stack.save(p.registryAccess()));
            iterator.remove();
            break;
        }
    }
}
