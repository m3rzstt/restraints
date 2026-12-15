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
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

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
    static void screens(RegisterMenuScreensEvent e) {
        e.register(Restraints.SEARCH_MENU.get(), SearchScreen::new);
    }
}
