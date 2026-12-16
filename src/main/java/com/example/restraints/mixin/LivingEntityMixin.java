package com.example.restraints.mixin;

import com.example.restraints.State;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sprinting can never start in shackles or while knocked down. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "setSprinting(Z)V", at = @At("HEAD"), cancellable = true)
    private void restraints$noSprint(boolean sprinting, CallbackInfo ci) {
        if (sprinting && (Object) this instanceof Player p && State.has(p, State.SHACKLED | State.DOWNED)) ci.cancel();
    }
}
