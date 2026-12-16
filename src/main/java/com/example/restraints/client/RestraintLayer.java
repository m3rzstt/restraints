package com.example.restraints.client;

import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Restraints worn on the body. */
public class RestraintLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    RestraintLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private void draw(PoseStack pose, MultiBufferSource buffers, int light, ModelPart limb, ModelPart part, ResourceLocation tex) {
        pose.pushPose();
        limb.translateAndRotate(pose);
        Models.draw(pose, buffers, light, part, tex);
        pose.popPose();
    }

    /** Model-space position, in blocks, of a point given relative to a limb. */
    private static Vector3f point(ModelPart limb, float x, float y, float z) {
        return new Vector3f(x, y, z)
                .rotate(new Quaternionf().rotationZYX(limb.zRot, limb.yRot, limb.xRot))
                .add(limb.x, limb.y, limb.z)
                .div(16);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (p.isInvisible()) return;
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        if (State.has(p, State.BAGGED)) {
            pose.pushPose();
            m.head.translateAndRotate(pose);
            Models.drawBag(pose, buffers, light);
            pose.popPose();
        } else if (State.has(p, State.TAPED)) {
            draw(pose, buffers, light, m.head, Models.TAPE, Models.TAPE_TEX);
        }
        if (State.has(p, State.CUFFED)) {
            draw(pose, buffers, light, m.rightArm, Models.RIGHT_CUFF, Models.STEEL);
            draw(pose, buffers, light, m.leftArm, Models.LEFT_CUFF, Models.STEEL);
            Models.chain(pose, buffers, light, point(m.rightArm, 1F, 8F, -1F), point(m.leftArm, -1F, 8F, -1F));
        }
        if (State.has(p, State.SHACKLED)) {
            draw(pose, buffers, light, m.rightLeg, Models.ANKLE, Models.IRON);
            draw(pose, buffers, light, m.leftLeg, Models.ANKLE, Models.IRON);
        }
    }
}
