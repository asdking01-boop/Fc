package com.example.engine

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time 15-bone skeletal animation & smooth cross-fade blending controller for GLB football players.
 * Supports:
 * - Idle, Walk, Jog, Sprint, Close-Control Dribbling (foot-to-ball instep touch rhythm)
 * - Shooting, Passing, Skill Moves, Sliding Tackles, Celebrations
 * - Realistic Goalkeeper Ready Stance, Ball Cradle/Catch, Low Ground Dive & High Top-Corner Acrobatic Dive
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
        hairStyleVariant: Int,
        isGoalkeeper: Boolean = false,
        diveHeight: Float = 0.45f
    ) {
        targetRotX.fill(0f)
        targetRotY.fill(0f)
        targetRotZ.fill(0f)
        var targetPelvisY = 0f
        var targetPelvisZ = 0f

        state.breathPhase += dt * 2.5f
        val stride = sin(animPhase)
        val strideCos = cos(animPhase)

        when {
            diveTimer > 0f -> {
                // Realistic Goalkeeper Dive: blends between turf-skimming low save and flying top-corner leap
                val highFactor = ((diveHeight - 0.55f) / 1.35f).coerceIn(0f, 1f)
                val arc = sin(((diveTimer / 0.62f).coerceIn(0f, 1f)) * Math.PI.toFloat())
                targetPelvisY = (-0.42f * (1f - highFactor) + (0.28f * arc) * highFactor)
                targetRotZ[PELVIS] = diveDir * (82f - highFactor * 14f)
                targetRotX[PELVIS] = 12f - highFactor * 8f
                targetRotX[SPINE] = -6f - highFactor * 6f
                targetRotY[CHEST] = diveDir * 14f
                targetRotX[HEAD] = -14f
                // Full fingertip reach toward the shot
                targetRotX[L_UPPER_ARM] = -162f + highFactor * 8f
                targetRotZ[L_UPPER_ARM] = -14f
                targetRotX[R_UPPER_ARM] = -162f + highFactor * 8f
                targetRotZ[R_UPPER_ARM] = 14f
                targetRotX[L_FOREARM] = -10f
                targetRotX[R_FOREARM] = -10f
                // Top leg extended, trail knee naturally bent on takeoff/landing
                targetRotX[L_THIGH] = if (diveDir > 0f) -16f else 22f
                targetRotX[R_THIGH] = if (diveDir > 0f) 22f else -16f
                targetRotX[L_SHIN] = if (diveDir > 0f) 14f else 42f
                targetRotX[R_SHIN] = if (diveDir > 0f) 42f else 14f
            }

            slideTimer > 0f -> {
                // Aggressive low sliding tackle with extended striking leg & tucked trail leg
                targetPelvisY = -0.62f
                targetRotX[PELVIS] = -68f
                targetRotY[PELVIS] = 20f
                targetRotX[SPINE] = 22f
                targetRotX[HEAD] = 36f
                targetRotX[R_THIGH] = -28f
                targetRotX[R_SHIN] = 6f
                targetRotX[R_FOOT] = 22f
                targetRotX[L_THIGH] = 20f
                targetRotX[L_SHIN] = 86f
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
                // Dynamic shooting/passing follow-through with planted left foot, hip torque & instep contact
                val p = (kickTimer / 0.34f).coerceIn(0f, 1f)
                val swing = sin(p * Math.PI.toFloat())
                targetPelvisY = -0.055f * swing
                targetRotX[PELVIS] = 13f * swing
                targetRotY[PELVIS] = -26f * swing
                targetRotY[CHEST] = 30f * swing
                targetRotX[R_THIGH] = -78f * swing + 18f * (1f - swing)
                targetRotX[R_SHIN] = 24f * (1f - p) + 10f
                targetRotX[R_FOOT] = 28f * swing
                targetRotX[L_THIGH] = 24f * swing
                targetRotX[L_SHIN] = 26f * swing
                targetRotX[L_UPPER_ARM] = -40f * swing
                targetRotZ[L_UPPER_ARM] = -44f * swing
                targetRotX[R_UPPER_ARM] = 42f * swing
                targetRotZ[R_UPPER_ARM] = 28f * swing
                targetRotX[L_FOREARM] = -46f
                targetRotX[R_FOREARM] = -56f
            }

            isGoalkeeper && hasBall -> {
                // Goalkeeper securely cradling the ball against chest before distribution
                val breathe = sin(state.breathPhase) * 0.014f
                targetPelvisY = breathe - 0.03f
                targetRotX[PELVIS] = 6f
                targetRotX[SPINE] = 4f
                targetRotX[HEAD] = -6f
                targetRotX[L_UPPER_ARM] = -42f
                targetRotZ[L_UPPER_ARM] = 16f
                targetRotX[L_FOREARM] = -76f
                targetRotY[L_FOREARM] = 24f
                targetRotX[R_UPPER_ARM] = -42f
                targetRotZ[R_UPPER_ARM] = -16f
                targetRotX[R_FOREARM] = -76f
                targetRotY[R_FOREARM] = -24f
                targetRotX[L_THIGH] = -12f
                targetRotX[R_THIGH] = -12f
                targetRotX[L_SHIN] = 18f
                targetRotX[R_SHIN] = 18f
            }

            isGoalkeeper && speed < 3.6f -> {
                // Authentic crouched Goalkeeper Ready / Set Stance (poised on balls of feet, gloves spread)
                val bounce = sin(state.breathPhase * 1.4f)
                val shuffle = sin(animPhase * 1.2f) * (speed / 3.6f).coerceIn(0f, 1f)
                targetPelvisY = -0.14f + bounce * 0.018f
                targetRotX[PELVIS] = 16f
                targetRotX[SPINE] = 14f
                targetRotX[HEAD] = -22f
                targetRotX[L_THIGH] = -32f + shuffle * 14f
                targetRotX[R_THIGH] = -32f - shuffle * 14f
                targetRotZ[L_THIGH] = -10f
                targetRotZ[R_THIGH] = 10f
                targetRotX[L_SHIN] = 54f + abs(shuffle) * 10f
                targetRotX[R_SHIN] = 54f + abs(shuffle) * 10f
                targetRotX[L_FOOT] = -22f
                targetRotX[R_FOOT] = -22f
                // Gloved hands forward & wide ready to react left or right
                targetRotX[L_UPPER_ARM] = -38f
                targetRotZ[L_UPPER_ARM] = -28f
                targetRotX[L_FOREARM] = -58f
                targetRotX[R_UPPER_ARM] = -38f
                targetRotZ[R_UPPER_ARM] = 28f
                targetRotX[R_FOREARM] = -58f
            }

            else -> {
                // Smoothly blended Idle -> Walk -> Run -> Sprint / Close-Control Dribbling
                val runWeight = ((speed - 0.35f) / 8.0f).coerceIn(0f, 1f)
                val sprintWeight = ((speed - 6.6f) / 3.8f).coerceIn(0f, 1f)
                val dribbleBias = if (hasBall) 1f else 0f

                val idleBreath = sin(state.breathPhase) * 0.015f
                targetPelvisY = idleBreath * (1f - runWeight) + (abs(strideCos) * 0.062f - 0.038f) * runWeight - 0.038f * dribbleBias
                targetPelvisZ = 0.022f * sprintWeight

                // Natural forward athletic lean (Walk 4° -> Run 11° -> Sprint 19°, slightly lower center when dribbling)
                val forwardLean = 3.5f * (1f - runWeight) + 10.5f * runWeight + 8.5f * sprintWeight + 5f * dribbleBias
                targetRotX[PELVIS] = forwardLean * 0.55f
                targetRotX[SPINE] = forwardLean * 0.45f
                targetRotY[PELVIS] = stride * (5f + 6.5f * runWeight)
                targetRotY[CHEST] = -stride * (8f + 11f * runWeight)
                targetRotX[HEAD] = -forwardLean * 0.62f + (if (hasBall) 11f else 0f)

                if (skillTimer > 0f) {
                    targetRotY[PELVIS] += (skillTimer / 0.45f) * 360f
                }

                // Legs: anatomically realistic hip swing, knee recovery & inside-foot dribbling touch
                val hipAmp = 10f * (1f - runWeight) * (speed.coerceAtMost(1f)) + (33f + 22f * sprintWeight) * runWeight
                targetRotX[L_THIGH] = -stride * hipAmp - 7f * dribbleBias
                targetRotX[R_THIGH] = stride * hipAmp - 7f * dribbleBias

                val lKneeLift = ((-strideCos).coerceAtLeast(0f)) * (48f + 26f * sprintWeight) * runWeight
                val rKneeLift = ((strideCos).coerceAtLeast(0f)) * (48f + 26f * sprintWeight) * runWeight
                targetRotX[L_SHIN] = 8f + lKneeLift + 12f * dribbleBias
                targetRotX[R_SHIN] = 8f + rKneeLift + 12f * dribbleBias

                // Inside-of-boot angle during dribbling foot-to-ball contact
                val touchBeat = stride.coerceAtLeast(0f) * dribbleBias * runWeight
                targetRotX[L_FOOT] = -lKneeLift * 0.26f + 8f * dribbleBias
                targetRotX[R_FOOT] = -rKneeLift * 0.26f + 14f * touchBeat
                targetRotY[R_FOOT] = 16f * touchBeat
                targetRotY[L_FOOT] = -12f * ((-stride).coerceAtLeast(0f) * dribbleBias * runWeight)

                // Arms: opposite phase to legs, elbows naturally flexed, wider balance when dribbling
                val armAmp = (28f + 24f * sprintWeight) * runWeight
                targetRotX[L_UPPER_ARM] = stride * armAmp
                targetRotX[R_UPPER_ARM] = -stride * armAmp
                targetRotZ[L_UPPER_ARM] = -8f - 13f * dribbleBias - 6f * runWeight
                targetRotZ[R_UPPER_ARM] = 8f + 13f * dribbleBias + 6f * runWeight
                val elbowFlex = -14f - 54f * runWeight - 24f * sprintWeight
                targetRotX[L_FOREARM] = elbowFlex
                targetRotX[R_FOREARM] = elbowFlex
            }
        }

        // Smooth exponential cross-fade blending (snappy for kicks/tackles/dives, silky for locomotion)
        val blendSpeed = if (kickTimer > 0f || slideTimer > 0f || diveTimer > 0f) 24f else 13.5f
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

            // Distinct modern athletic hairstyles via HairCap bone proportions
            if (i == HAIR_CAP) {
                when (hairStyleVariant % 4) {
                    0 -> Matrix.scaleM(local, 0, 1.02f, 1.08f, 1.04f) // Modern tapered fade / quiff
                    1 -> Matrix.scaleM(local, 0, 0.98f, 0.92f, 0.98f) // Close cropped buzz cut
                    2 -> Matrix.scaleM(local, 0, 1.13f, 1.24f, 1.12f) // Textured afro / curly top
                    3 -> Matrix.scaleM(local, 0, 1.05f, 1.02f, 1.15f) // Swept athletic wave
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
