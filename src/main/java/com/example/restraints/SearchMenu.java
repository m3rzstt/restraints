package com.example.restraints;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** A live view of a cuffed player's or villager's inventory. */
public class SearchMenu extends AbstractContainerMenu {
    /** Villager goods occupy slots [GOODS, GOODS + 18). */
    private static final int GOODS = 18;
    public final LivingEntity target;
    private final Container view;

    SearchMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, new SimpleContainer(45), (LivingEntity) inventory.player.level().getEntity(buf.readVarInt()));
    }

    private SearchMenu(int id, Inventory inventory, Container view, LivingEntity target) {
        super(Restraints.SEARCH_MENU.get(), id);
        this.view = view;
        this.target = target;
        int used = target instanceof Villager ? 8 : 41;
        for (int i = 0; i < 45; i++) {
            int index = i;
            addSlot(new Slot(view, i, 8 + i % 9 * 18, 18 + i / 9 * 18) {
                @Override public boolean isActive() { return index < used || goods(index); }
                @Override public boolean mayPickup(Player p) { return index < used; }
                @Override public boolean mayPlace(ItemStack stack) {
                    if (index >= used) return false;
                    if (used == 8 || index < 36 || index == 40) return true;
                    return stack.canEquip(armor(index), target);
                }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, 8 + i % 9 * 18, 121 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, 179));
    }

    private boolean goods(int slot) {
        return target instanceof Villager && slot >= GOODS && slot < GOODS + 18;
    }

    /** A captive villager hands over goods for free; each take uses up one trade. */
    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (!goods(slot)) {
            super.clicked(slot, button, type, player);
            return;
        }
        if (player instanceof ServerPlayer actor && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)
                && stillValid(actor)) {
            var offers = ((Villager) target).getOffers();
            int i = slot - GOODS;
            if (i < offers.size() && !offers.get(i).isOutOfStock()) {
                ItemHandlerHelper.giveItemToPlayer(actor, offers.get(i).getResult().copy());
                offers.get(i).increaseUses();
            }
        }
    }

    private static EquipmentSlot armor(int index) {
        return switch (index) {
            case 36 -> EquipmentSlot.HEAD;
            case 37 -> EquipmentSlot.CHEST;
            case 38 -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
    }

    static void open(ServerPlayer actor, LivingEntity target) {
        if (actor.distanceToSqr(target) > 16) return;
        Container items = target instanceof Villager v ? v.getInventory() : ((Player) target).getInventory();
        actor.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new SearchMenu(id, inventory, new View(actor, target, items), target),
                Component.translatable("restraints.search")), buf -> buf.writeVarInt(target.getId()));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer actor) || !stillValid(player)) return false;
        if (id == 0) Seats.toggle(actor, target);
        else if (id == 1 && target instanceof ServerPlayer sleeper) Seats.toggleSleep(actor, sleeper);
        else return false;
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved = index < 45 ? moveItemStackTo(stack, 45, 81, true)
                : moveItemStackTo(stack, 0, target instanceof Villager ? 8 : 41, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return view.stillValid(player);
    }

    private record View(ServerPlayer actor, LivingEntity target, Container items) implements Container {
        /** Menu slot to inventory slot, -1 for unused ones. Players: main rows, hotbar, armor, offhand. */
        private int map(int i) {
            if (target instanceof Villager) return i < items.getContainerSize() ? i : -1;
            if (i < 27) return i + 9;
            if (i < 36) return i - 27;
            if (i < 40) return 39 - (i - 36);
            return i == 40 ? 40 : -1;
        }

        @Override public int getContainerSize() { return 45; }
        @Override public boolean isEmpty() { return items.isEmpty(); }

        @Override public ItemStack getItem(int i) {
            if (target instanceof Villager v && i >= GOODS && i < GOODS + 18) {
                var offers = v.getOffers();
                int k = i - GOODS;
                return k < offers.size() && !offers.get(k).isOutOfStock() ? offers.get(k).getResult().copy() : ItemStack.EMPTY;
            }
            return map(i) < 0 ? ItemStack.EMPTY : items.getItem(map(i));
        }

        @Override public ItemStack removeItem(int i, int amount) {
            return map(i) < 0 ? ItemStack.EMPTY : items.removeItem(map(i), amount);
        }

        @Override public ItemStack removeItemNoUpdate(int i) {
            return map(i) < 0 ? ItemStack.EMPTY : items.removeItemNoUpdate(map(i));
        }

        @Override public void setItem(int i, ItemStack stack) {
            if (map(i) >= 0) items.setItem(map(i), stack);
        }

        @Override public void setChanged() { items.setChanged(); }

        @Override public boolean stillValid(Player p) {
            return target.isAlive() && !target.isRemoved()
                    && !(target instanceof ServerPlayer t && t.hasDisconnected())
                    && State.has(target, State.CUFFED) && !State.restrained(actor)
                    && actor.level() == target.level() && actor.distanceToSqr(target) <= 25;
        }

        @Override public void clearContent() {}
    }
}
