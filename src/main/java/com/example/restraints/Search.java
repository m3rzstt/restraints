package com.example.restraints;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A live view of a cuffed player's inventory: main rows, hotbar, then armor and offhand. */
public final class Search {
    private static final int USED = 41;

    static void open(ServerPlayer actor, ServerPlayer target) {
        if (actor.distanceToSqr(target) > 16) return;
        actor.openMenu(new SimpleMenuProvider((id, inventory, p) -> {
            View view = new View(actor, target);
            ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x5, id, inventory, view, 5);
            for (int i = 36; i < 45; i++) {
                Slot old = menu.slots.get(i);
                int index = i;
                Slot slot = new Slot(view, i, old.x, old.y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        if (index >= USED) return false;
                        if (index == 40) return true;
                        return stack.canEquip(armor(index), target);
                    }
                };
                slot.index = old.index;
                menu.slots.set(i, slot);
            }
            return menu;
        }, Component.translatable("restraints.search", target.getGameProfile().getName())));
    }

    private static EquipmentSlot armor(int index) {
        return switch (index) {
            case 36 -> EquipmentSlot.HEAD;
            case 37 -> EquipmentSlot.CHEST;
            case 38 -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
    }

    private record View(ServerPlayer actor, ServerPlayer target) implements Container {
        /** Menu slot to player inventory slot, -1 for the unused ones. */
        private static int map(int i) {
            if (i < 27) return i + 9;
            if (i < 36) return i - 27;
            if (i < 40) return 39 - (i - 36);
            return i == 40 ? 40 : -1;
        }

        @Override public int getContainerSize() { return 45; }
        @Override public boolean isEmpty() { return target.getInventory().isEmpty(); }

        @Override public ItemStack getItem(int i) {
            return map(i) < 0 ? ItemStack.EMPTY : target.getInventory().getItem(map(i));
        }

        @Override public ItemStack removeItem(int i, int amount) {
            return map(i) < 0 ? ItemStack.EMPTY : target.getInventory().removeItem(map(i), amount);
        }

        @Override public ItemStack removeItemNoUpdate(int i) {
            return map(i) < 0 ? ItemStack.EMPTY : target.getInventory().removeItemNoUpdate(map(i));
        }

        @Override public void setItem(int i, ItemStack stack) {
            if (map(i) >= 0) target.getInventory().setItem(map(i), stack);
        }

        @Override public void setChanged() { target.getInventory().setChanged(); }

        @Override public boolean stillValid(Player p) {
            return target.isAlive() && !target.hasDisconnected() && !target.isRemoved()
                    && State.has(target, State.CUFFED) && !State.restrained(actor)
                    && actor.level() == target.level() && actor.distanceToSqr(target) <= 25;
        }

        @Override public void clearContent() {}
    }
}
