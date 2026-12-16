package com.example.restraints.mixin;

import com.example.restraints.State;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cuffed arms reach forward and down, with the hands drawn together. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void restraints$cuffedArms(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        if (!(entity instanceof Player p) || !State.has(p, State.CUFFED) || State.has(p, State.DOWNED)) return;
        PlayerModel<?> m = (PlayerModel<?>) (Object) this;
        m.rightArm.xRot = m.leftArm.xRot = -0.75F;
        m.rightArm.yRot = m.leftArm.yRot = 0F;
        m.rightArm.zRot = -0.55F;
        m.leftArm.zRot = 0.55F;
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
    }
}
