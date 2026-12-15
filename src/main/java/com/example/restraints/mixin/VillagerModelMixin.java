package com.example.restraints.mixin;

import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bends the legs of a seated villager. */
@Mixin(VillagerModel.class)
public abstract class VillagerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", at = @At("TAIL"))
    private void restraints$sit(Entity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        if (!entity.isPassenger()) return;
        ModelPart root = ((VillagerModel<?>) (Object) this).root();
        root.getChild("right_leg").xRot = -1.4F;
        root.getChild("left_leg").xRot = -1.4F;
    }
}
