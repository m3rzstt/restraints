package com.example.restraints;

import com.mojang.serialization.Codec;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

@Mod(Restraints.ID)
public class Restraints {
    public static final String ID = "restraints";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredItem<Item> HANDCUFFS = item("handcuffs", 1);
    public static final DeferredItem<Item> KEY = item("handcuff_key", 1);
    public static final DeferredItem<Item> TAPE = item("tape", 16);
    public static final DeferredItem<Item> BAG = item("bag", 1);
    public static final DeferredItem<Item> SHACKLES = item("shackles", 1);

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final Supplier<CreativeModeTab> RESTRAINTS_TAB = TABS.register("items", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.restraints"))
            .icon(() -> new ItemStack(HANDCUFFS.get()))
            .displayItems((parameters, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
            .build());

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    public static final Supplier<AttachmentType<Integer>> FLAGS = ATTACHMENTS.register("flags",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());

    private static DeferredItem<Item> item(String name, int stack) {
        return ITEMS.registerSimpleItem(name, new Item.Properties().stacksTo(stack));
    }

    public Restraints(IEventBus bus) {
        ITEMS.register(bus);
        ATTACHMENTS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
    }
}
