package com.example.restraints.client;

import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The ball drags opposite to the movement: behind when walking forward, in front when walking backward. */
final class Trailing {
    private static final double REACH = 0.85;

    private static final class Ball {
        float angle, previous;
        LivingEntity owner;
    }

    private static final Map<UUID, Ball> BALLS = new HashMap<>();

    static void clear() {
        BALLS.clear();
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) return;
        BALLS.values().removeIf(b -> b.owner.isRemoved() || !State.has(b.owner, State.SHACKLED));
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity p) || !State.has(p, State.SHACKLED)) continue;
            Ball ball = BALLS.computeIfAbsent(p.getUUID(), id -> {
                Ball b = new Ball();
                b.angle = b.previous = (p.yBodyRot - 90) * Mth.DEG_TO_RAD; // behind the back
                return b;
            });
            ball.owner = p;
            ball.previous = ball.angle;
            double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
            if (dx * dx + dz * dz > 0.0004) {
                float wanted = (float) Mth.atan2(-dz, -dx);
                float diff = (float) Math.IEEEremainder(wanted - ball.angle, Math.PI * 2);
                ball.angle += diff * 0.25F;
            }
        }
    }

    static void render(Minecraft mc, PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 camera, float partial) {
        BALLS.forEach((id, ball) -> {
            LivingEntity p = ball.owner;
            if (p.isRemoved() || p.isInvisible()) return;
            float angle = Mth.lerp(partial, ball.previous, ball.angle);
            Vec3 feet = p.getPosition(partial);
            Vec3 side = new Vec3(Mth.cos(angle), 0, Mth.sin(angle));
            Vec3 ankle = feet.add(side.scale(0.2)).add(0, p.getPose() == net.minecraft.world.entity.Pose.SWIMMING ? 0.25 : 0.16, 0).subtract(camera);
            Vec3 centre = feet.add(side.scale(REACH)).add(0, 0.23, 0).subtract(camera);
            int light = LevelRenderer.getLightColor(mc.level, p.blockPosition());
            pose.pushPose();
            pose.translate(centre.x, centre.y, centre.z);
            Models.draw(pose, buffers, light, Models.BALL, Models.IRON);
            pose.popPose();
            Models.chain(pose, buffers, light,
                    new Vector3f((float) ankle.x, (float) ankle.y, (float) ankle.z),
                    new Vector3f((float) centre.x, (float) centre.y, (float) centre.z));
        });
        buffers.endBatch();
    }
}
