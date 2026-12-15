package com.example.restraints;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

@Mod(Restraints.ID)
public class Restraints {
    public static final String ID = "restraints";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredItem<Item> HANDCUFFS = item("handcuffs", 1);
    public static final DeferredItem<Item> KEY = item("handcuff_key", 1);
    public static final DeferredItem<Item> TAPE = item("tape", 16);
    public static final DeferredItem<Item> BAG = item("bag", 1);
    public static final DeferredItem<Item> SHACKLES = item("shackles", 1);
    public static final DeferredItem<Item> LOCKPICK = item("lockpick", 16);
    public static final DeferredItem<Item> WHIP = ITEMS.registerSimpleItem("whip", new Item.Properties().durability(250));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    public static final Supplier<AttachmentType<Integer>> FLAGS = ATTACHMENTS.register("flags",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());

    /** Ticks left before a knocked down body dies. */
    public static final Supplier<AttachmentType<Integer>> TIMER = ATTACHMENTS.register("timer",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());
    /** Fence a prisoner is tied to. */
    public static final Supplier<AttachmentType<Long>> ANCHOR = ATTACHMENTS.register("anchor",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());

    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ID);
    public static final Holder<MobEffect> FEAR = EFFECTS.register("fear",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x4A1A5A) {});

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final Supplier<SoundEvent> WHIP_SOUND = SOUNDS.register("whip",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ID, "whip")));

    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final Supplier<SimpleParticleType> FEAR_PARTICLE = PARTICLES.register("fear", () -> new SimpleParticleType(false));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final Supplier<EntityType<Seat>> SEAT = ENTITIES.register("seat",
            () -> EntityType.Builder.<Seat>of(Seat::new, MobCategory.MISC).sized(0.01F, 0.01F).build("seat"));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final Supplier<MenuType<SearchMenu>> SEARCH_MENU =
            MENUS.register("search", () -> IMenuTypeExtension.create(SearchMenu::new));

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    static {
        TABS.register("tab", () -> CreativeModeTab.builder()
                .title(Component.translatable("restraints.tab"))
                .icon(() -> new ItemStack(HANDCUFFS.get()))
                .displayItems((params, out) -> {
                    Stream.of(HANDCUFFS, LOCKPICK, TAPE, BAG, SHACKLES, WHIP).forEach(i -> out.accept(i.get()));
                    out.accept(recipeBook());
                })
                .build());
    }

    private static ItemStack recipeBook() {
        List<Filterable<Component>> pages = Stream.of("handcuffs", "lockpick", "tape", "bag", "shackles", "whip", "key")
                .map(n -> Filterable.passThrough((Component) Component.translatable("restraints.book." + n)))
                .toList();
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough("Книга рецептов"), "Restraints", 0, pages, true));
        return book;
    }

    private static DeferredItem<Item> item(String name, int stack) {
        return ITEMS.registerSimpleItem(name, new Item.Properties().stacksTo(stack));
    }

    public Restraints(IEventBus bus) {
        ITEMS.register(bus);
        ATTACHMENTS.register(bus);
        EFFECTS.register(bus);
        SOUNDS.register(bus);
        PARTICLES.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
    }
}
