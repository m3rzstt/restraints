package com.example.restraints.client;

import com.example.restraints.Restraints;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Box models. Each row is x, y, z, width, height, depth in 1/16 of a block. */
final class Models {
    static final ResourceLocation SACK = texture("bag"), TAPE_TEX = texture("tape"),
            STEEL = texture("steel"), IRON = texture("iron");

    /** 20x20x20 units at half scale, so the paper bag can carry a 20 px texture per face. */
    static final ModelPart BAG = bag();

    static final ModelPart TAPE = boxes(new float[]{-4.6F, -2.9F, -4.6F, 9.2F, 1.8F, 9.2F});
    static final ModelPart RIGHT_CUFF = ring(-1F, 7.4F, 1.3F);
    static final ModelPart LEFT_CUFF = ring(1F, 7.4F, 1.3F);
    static final ModelPart ANKLE = ring(0F, 8.6F, 1.6F);
    static final ModelPart VILLAGER_RIGHT_CUFF = ring(-6F, 3F, 1.2F);
    static final ModelPart VILLAGER_LEFT_CUFF = ring(6F, 3F, 1.2F);
    /** Three crossed boxes give a rounded ball, centred on the origin. */
    static final ModelPart BALL = boxes(
            new float[]{-3.6F, -2.6F, -2.6F, 7.2F, 5.2F, 5.2F},
            new float[]{-2.6F, -3.6F, -2.6F, 5.2F, 7.2F, 5.2F},
            new float[]{-2.6F, -2.6F, -3.6F, 5.2F, 5.2F, 7.2F});
    private static final ModelPart LINK_FLAT = boxes(new float[]{-0.7F, -0.25F, -1.1F, 1.4F, 0.5F, 2.2F});

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Restraints.ID, "textures/entity/" + name + ".png");
    }

    private static ModelPart bag() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("box",
                CubeListBuilder.create().texOffs(0, 0).addBox(-10F, -18F, -10F, 20F, 20F, 20F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    static void drawBag(PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.scale(0.5F, 0.5F, 0.5F);
        draw(pose, buffers, light, BAG, SACK);
        pose.popPose();
    }

    private static ModelPart boxes(float[]... rows) {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder cubes = CubeListBuilder.create();
        for (float[] r : rows) cubes.texOffs(0, 0).addBox(r[0], r[1], r[2], r[3], r[4], r[5]);
        mesh.getRoot().addOrReplaceChild("box", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    /** A band of four bars around a 4x4 limb centred at (cx, 0), plus a lock block. */
    private static ModelPart ring(float cx, float y, float height) {
        return boxes(
                new float[]{cx - 2.6F, y, -2.6F, 5.2F, height, 0.7F},
                new float[]{cx - 2.6F, y, 1.9F, 5.2F, height, 0.7F},
                new float[]{cx - 2.6F, y, -1.9F, 0.7F, height, 3.8F},
                new float[]{cx + 1.9F, y, -1.9F, 0.7F, height, 3.8F},
                new float[]{cx - 0.8F, y - 0.2F, -3.1F, 1.6F, height + 0.4F, 0.6F});
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, int light, ModelPart part, ResourceLocation texture) {
        part.render(pose, buffers.getBuffer(RenderType.entitySolid(texture)), light, OverlayTexture.NO_OVERLAY);
    }

    /** Alternating links from a to b, both in the pose's block coordinates. */
    static void chain(PoseStack pose, MultiBufferSource buffers, int light, Vector3f a, Vector3f b) {
        Vector3f dir = new Vector3f(b).sub(a);
        float length = dir.length();
        if (length < 0.01F) return;
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), dir.normalize());
        int count = Math.max(2, Math.round(length / 0.1F));
        for (int i = 0; i < count; i++) {
            Vector3f p = new Vector3f(a).lerp(b, (i + 0.5F) / count);
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(turn);
            if (i % 2 == 1) pose.mulPose(Axis.ZP.rotationDegrees(90));
            draw(pose, buffers, light, LINK_FLAT, STEEL);
            pose.popPose();
        }
    }
}
