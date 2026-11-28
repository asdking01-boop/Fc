package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.GlbModelLoader
import com.example.engine.PitchDimensions
import com.example.engine.SkeletalAnimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GlbAndAnimationUnitTest {

    @Test
    fun pitchAndBallDimensions_matchRealisticFifaProportions() {
        assertEquals("FIFA pitch length must be 105m", 105f, PitchDimensions.HALF_LENGTH * 2f, 0.01f)
        assertEquals("FIFA pitch width must be 68m", 68f, PitchDimensions.HALF_WIDTH * 2f, 0.01f)
        assertEquals("FIFA Size 5 football diameter must be 22cm", 0.22f, PitchDimensions.BALL_RADIUS * 2f, 0.005f)
        assertEquals("FIFA goal width must be 7.32m", 7.32f, PitchDimensions.GOAL_HALF_WIDTH * 2f, 0.02f)
        assertEquals("FIFA goal height must be 2.44m", 2.44f, PitchDimensions.GOAL_HEIGHT, 0.02f)
    }

    @Test
    fun glbModels_parseHighDetailHumanAthletesWithValidRigAndLod() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lod0 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod0.glb")
        val lod1 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod1.glb")

        assertEquals("LOD0 must have 15 humanoid bones", SkeletalAnimator.MAX_BONES, lod0.bones.size)
        assertEquals("LOD1 must have 15 humanoid bones", SkeletalAnimator.MAX_BONES, lod1.bones.size)
        assertTrue("High-detail LOD0 should exceed 3,000 triangles", lod0.triangleCount > 3000)
        assertTrue("LOD1 should have fewer triangles than LOD0 for GPU LOD optimization", lod1.triangleCount < lod0.triangleCount)
        assertTrue("LOD0 interleaved floats match vertexCount * 16", lod0.interleavedVertices.size == lod0.vertexCount * 16)
        assertTrue("LOD0 indices match triangleCount * 3", lod0.indices.size == lod0.triangleCount * 3)
        assertTrue("All LOD0 vertex attributes are finite", lod0.interleavedVertices.all { it.isFinite() })
        assertTrue("All bone IBMs are finite", lod0.bones.all { b -> b.inverseBindMatrix.all { it.isFinite() } })
    }

    @Test
    fun skeletalAnimator_evaluatesBlendedPosesIncludingDribblingAndGoalkeeperStances() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lod0 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod0.glb")
        val animator = SkeletalAnimator(lod0.bones)
        val outfieldState = SkeletalAnimator.PlayerAnimState()
        val gkState = SkeletalAnimator.PlayerAnimState()

        // 1. Outfield close-control dribbling -> shooting -> sliding tackle
        repeat(8) { step ->
            animator.evaluatePose(
                state = outfieldState, dt = 0.016f, speed = 7.6f, animPhase = step * 0.45f, hasBall = true,
                kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
                celebrateTimer = 0f, hairStyleVariant = 1, isGoalkeeper = false
            )
        }
        assertTrue("Dribbling skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        animator.evaluatePose(
            state = outfieldState, dt = 0.016f, speed = 5.0f, animPhase = 2.0f, hasBall = false,
            kickTimer = 0.30f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 2, isGoalkeeper = false
        )
        assertTrue("Shoot skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        // 2. Goalkeeper ready set stance -> catch/cradle -> low dive -> high top-corner dive
        animator.evaluatePose(
            state = gkState, dt = 0.016f, speed = 0.8f, animPhase = 0.3f, hasBall = false,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 0, isGoalkeeper = true
        )
        assertTrue("GK ready stance matrices are finite", animator.skinMatrices.all { it.isFinite() })

        animator.evaluatePose(
            state = gkState, dt = 0.016f, speed = 0.2f, animPhase = 0.1f, hasBall = true,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 0, isGoalkeeper = true
        )
        assertTrue("GK cradle catch matrices are finite", animator.skinMatrices.all { it.isFinite() })

        animator.evaluatePose(
            state = gkState, dt = 0.016f, speed = 4.0f, animPhase = 1.0f, hasBall = false,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0.45f, diveDir = -1f,
            celebrateTimer = 0f, hairStyleVariant = 0, isGoalkeeper = true, diveHeight = 0.25f
        )
        assertTrue("GK low dive matrices are finite", animator.skinMatrices.all { it.isFinite() })

        animator.evaluatePose(
            state = gkState, dt = 0.016f, speed = 4.0f, animPhase = 1.2f, hasBall = false,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0.45f, diveDir = 1f,
            celebrateTimer = 0f, hairStyleVariant = 0, isGoalkeeper = true, diveHeight = 1.95f
        )
        assertTrue("GK high dive matrices are finite", animator.skinMatrices.all { it.isFinite() })
    }
}
