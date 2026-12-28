package com.teamping.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.teamping.client.Projection;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void teamping$captureCamera(CallbackInfo ci,
                                        @Local(argsOnly = true) Camera camera,
                                        @Local(argsOnly = true, ordinal = 0) Matrix4f viewMatrix,
                                        @Local(argsOnly = true, ordinal = 1) Matrix4f projectionMatrix) {
        Projection.capture(camera.getCameraPos(), viewMatrix, projectionMatrix);
    }
}
