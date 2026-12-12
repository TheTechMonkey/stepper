package com.techmonkey.stepper.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.registries.BuiltinRegistryBuilder;

import com.techmonkey.stepper.ShapeRegistry;

/**
 * Runs just before the game locks its block and item lists, after every mod has registered its
 * blocks. That's the only point where Stepper can tell which blocks already have stairs or slabs.
 */
@Mixin(BuiltinRegistryBuilder.class)
public class BuiltinRegistryBuilderMixin {
    @Inject(method = "freeze", at = @At("HEAD"))
    private void stepper$addShapesBeforeFreeze(CallbackInfo ci) {
        ShapeRegistry.registerAll();
    }
}
