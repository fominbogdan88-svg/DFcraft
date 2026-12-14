package ru.dfcraft;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Iterator;

/** Guards a growing phone and restores it to the selected hotbar slot after death. */
public final class PhoneLock {
    private static final String HELD_PHONE_RECOVERY = "heldPhoneRecovery";
    private static final String HELD_PHONE_SLOT = "heldPhoneSlot";

    private static boolean locked(ItemStack stack) { return PhoneGrowth.stage(stack) > 0; }

    /** Remove the player's phone and every pending recovery copy after the freedom ending. */
    static void removePhone(ServerPlayer player) {
        CompoundTag state = DFcraft.state(player);
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(DFcraft.PHONE.get())) inventory.setItem(slot, ItemStack.EMPTY);
        }
        // Clear the offhand explicitly as well so the freedom ending cannot leave a phone there.
        if (player.getOffhandItem().is(DFcraft.PHONE.get()))
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (player.containerMenu.getCarried().is(DFcraft.PHONE.get()))
            player.containerMenu.setCarried(ItemStack.EMPTY);
        state.remove("lockedPhoneRecovery");
        state.remove("lockedPhoneSlot");
        state.remove(HELD_PHONE_RECOVERY);
        state.remove(HELD_PHONE_SLOT);
        // Also clear the persistent growth lock here so legacy freedom saves cannot
        // revive a stale locked-slot state on the next player tick.
        state.putInt("phoneGrowStage", 0);
        state.putInt("phoneGrowTimer", 0);
        state.putInt("phoneGrowDirection", 0);
        inventory.setChanged();
        player.containerMenu.broadcastFullState();
    }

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

    @SubscribeEvent public void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (s.getBoolean("freedom") || s.contains(HELD_PHONE_RECOVERY) || s.contains("lockedPhoneRecovery")) return;

        int selectedSlot = p.getInventory().selected;
        int phoneSlot = p.getInventory().getItem(selectedSlot).is(DFcraft.PHONE.get()) ? selectedSlot : -1;
        if (phoneSlot < 0) {
            for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
                if (p.getInventory().getItem(slot).is(DFcraft.PHONE.get())) {
                    phoneSlot = slot;
                    break;
                }
            }
        }
        if (phoneSlot >= 0) {
            ItemStack phone = p.getInventory().getItem(phoneSlot);
            s.put(HELD_PHONE_RECOVERY, phone.save(p.registryAccess()));
            s.putInt(HELD_PHONE_SLOT, selectedSlot);
            p.getInventory().setItem(phoneSlot, ItemStack.EMPTY);
            return;
        }

        ItemStack carried = p.containerMenu.getCarried();
        if (carried.is(DFcraft.PHONE.get())) {
            s.put(HELD_PHONE_RECOVERY, carried.save(p.registryAccess()));
            s.putInt(HELD_PHONE_SLOT, selectedSlot);
            p.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    private static void migrateLegacyRecovery(ServerPlayer p, CompoundTag s) {
        if (!s.getBoolean("freedom") && !s.contains(HELD_PHONE_RECOVERY) && s.contains("lockedPhoneRecovery")) {
            s.put(HELD_PHONE_RECOVERY, s.get("lockedPhoneRecovery").copy());
            s.putInt(HELD_PHONE_SLOT, p.getInventory().selected);
            s.remove("lockedPhoneRecovery");
            s.remove("lockedPhoneSlot");
        }
    }

    private static void selectHotbarSlot(ServerPlayer p, int slot) {
        p.getInventory().selected = slot;
        p.connection.send(new ClientboundSetCarriedItemPacket(slot));
    }

    private static void putPhoneInHotbar(ServerPlayer p, CompoundTag s, ItemStack phone, int preferredSlot) {
        int slot = Math.clamp(preferredSlot, 0, 8);
        ItemStack displaced = p.getInventory().getItem(slot);
        if (!displaced.is(DFcraft.PHONE.get())) {
            if (!displaced.isEmpty()) p.getInventory().setItem(slot, ItemStack.EMPTY);
            p.getInventory().setItem(slot, phone);
            if (!displaced.isEmpty()) {
                ItemStack displacedCopy = displaced.copy();
                if (!p.getInventory().add(displacedCopy) && !displacedCopy.isEmpty()) p.drop(displacedCopy, false);
            }
            p.getInventory().setChanged();
            p.containerMenu.broadcastFullState();
        }
        if (locked(p.getInventory().getItem(slot))) s.putInt("lockedPhoneSlot", slot);
        else s.remove("lockedPhoneSlot");
        selectHotbarSlot(p, slot);
    }

    private static void restoreHeldPhone(ServerPlayer p, CompoundTag s) {
        if (s.getBoolean("freedom")) {
            s.remove(HELD_PHONE_RECOVERY);
            s.remove(HELD_PHONE_SLOT);
            s.remove("lockedPhoneRecovery");
            s.remove("lockedPhoneSlot");
            return;
        }
        if (!s.contains(HELD_PHONE_RECOVERY) || p.isDeadOrDying()) return;
        ItemStack phone = ItemStack.parse(p.registryAccess(), s.get(HELD_PHONE_RECOVERY)).orElse(ItemStack.EMPTY);
        if (phone.isEmpty()) return;
        putPhoneInHotbar(p, s, phone, s.getInt(HELD_PHONE_SLOT));
        s.remove(HELD_PHONE_RECOVERY);
        s.remove(HELD_PHONE_SLOT);
    }

    private static void restore(ServerPlayer p, CompoundTag s) {
        int current = indexOfPhone(p);
        if (!s.contains("lockedPhoneSlot")) {
            if (current >= 0) s.putInt("lockedPhoneSlot", current);
            return;
        }
        int bound = s.getInt("lockedPhoneSlot");
        if (bound < 0 || bound >= p.getInventory().items.size()) {
            if (current >= 0) s.putInt("lockedPhoneSlot", current);
            return;
        }
        if (current == bound) return;
        ItemStack displaced = p.getInventory().getItem(bound);
        if (current >= 0) {
            ItemStack phone = p.getInventory().getItem(current);
            p.getInventory().setItem(bound, phone);
            p.getInventory().setItem(current, displaced);
        } else if (locked(p.containerMenu.getCarried())) {
            ItemStack phone = p.containerMenu.getCarried();
            p.containerMenu.setCarried(displaced);
            p.getInventory().setItem(bound, phone);
        } else if (locked(p.getOffhandItem())) {
            ItemStack phone = p.getOffhandItem();
            p.getInventory().setItem(40, displaced);
            p.getInventory().setItem(bound, phone);
        } else {
            // Reverse a vanilla hotbar-key swap with an open plain container slot.
            // Leave special/modded slots untouched rather than risking another stack.
            Slot found = null;
            for (Slot slot : p.containerMenu.slots) {
                if (slot.getClass() == Slot.class && slot.container != p.getInventory() && locked(slot.getItem()) &&
                    (displaced.isEmpty() || slot.mayPlace(displaced))) { found = slot; break; }
            }
            if (found == null) return;
            ItemStack phone = found.getItem();
            found.set(displaced);
            p.getInventory().setItem(bound, phone);
        }
        p.containerMenu.broadcastFullState();
    }
    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        migrateLegacyRecovery(p, s);
        restoreHeldPhone(p, s);
        if (s.getInt("phoneGrowStage") <= 0) {
            s.remove("lockedPhoneSlot");
        } else {
            restore(p, s);
        }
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
        if (s.getBoolean("freedom") || s.contains(HELD_PHONE_RECOVERY) || s.contains("lockedPhoneRecovery")) return;
        int selectedSlot = p.getInventory().selected;
        Iterator<ItemEntity> iterator = event.getDrops().iterator();
        while (iterator.hasNext()) {
            ItemStack stack = iterator.next().getItem();
            if (!stack.is(DFcraft.PHONE.get())) continue;
            s.put(HELD_PHONE_RECOVERY, stack.save(p.registryAccess()));
            s.putInt(HELD_PHONE_SLOT, selectedSlot);
            iterator.remove();
            break;
        }
    }
}
