package com.elytrapilot.mixin;

import com.elytrapilot.control.AutopilotController;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class CameraMixin {
	@Shadow
	@Final
	private static Vector3fc UP;

	@Shadow
	@Final
	private static Vector3fc LEFT;

	@Shadow
	@Final
	private Quaternionf rotation;

	@Shadow
	@Final
	private Vector3f up;

	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	private int matrixPropertiesDirty;

	@Inject(method = "setRotation", at = @At("TAIL"))
	private void elytrapilot$applyBankRoll(float yRot, float xRot, CallbackInfo ci) {
		float rollRad = AutopilotController.getCameraRollRad();
		if (Math.abs(rollRad) > 0.0005f) {
			this.rotation.rotateZ(rollRad);
			UP.rotate(this.rotation, this.up);
			LEFT.rotate(this.rotation, this.left);
			this.matrixPropertiesDirty |= 3;
		}
	}
}
