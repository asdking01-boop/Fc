package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.GlbModelLoader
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
    fun glbModels_parseSuccessfullyWithValidRigAndLodHierarchy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lod0 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod0.glb")
        val lod1 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod1.glb")

        assertEquals("LOD0 must have 15 humanoid bones", SkeletalAnimator.MAX_BONES, lod0.bones.size)
        assertEquals("LOD1 must have 15 humanoid bones", SkeletalAnimator.MAX_BONES, lod1.bones.size)
        assertTrue("LOD0 vertex count should be substantial", lod0.vertexCount > 800)
        assertTrue("LOD1 should have fewer triangles than LOD0 for GPU LOD optimization", lod1.triangleCount < lod0.triangleCount)
        assertTrue("LOD0 interleaved floats match vertexCount * 16", lod0.interleavedVertices.size == lod0.vertexCount * 16)
        assertTrue("LOD0 indices match triangleCount * 3", lod0.indices.size == lod0.triangleCount * 3)
        // Verify all vertices and inverse bind matrices are finite
        assertTrue("All LOD0 vertex attributes are finite", lod0.interleavedVertices.all { it.isFinite() })
        assertTrue("All bone IBMs are finite", lod0.bones.all { b -> b.inverseBindMatrix.all { it.isFinite() } })
    }

    @Test
    fun skeletalAnimator_evaluatesFiniteBlendedPosesAcrossAllFootballStates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lod0 = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod0.glb")
        val animator = SkeletalAnimator(lod0.bones)
        val state = SkeletalAnimator.PlayerAnimState()

        // 1. Idle
        animator.evaluatePose(
            state = state, dt = 0.016f, speed = 0f, animPhase = 0f, hasBall = false,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 0
        )
        assertTrue("Idle skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        // 2. Sprint with ball
        repeat(10) { step ->
            animator.evaluatePose(
                state = state, dt = 0.016f, speed = 8.4f, animPhase = step * 0.4f, hasBall = true,
                kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
                celebrateTimer = 0f, hairStyleVariant = 1
            )
        }
        assertTrue("Sprint skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        // 3. Shooting kick
        animator.evaluatePose(
            state = state, dt = 0.016f, speed = 5.0f, animPhase = 2.0f, hasBall = false,
            kickTimer = 0.30f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 2
        )
        assertTrue("Shoot skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        // 4. Sliding tackle
        animator.evaluatePose(
            state = state, dt = 0.016f, speed = 7.0f, animPhase = 3.0f, hasBall = false,
            kickTimer = 0f, slideTimer = 0.4f, skillTimer = 0f, diveTimer = 0f, diveDir = 0f,
            celebrateTimer = 0f, hairStyleVariant = 3
        )
        assertTrue("Tackle skin matrices are finite", animator.skinMatrices.all { it.isFinite() })

        // 5. Goalkeeper acrobatic dive
        animator.evaluatePose(
            state = state, dt = 0.016f, speed = 2.0f, animPhase = 1.0f, hasBall = false,
            kickTimer = 0f, slideTimer = 0f, skillTimer = 0f, diveTimer = 0.45f, diveDir = 1f,
            celebrateTimer = 0f, hairStyleVariant = 0
        )
        assertTrue("GK Dive skin matrices are finite", animator.skinMatrices.all { it.isFinite() })
    }
}
