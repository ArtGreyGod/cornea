package net.coderbot.iris.shadow;

import net.coderbot.iris.shaderpack.PackShadowDirectives;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;

public class ShadowMatrices {
	// The shadow camera sits at the player since Iris 1.7, instead of 100 blocks away.
	public static final float NEAR = -100.05f;
	public static final float FAR = 156.0f;

	private static final float PERSPECTIVE_NEAR = 0.05f;
	private static final float PERSPECTIVE_FAR = 256.0f;

	// NB: These matrices are in column-major order, not row-major order like what you'd expect!

	public static float[] createOrthoMatrix(float halfPlaneLength, float nearPlane, float farPlane) {
		return new float[] {
				// column 1
				1.0f / halfPlaneLength, 0f, 0f, 0f,
				// column 2
				0f, 1.0f / halfPlaneLength, 0f, 0f,
				// column 3
				0f, 0f, 2.0f / (nearPlane - farPlane), 0f,
				// column 4
				0f, 0f, -(farPlane + nearPlane) / (farPlane - nearPlane), 1f
		};
	}

	/**
	 * Creates the projection matrix that the shader pack asks for.
	 */
	public static float[] createOrthoMatrix(PackShadowDirectives directives, float halfPlaneLength) {
		float renderDistance = Minecraft.getInstance().options.renderDistance * 16;

		return createOrthoMatrix(halfPlaneLength,
				directives.getNearPlane() == -1.0f ? -renderDistance : directives.getNearPlane(),
				directives.getFarPlane() == -1.0f ? renderDistance : directives.getFarPlane());
	}

	public static float[] createPerspectiveMatrix(float fov) {
		// This converts from degrees to radians.
		float yScale = (float) (1.0f / Math.tan(Math.toRadians(fov) * 0.5f));
		return new float[] {
				// column 1
				yScale, 0f, 0f, 0f,
				// column 2
				0f, yScale, 0f, 0f,
				// column 3
				0f, 0f, (PERSPECTIVE_FAR + PERSPECTIVE_NEAR) / (PERSPECTIVE_NEAR - PERSPECTIVE_FAR), -1.0F,
				// column 4
				0f, 0f, 2.0F * PERSPECTIVE_FAR * PERSPECTIVE_NEAR / (PERSPECTIVE_NEAR - PERSPECTIVE_FAR), 1f
		};
	}

	public static void createBaselineModelViewMatrix(PoseStack target, float shadowAngle, float sunPathRotation) {
		float skyAngle;

		if (shadowAngle < 0.25f) {
			skyAngle = shadowAngle + 0.75f;
		} else {
			skyAngle = shadowAngle - 0.25f;
		}

		target.last().normal().setIdentity();
		target.last().pose().setIdentity();

		target.mulPose(Vector3f.XP.rotationDegrees(90.0F));
		target.mulPose(Vector3f.ZP.rotationDegrees(skyAngle * -360.0f));
		target.mulPose(Vector3f.XP.rotationDegrees(sunPathRotation));
	}

	public static void snapModelViewToGrid(PoseStack target, float shadowIntervalSize, double cameraX, double cameraY, double cameraZ) {
		if (Math.abs(shadowIntervalSize) == 0.0F) {
			// Avoid a division by zero - semantically, this just means that the snapping does not take place,
			// if the shadow interval (size of each grid "cell") is zero.
			return;
		}

		// Calculate where we are within each grid "cell"
		// These values will be in the range of (-shadowIntervalSize, shadowIntervalSize)
		//
		// It looks like it's intended for these to be within the range [0, shadowIntervalSize), however since the
		// expression (-2.0f % 32.0f) returns -2.0f, negative inputs will result in negative outputs.
		float offsetX = (float) cameraX % shadowIntervalSize;
		float offsetY = (float) cameraY % shadowIntervalSize;
		float offsetZ = (float) cameraZ % shadowIntervalSize;

		// Halve the size of each grid cell in order to move to the center of it.
		float halfIntervalSize = shadowIntervalSize / 2.0f;

		// Shift by -halfIntervalSize
		//
		// It's clear that the intent of the algorithm was to place the values into the range:
		// [-shadowIntervalSize/2, shadowIntervalSize), however due to the previously-mentioned behavior with negatives,
		// it's possible that values will lie in the range (-3shadowIntervalSize/2, shadowIntervalSize/2).
		offsetX -= halfIntervalSize;
		offsetY -= halfIntervalSize;
		offsetZ -= halfIntervalSize;

		target.last().pose().multiply(Matrix4f.createTranslateMatrix(offsetX, offsetY, offsetZ));
	}

	public static void createModelViewMatrix(PoseStack target, float shadowAngle, float shadowIntervalSize,
											 float sunPathRotation, double cameraX, double cameraY, double cameraZ) {
		createBaselineModelViewMatrix(target, shadowAngle, sunPathRotation);
		snapModelViewToGrid(target, shadowIntervalSize, cameraX, cameraY, cameraZ);
	}
}
