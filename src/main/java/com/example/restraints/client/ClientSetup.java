package com.example.restraints.client;

import com.example.restraints.Restraints;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

@EventBusSubscriber(modid = Restraints.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    @SubscribeEvent
    static void layers(EntityRenderersEvent.AddLayers e) {
        for (PlayerSkin.Model skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof PlayerRenderer r) r.addLayer(new RestraintLayer(r));
        }
        Object villager = e.getRenderer(EntityType.VILLAGER);
        if (villager instanceof VillagerRenderer r) r.addLayer(new VillagerLayer(r));
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Restraints.SEAT.get(), NoopRenderer::new);
    }

    @SubscribeEvent
    static void particles(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(Restraints.FEAR_PARTICLE.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> {
            FearParticle p = new FearParticle(level, x, y, z);
            p.pickSprite(sprites);
            return p;
        });
    }

    /** The whip straightens while the arm swings. */
    @SubscribeEvent
    static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemProperties.register(Restraints.WHIP.get(),
                ResourceLocation.fromNamespaceAndPath(Restraints.ID, "lash"),
                (stack, level, entity, seed) -> entity != null && entity.swinging ? 1F : 0F));
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent e) {
        e.register(Restraints.SEARCH_MENU.get(), SearchScreen::new);
    }
}
