package ru.dfcraft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;
import java.util.UUID;

/** Temporary personal items: a high charge makes them usable, but does not grant permanent gear. */
public final class Surge {
    private static List<Item> tools() {
        return List.of(DFcraft.SURGE_PICKAXE.get(), DFcraft.SURGE_AXE.get(), DFcraft.SURGE_SHOVEL.get(),
            DFcraft.SURGE_HOE.get(), DFcraft.SURGE_SWORD.get());
    }
    private static boolean isTool(ItemStack stack) { return !stack.isEmpty() && tools().contains(stack.getItem()); }
    private static boolean usable(ServerPlayer p, ItemStack stack) {
        if (!isTool(stack)) return true;
        CompoundTag state = DFcraft.state(p);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        CompoundTag tag = data.copyTag();
        return tag.hasUUID("surgeOwner") && tag.getUUID("surgeOwner").equals(p.getUUID()) &&
            tag.hasUUID("surgeToken") && state.hasUUID("surgeToken") &&
            tag.getUUID("surgeToken").equals(state.getUUID("surgeToken")) &&
            state.getInt("surgeRemaining") > 0 && state.getInt("dopamine") >= 70 && !GreyWorld.inside(p);
    }

    static void request(ServerPlayer p) {
        CompoundTag s = DFcraft.state(p);
        if (GreyWorld.inside(p)) { say(p, "В Сером мире инструменты недоступны."); return; }
        if (s.getInt("dopamine") < 85) { say(p, "Для набора нужен заряд не ниже 85."); return; }
        if (s.getInt("surgeRemaining") > 0) { say(p, "Набор уже активен."); return; }
        if (s.getInt("surgeCooldown") > 0) { say(p, "Новый набор пока недоступен."); return; }
        s.putUUID("surgeToken", UUID.randomUUID());
        s.putInt("surgeRemaining", 120);
        s.putInt("surgeCooldown", 240);
        s.putInt("surgeIssued", 0);
        say(p, "Временный набор активен на 2 минуты, пока дофамин не ниже 70. Предметы исчезнут после окончания.");
        issue(p, s);
    }
    private static void say(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }
    private static void issue(ServerPlayer p, CompoundTag s) {
        if (!s.hasUUID("surgeToken") || s.getInt("surgeRemaining") <= 0 || s.getInt("dopamine") < 70 || GreyWorld.inside(p)) return;
        List<Item> kinds = tools();
        int issued = s.getInt("surgeIssued");
        for (int i = 0; i < kinds.size(); i++) {
            int bit = 1 << i;
            if ((issued & bit) != 0) continue;
            ItemStack stack = new ItemStack(kinds.get(i));
            CompoundTag tag = new CompoundTag();
            tag.putUUID("surgeOwner", p.getUUID());
            tag.putUUID("surgeToken", s.getUUID("surgeToken"));
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            var enchantments = p.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            stack.enchant(enchantments.getHolderOrThrow(Enchantments.UNBREAKING), 2);
            if (kinds.get(i) == DFcraft.SURGE_SWORD.get())
                stack.enchant(enchantments.getHolderOrThrow(Enchantments.SHARPNESS), 2);
            else
                stack.enchant(enchantments.getHolderOrThrow(Enchantments.EFFICIENCY), 2);
            if (p.getInventory().add(stack)) {
                issued |= bit;
                s.putInt("surgeIssued", issued);
            }
        }
    }
    private static void cleanInvalid(ServerPlayer p) {
        boolean changed = false;
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (isTool(stack) && !usable(p, stack)) { p.getInventory().setItem(slot, ItemStack.EMPTY); changed = true; }
        }
        ItemStack carried = p.containerMenu.getCarried();
        if (isTool(carried) && !usable(p, carried)) { p.containerMenu.setCarried(ItemStack.EMPTY); changed = true; }
        // Temporary tools cannot be deposited in non-player slots of an open container.
        for (Slot slot : p.containerMenu.slots) {
            ItemStack stack = slot.getItem();
            if (slot.container != p.getInventory() && isTool(stack)) { slot.set(ItemStack.EMPTY); changed = true; }
        }
        if (changed) p.containerMenu.broadcastChanges();
    }
    private static void benefit(ServerPlayer p) {
        // Do not replace equal/stronger effects from food, beacons, or other mods.
        MobEffectInstance speed = p.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speed == null) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false, false));
        MobEffectInstance haste = p.getEffect(MobEffects.DIG_SPEED);
        if (haste == null) p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false, false));
    }
    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (s.getInt("surgeRemaining") > 0 && (s.getInt("dopamine") < 70 || GreyWorld.inside(p))) {
            s.putInt("surgeRemaining", 0);
            say(p, "Временный набор исчез: заряд упал или вы покинули обычный мир.");
        }
        cleanInvalid(p);
        if (p.tickCount % 20 != 0) return;
        if (s.getInt("surgeCooldown") > 0) s.putInt("surgeCooldown", s.getInt("surgeCooldown") - 1);
        if (s.getInt("surgeRemaining") > 0) {
            issue(p, s);
            benefit(p);
            s.putInt("surgeRemaining", s.getInt("surgeRemaining") - 1);
        }
    }
    @SubscribeEvent public void breakBlock(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer p && !usable(p, p.getMainHandItem())) event.setCanceled(true);
    }
    @SubscribeEvent public void attack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !usable(p, p.getMainHandItem())) event.setCanceled(true);
    }
    @SubscribeEvent public void use(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer p && !usable(p, p.getItemInHand(event.getHand()))) event.setCanceled(true);
    }
    @SubscribeEvent public void toss(ItemTossEvent event) {
        if (isTool(event.getEntity().getItem())) event.setCanceled(true);
    }
    @SubscribeEvent public void drops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer) event.getDrops().removeIf(e -> isTool(e.getItem()));
    }
}
