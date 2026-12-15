package com.example.restraints.client;

import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;

public class VillagerLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    VillagerLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent) {
        super(parent);
    }

    private void draw(PoseStack pose, MultiBufferSource buffers, int light, String limb, ModelPart part, ResourceLocation tex) {
        pose.pushPose();
        getParentModel().root().getChild(limb).translateAndRotate(pose);
        if (part == Models.BAG || part == Models.BAG_TIE) pose.scale(1.05F, 1.08F, 1.3F);
        Models.draw(pose, buffers, light, part, tex);
        pose.popPose();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Villager v, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (v.isInvisible()) return;
        if (State.has(v, State.BAGGED)) {
            draw(pose, buffers, light, "head", Models.BAG, Models.SACK);
            draw(pose, buffers, light, "head", Models.BAG_TIE, Models.ROPE);
        } else if (State.has(v, State.TAPED)) {
            draw(pose, buffers, light, "head", Models.TAPE, Models.TAPE_TEX);
        }
        if (State.has(v, State.CUFFED)) {
            draw(pose, buffers, light, "arms", Models.VILLAGER_RIGHT_CUFF, Models.STEEL);
            draw(pose, buffers, light, "arms", Models.VILLAGER_LEFT_CUFF, Models.STEEL);
        }
        if (State.has(v, State.SHACKLED)) {
            draw(pose, buffers, light, "right_leg", Models.ANKLE, Models.IRON);
            draw(pose, buffers, light, "left_leg", Models.ANKLE, Models.IRON);
        }
    }
}
