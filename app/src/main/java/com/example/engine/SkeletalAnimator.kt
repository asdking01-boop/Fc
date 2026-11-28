package com.example.engine

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Real-time 15-bone skeletal animation & cross-fade blending controller for GLB football players.
 * Supports smooth transitions between Idle, Walk, Run, Sprint, Dribble, Pass, Shoot, Tackle, GK Dive, and Celebration.
 */
class SkeletalAnimator(private val bones: List<GlbModelLoader.BoneRest>) {

    companion object {
        const val MAX_BONES = 15

        // Bone indices matching footballer_lod0.glb / footballer_lod1.glb
        const val PELVIS = 0
        const val SPINE = 1
        const val CHEST = 2
        const val HEAD = 3
        const val L_UPPER_ARM = 4
        const val L_FOREARM = 5
        const val R_UPPER_ARM = 6
        const val R_FOREARM = 7
        const val L_THIGH = 8
        const val L_SHIN = 9
        const val L_FOOT = 10
        const val R_THIGH = 11
        const val R_SHIN = 12
        const val R_FOOT = 13
        const val HAIR_CAP = 14
    }

    /** Per-player blended animation pose state (allocated once per player, zero GC churn). */
    class PlayerAnimState {
        val rotX = FloatArray(MAX_BONES)
        val rotY = FloatArray(MAX_BONES)
        val rotZ = FloatArray(MAX_BONES)
        var pelvisOffsetY = 0f
        var pelvisOffsetZ = 0f
        var breathPhase = 0f
    }

    // Scratch arrays reused across calls on GL thread
    private val targetRotX = FloatArray(MAX_BONES)
    private val targetRotY = FloatArray(MAX_BONES)
    private val targetRotZ = FloatArray(MAX_BONES)
    private val localMatrices = Array(MAX_BONES) { FloatArray(16) }
    private val worldMatrices = Array(MAX_BONES) { FloatArray(16) }
    private val tempMat = FloatArray(16)

    /** Packed column-major output buffer of 15 * 16 floats ready for glUniformMatrix4fv. */
    val skinMatrices = FloatArray(MAX_BONES * 16)

    fun evaluatePose(
        state: PlayerAnimState,
        dt: Float,
        speed: Float,
        animPhase: Float,
        hasBall: Boolean,
        kickTimer: Float,
        slideTimer: Float,
        skillTimer: Float,
        diveTimer: Float,
        diveDir: Float,
        celebrateTimer: Float,
        hairStyleVariant: Int
    ) {
        targetRotX.fill(0f)
        targetRotY.fill(0f)
        targetRotZ.fill(0f)
        var targetPelvisY = 0f
        var targetPelvisZ = 0f

        state.breathPhase += dt * 2.4f
        val stride = sin(animPhase)
        val strideCos = cos(animPhase)

        when {
            diveTimer > 0f -> {
                // Acrobatic full-stretch goalkeeper dive
                targetPelvisY = -0.34f
                targetRotZ[PELVIS] = diveDir * 78f
                targetRotX[PELVIS] = 10f
                targetRotX[SPINE] = -8f
                targetRotX[L_UPPER_ARM] = -155f
                targetRotZ[L_UPPER_ARM] = -18f
                targetRotX[R_UPPER_ARM] = -155f
                targetRotZ[R_UPPER_ARM] = 18f
                targetRotX[L_FOREARM] = -12f
                targetRotX[R_FOREARM] = -12f
                targetRotX[L_THIGH] = 18f
                targetRotX[R_THIGH] = -12f
                targetRotX[L_SHIN] = 28f
                targetRotX[R_SHIN] = 18f
            }

            slideTimer > 0f -> {
                // Aggressive low sliding tackle
                targetPelvisY = -0.62f
                targetRotX[PELVIS] = -68f
                targetRotY[PELVIS] = 20f
                targetRotX[SPINE] = 22f
                targetRotX[HEAD] = 36f
                targetRotX[R_THIGH] = -26f
                targetRotX[R_SHIN] = 6f
                targetRotX[L_THIGH] = 18f
                targetRotX[L_SHIN] = 84f
                targetRotX[L_UPPER_ARM] = 44f
                targetRotZ[L_UPPER_ARM] = -36f
                targetRotX[R_UPPER_ARM] = -40f
                targetRotZ[R_UPPER_ARM] = 24f
            }

            celebrateTimer > 0f -> {
                // Iconic athletic raised-arms sprint celebration
                val pump = sin(animPhase * 1.4f)
                targetPelvisY = abs(strideCos) * 0.07f
                targetRotX[PELVIS] = 8f
                targetRotX[SPINE] = -6f
                targetRotX[CHEST] = -6f
                targetRotX[HEAD] = -12f
                targetRotX[L_UPPER_ARM] = -132f + pump * 16f
                targetRotZ[L_UPPER_ARM] = -32f
                targetRotX[R_UPPER_ARM] = -132f - pump * 16f
                targetRotZ[R_UPPER_ARM] = 32f
                targetRotX[L_FOREARM] = -20f
                targetRotX[R_FOREARM] = -20f
                targetRotX[L_THIGH] = stride * 42f
                targetRotX[R_THIGH] = -stride * 42f
                targetRotX[L_SHIN] = (stride.coerceAtLeast(0f)) * 58f + 12f
                targetRotX[R_SHIN] = ((-stride).coerceAtLeast(0f)) * 58f + 12f
            }

            kickTimer > 0f -> {
                // Dynamic shooting/passing follow-through with planted left foot and hip rotation
                val p = (kickTimer / 0.34f).coerceIn(0f, 1f)
                val swing = sin(p * Math.PI.toFloat())
                targetPelvisY = -0.05f * swing
                targetRotX[PELVIS] = 12f * swing
                targetRotY[PELVIS] = -24f * swing
                targetRotY[CHEST] = 28f * swing
                targetRotX[R_THIGH] = -74f * swing + 18f * (1f - swing)
                targetRotX[R_SHIN] = 22f * (1f - p) + 12f
                targetRotX[R_FOOT] = 25f * swing
                targetRotX[L_THIGH] = 22f * swing
                targetRotX[L_SHIN] = 24f * swing
                targetRotX[L_UPPER_ARM] = -38f * swing
                targetRotZ[L_UPPER_ARM] = -42f * swing
                targetRotX[R_UPPER_ARM] = 40f * swing
                targetRotZ[R_UPPER_ARM] = 28f * swing
                targetRotX[L_FOREARM] = -45f
                targetRotX[R_FOREARM] = -55f
            }

            else -> {
                // Smoothly blended Idle -> Walk -> Run -> Sprint / Dribble locomotion
                val runWeight = ((speed - 0.35f) / 8.2f).coerceIn(0f, 1f)
                val sprintWeight = ((speed - 6.8f) / 4.0f).coerceIn(0f, 1f)
                val dribbleBias = if (hasBall) 1f else 0f

                // Subtle athletic breathing when idle, natural bounce when running
                val idleBreath = sin(state.breathPhase) * 0.015f
                targetPelvisY = idleBreath * (1f - runWeight) + (abs(strideCos) * 0.065f - 0.04f) * runWeight - 0.03f * dribbleBias
                targetPelvisZ = 0.02f * sprintWeight

                // Natural forward lean scales smoothly from Walk (4°) -> Run (10°) -> Sprint (18°)
                val forwardLean = 3f * (1f - runWeight) + 10f * runWeight + 8f * sprintWeight + 4f * dribbleBias
                targetRotX[PELVIS] = forwardLean * 0.55f
                targetRotX[SPINE] = forwardLean * 0.45f
                targetRotY[PELVIS] = stride * (5f + 6f * runWeight)
                targetRotY[CHEST] = -stride * (8f + 10f * runWeight)
                targetRotX[HEAD] = -forwardLean * 0.65f + (if (hasBall) 10f else 0f)

                // Quick spin burst flourish during Skill Move
                if (skillTimer > 0f) {
                    targetRotY[PELVIS] += (skillTimer / 0.45f) * 360f
                }

                // Legs: anatomically realistic knee lift & heel kick-back
                val hipAmp = 10f * (1f - runWeight) * (speed.coerceAtMost(1f)) + (32f + 22f * sprintWeight) * runWeight
                targetRotX[L_THIGH] = -stride * hipAmp - 6f * dribbleBias
                targetRotX[R_THIGH] = stride * hipAmp - 6f * dribbleBias
                // Knees flex primarily on swing-back & recovery (positive X bends shin backward in +Z facing space)
                val lKneeLift = ((-strideCos).coerceAtLeast(0f)) * (48f + 26f * sprintWeight) * runWeight
                val rKneeLift = ((strideCos).coerceAtLeast(0f)) * (48f + 26f * sprintWeight) * runWeight
                targetRotX[L_SHIN] = 8f + lKneeLift + 10f * dribbleBias
                targetRotX[R_SHIN] = 8f + rKneeLift + 10f * dribbleBias
                targetRotX[L_FOOT] = -lKneeLift * 0.28f
                targetRotX[R_FOOT] = -rKneeLift * 0.28f

                // Arms: opposite phase to legs, elbows naturally bent while running/sprinting
                val armAmp = (28f + 24f * sprintWeight) * runWeight
                targetRotX[L_UPPER_ARM] = stride * armAmp
                targetRotX[R_UPPER_ARM] = -stride * armAmp
                targetRotZ[L_UPPER_ARM] = -8f - 10f * dribbleBias - 6f * runWeight
                targetRotZ[R_UPPER_ARM] = 8f + 10f * dribbleBias + 6f * runWeight
                val elbowFlex = -14f - 52f * runWeight - 24f * sprintWeight
                targetRotX[L_FOREARM] = elbowFlex
                targetRotX[R_FOREARM] = elbowFlex
            }
        }

        // Exponential animation cross-fade blending (faster response for actions, smooth for locomotion)
        val blendSpeed = if (kickTimer > 0f || slideTimer > 0f || diveTimer > 0f) 24f else 13f
        val alpha = (dt * blendSpeed).coerceIn(0.05f, 1.0f)

        state.pelvisOffsetY += (targetPelvisY - state.pelvisOffsetY) * alpha
        state.pelvisOffsetZ += (targetPelvisZ - state.pelvisOffsetZ) * alpha
        for (i in 0 until MAX_BONES) {
            state.rotX[i] += (targetRotX[i] - state.rotX[i]) * alpha
            state.rotY[i] += (targetRotY[i] - state.rotY[i]) * alpha
            state.rotZ[i] += (targetRotZ[i] - state.rotZ[i]) * alpha
        }

        computeSkinMatrices(state, hairStyleVariant)
    }

    private fun computeSkinMatrices(state: PlayerAnimState, hairStyleVariant: Int) {
        val count = bones.size.coerceAtMost(MAX_BONES)
        for (i in 0 until count) {
            val bone = bones[i]
            val local = localMatrices[i]
            Matrix.setIdentityM(local, 0)
            val oy = if (i == PELVIS) state.pelvisOffsetY else 0f
            val oz = if (i == PELVIS) state.pelvisOffsetZ else 0f
            Matrix.translateM(local, 0, bone.tx, bone.ty + oy, bone.tz + oz)

            if (state.rotY[i] != 0f) Matrix.rotateM(local, 0, state.rotY[i], 0f, 1f, 0f)
            if (state.rotX[i] != 0f) Matrix.rotateM(local, 0, state.rotX[i], 1f, 0f, 0f)
            if (state.rotZ[i] != 0f) Matrix.rotateM(local, 0, state.rotZ[i], 0f, 0f, 1f)

            // Subtle distinct hairstyle geometry variation via HairCap bone scale
            if (i == HAIR_CAP) {
                when (hairStyleVariant % 4) {
                    0 -> Matrix.scaleM(local, 0, 1.02f, 1.08f, 1.04f) // Modern athletic fade/quiff
                    1 -> Matrix.scaleM(local, 0, 0.98f, 0.92f, 0.98f) // Close cropped buzz
                    2 -> Matrix.scaleM(local, 0, 1.12f, 1.24f, 1.12f) // Textured afro / top-fade
                    3 -> Matrix.scaleM(local, 0, 1.05f, 1.02f, 1.14f) // Swept athletic wave
                }
            }

            if (bone.parentIndex >= 0 && bone.parentIndex < count) {
                Matrix.multiplyMM(worldMatrices[i], 0, worldMatrices[bone.parentIndex], 0, local, 0)
            } else {
                System.arraycopy(local, 0, worldMatrices[i], 0, 16)
            }

            Matrix.multiplyMM(tempMat, 0, worldMatrices[i], 0, bone.inverseBindMatrix, 0)
            System.arraycopy(tempMat, 0, skinMatrices, i * 16, 16)
        }
    }
}
