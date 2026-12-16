package com.example.restraints.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;

/** The frightened face that floats up over a whipped prisoner. */
public class FearParticle extends TextureSheetParticle {
    FearParticle(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
        lifetime = 30;
        quadSize = 0.3F;
        gravity = 0F;
        hasPhysics = false;
        xd = 0;
        yd = 0.02;
        zd = 0;
    }

    @Override
    public void tick() {
        super.tick();
        alpha = Mth.clamp((lifetime - age) / 10F, 0F, 1F);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
