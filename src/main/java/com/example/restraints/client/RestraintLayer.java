package com.example.restraints.client;

import com.example.restraints.Restraints;
import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Plain boxes so everyone can see which restraints a player wears. */
public class RestraintLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation BAG = texture("bag"), TAPE = texture("tape"), METAL = texture("metal");

    private final ModelPart bag = box(-4.7F, -8.7F, -4.7F, 9.4F, 9.4F, 9.4F);
    private final ModelPart tape = box(-3F, -2.8F, -4.6F, 6F, 1.6F, 0.4F);
    private final ModelPart rightCuff = box(-3.4F, 7F, -2.4F, 4.8F, 1.5F, 4.8F);
    private final ModelPart leftCuff = box(-1.4F, 7F, -2.4F, 4.8F, 1.5F, 4.8F);
    private final ModelPart ankle = box(-2.4F, 9F, -2.4F, 4.8F, 1.5F, 4.8F);
    private final ModelPart ball = box(-7F, 8F, -2F, 4F, 4F, 4F);

    RestraintLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Restraints.ID, "textures/entity/" + name + ".png");
    }

    private static ModelPart box(float x, float y, float z, float w, float h, float d) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("box", CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    private void draw(PoseStack pose, MultiBufferSource buffers, int light, ModelPart limb, ModelPart part, ResourceLocation tex) {
        pose.pushPose();
        limb.translateAndRotate(pose);
        part.render(pose, buffers.getBuffer(RenderType.entitySolid(tex)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (p.isInvisible()) return;
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        if (State.has(p, State.BAGGED)) draw(pose, buffers, light, m.head, bag, BAG);
        else if (State.has(p, State.TAPED)) draw(pose, buffers, light, m.head, tape, TAPE);
        if (State.has(p, State.CUFFED)) {
            draw(pose, buffers, light, m.rightArm, rightCuff, METAL);
            draw(pose, buffers, light, m.leftArm, leftCuff, METAL);
        }
        if (State.has(p, State.SHACKLED)) {
            draw(pose, buffers, light, m.rightLeg, ankle, METAL);
            draw(pose, buffers, light, m.rightLeg, ball, METAL);
        }
    }
}
