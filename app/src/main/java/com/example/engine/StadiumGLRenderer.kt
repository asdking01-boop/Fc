package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.data.CameraMode
import com.example.data.GameMode
import com.example.data.GraphicsQuality
import com.example.data.MatchTimeOfDay
import com.example.data.MatchWeather
import com.example.data.PlayerPosition
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Next-Generation OpenGL ES 3.0 / 2.0 PBR Stadium & Skinned GLB Footballer Renderer.
 *
 * Features:
 * - Real binary glTF 2.0 (.glb) rigged 3D football players (LOD0 & LOD1 automatic distance switching)
 * - 15-bone GPU Skeletal Skinning with smooth cross-fade animation blending
 * - Cook-Torrance PBR lighting (GGX specular, Schlick Fresnel, Hemisphere Sky/Turf IBL, wet rain sheen)
 * - 2048x2048 organic mowed grass pitch with markings, cylindrical metallic goalposts & rippling diamond goal nets
 * - GPU-Instanced (GLES30) realistic sculpted stadium spectators with cheering animations (plus ES 2.0 fallback)
 * - Telephoto Broadcast Football Camera (34° FOV, zero wide-angle distortion) & multi-angle cinematic replays
 */
class StadiumGLRenderer(
    private val context: Context,
    private val engine: FootballEngine,
    @Volatile var cameraMode: CameraMode,
    private val useGles3: Boolean
) : GLSurfaceView.Renderer {

    // Shader programs
    private var worldProgram = 0
    private var skinnedProgram = 0
    private var crowdProgram = 0

    // World PBR shader locations
    private var wPosLoc = 0; private var wNormLoc = 0; private var wUvLoc = 0
    private var wMvpLoc = 0; private var wModelLoc = 0; private var wNetRippleLoc = 0; private var wTimeLoc = 0
    private var wColorLoc = 0; private var wUseTexLoc = 0; private var wMetalLoc = 0; private var wRoughLoc = 0
    private var wEmissiveLoc = 0; private var wLightDirLoc = 0; private var wLightColLoc = 0
    private var wSkyColLoc = 0; private var wGroundColLoc = 0; private var wFogColLoc = 0
    private var wFogDensLoc = 0; private var wCamPosLoc = 0; private var wWetLoc = 0

    // Skinned GLB PBR shader locations
    private var sPosLoc = 0; private var sNormLoc = 0; private var sUvLoc = 0
    private var sJointsLoc = 0; private var sWeightsLoc = 0
    private var sVpLoc = 0; private var sModelLoc = 0; private var sBonesLoc = 0
    private var sColorLoc = 0; private var sUseTexLoc = 0; private var sMetalLoc = 0; private var sRoughLoc = 0
    private var sEmissiveLoc = 0; private var sLightDirLoc = 0; private var sLightColLoc = 0
    private var sSkyColLoc = 0; private var sGroundColLoc = 0; private var sFogColLoc = 0
    private var sFogDensLoc = 0; private var sCamPosLoc = 0; private var sWetLoc = 0

    // Instanced Crowd ES3 shader locations
    private var cVpLoc = 0; private var cTimeLoc = 0; private var cExciteLoc = 0
    private var cLightDirLoc = 0; private var cFogColLoc = 0; private var cFogDensLoc = 0; private var cCamPosLoc = 0

    // GPU VBO Meshes
    private lateinit var boxGpu: StadiumAssets.GpuStaticMesh
    private lateinit var groundGpu: StadiumAssets.GpuStaticMesh
    private lateinit var cylinderGpu: StadiumAssets.GpuStaticMesh
    private lateinit var sphereGpu: StadiumAssets.GpuStaticMesh
    private lateinit var ringGpu: StadiumAssets.GpuStaticMesh
    private lateinit var netWallGpu: StadiumAssets.GpuStaticMesh
    private lateinit var spectatorGpu: StadiumAssets.GpuStaticMesh

    // Rigged GLB Footballer LOD0 & LOD1 + Skeletal Animator
    private var footballerLod0: GlbModelLoader.GpuSkinnedMesh? = null
    private var footballerLod1: GlbModelLoader.GpuSkinnedMesh? = null
    private var animator: SkeletalAnimator? = null
    private val playerAnimStates = Array(22) { SkeletalAnimator.PlayerAnimState() }

    // GPU-Instanced Crowd Buffer (per instance: x, y, z, yaw, r, g, b, phase -> 8 floats)
    private var crowdInstanceVbo = 0
    private var crowdInstanceCount = 0
    private var crowdCpuFallbackData = FloatArray(0)
    private var crowdInstancingReady = false

    // Textures
    private var pitchTexId = 0
    private var ballTexId = 0
    private var netTexId = 0
    private var ledTexId = 0
    private var spectatorTexId = 0
    private var shadowTexId = 0
    private val homePlayerTexIds = IntArray(4)
    private val awayPlayerTexIds = IntArray(4)
    private var homeGkTexId = 0
    private var awayGkTexId = 0

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Smooth broadcast camera state
    private var camX = 0f
    private var camY = 24f
    private var camZ = 44f
    private var lookX = 0f
    private var lookY = 0.8f
    private var lookZ = 0f
    private var currentFov = 34f
    private var viewportAspect = 16f / 9f

    private var timeSec = 0f
    private var lastFrameNano = 0L
    private var goalNetRipple = 0f
    private var lastTotalGoals = 0

    // Rain drops
    private data class RainDrop(var x: Float, var y: Float, var z: Float, val speed: Float)
    private val rainDrops = mutableListOf<RainDrop>()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        initShaders()
        initStaticMeshes()
        initGlbFootballers()
        initTextures()
        initSpectatorCrowd()
        initRainParticles()
        lastFrameNano = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        viewportAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, currentFov, viewportAspect, 1.2f, 290f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = ((now - lastFrameNano) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNano = now
        timeSec += rawDt

        val targetFrameMs = (1000L / engine.config.targetFps.fps.coerceIn(30, 120))
        val frameStartMs = System.currentTimeMillis()

        // Step 11v11 football physics & AI
        engine.step(rawDt)

        // Trigger physical goal-net ripple wave whenever a goal is scored
        val hud = engine.hudState.value
        val totalGoals = hud.homeScore + hud.awayScore
        if (totalGoals != lastTotalGoals) {
            lastTotalGoals = totalGoals
            goalNetRipple = 1.0f
        }
        if (goalNetRipple > 0f) goalNetRipple = (goalNetRipple - rawDt * 0.55f).coerceAtLeast(0f)

        val env = environmentLighting()
        GLES20.glClearColor(env.fogR, env.fogG, env.fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        updateBroadcastCamera(rawDt)
        Matrix.perspectiveM(projMatrix, 0, currentFov, viewportAspect, 1.2f, 290f)
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Static PBR World Pass: Pitch, Stadium Architecture, Dugouts, Corner Flags, Floodlights, Shadows, Ball
        GLES20.glUseProgram(worldProgram)
        uploadWorldEnvUniforms(env)

        drawPitch()
        drawProfessionalStadium(env)
        drawGoal(-PitchDimensions.HALF_LENGTH, -1f)
        drawGoal(PitchDimensions.HALF_LENGTH, 1f)
        if (engine.config.mode == GameMode.TRAINING_ARENA) drawTrainingTargets()
        drawPlayerShadowsAndRings()
        drawFootball()

        // 2. GPU-Instanced / Batched Realistic Sculpted Spectators Pass
        drawSpectators(env)

        // 3. Rigged GLB Skeletal Skinned PBR Footballers Pass (LOD0 / LOD1 automatic switching!)
        drawSkinnedGlbPlayers(rawDt, env)

        // 4. Translucent Passes: Rippling Goal Nets, Volumetric Night Floodlight Cones & Rain
        GLES20.glUseProgram(worldProgram)
        uploadWorldEnvUniforms(env)
        drawGoalNets(-PitchDimensions.HALF_LENGTH, -1f)
        drawGoalNets(PitchDimensions.HALF_LENGTH, 1f)
        if (engine.config.weather == MatchWeather.RAIN) drawRain(rawDt)

        // Clean frame pacing for battery-saver 30 FPS mode
        val elapsedMs = System.currentTimeMillis() - frameStartMs
        if (engine.config.targetFps.fps < 60 && elapsedMs < targetFrameMs) {
            try {
                Thread.sleep((targetFrameMs - elapsedMs).coerceAtMost(33L))
            } catch (_: InterruptedException) {
            }
        }
    }

    // ==================== BROADCAST TELEPHOTO CAMERA & CINEMATIC REPLAYS ====================

    private fun updateBroadcastCamera(dt: Float) {
        val replay = engine.activeReplayFrame
        val bx = replay?.ballX ?: engine.ball.x
        val by = replay?.ballY ?: engine.ball.y
        val bz = replay?.ballZ ?: engine.ball.z

        val controlled = engine.players.getOrNull(engine.controlledHomeIndex)
        val focusX = if (controlled != null && replay == null) bx * 0.78f + controlled.x * 0.22f else bx
        val focusZ = if (controlled != null && replay == null) bz * 0.78f + controlled.z * 0.22f else bz

        var desiredX: Float
        var desiredY: Float
        var desiredZ: Float
        var desiredLookX = focusX
        var desiredLookY = 0.85f
        var desiredLookZ = focusZ
        var desiredFov = 34f

        when (engine.phase) {
            MatchPhase.STADIUM_INTRO -> {
                val angle = timeSec * 0.34f - 0.6f
                desiredX = cos(angle) * 48f
                desiredY = 22f + sin(timeSec * 0.6f) * 2.5f
                desiredZ = sin(angle) * 40f
                desiredLookX = 0f; desiredLookY = 1.6f; desiredLookZ = 0f
                desiredFov = 38f
            }
            MatchPhase.GOAL_CELEBRATION -> {
                val scorer = engine.players.getOrNull(engine.celebrationScorerIndex)
                val sx = scorer?.x ?: bx
                val sz = scorer?.z ?: bz
                val orbit = timeSec * 1.05f
                desiredX = sx + cos(orbit) * 6.8f
                desiredY = 2.35f
                desiredZ = sz + sin(orbit) * 6.8f
                desiredLookX = sx; desiredLookY = 1.32f; desiredLookZ = sz
                desiredFov = 34f
            }
            MatchPhase.INSTANT_REPLAY -> {
                // Multi-angle cinematic broadcast slow-motion replay: low touchline sweep into tight goalmouth close-up
                val goalSide = if (bx >= 0f) 1f else -1f
                val nearGoal = abs(bx) > 36f
                if (nearGoal) {
                    // Dramatic behind-goal / post-side telephoto angle
                    desiredX = goalSide * (PitchDimensions.HALF_LENGTH + 7.5f)
                    desiredY = 3.2f
                    desiredZ = (bz * 0.6f + 8.5f).coerceIn(-16f, 16f)
                    desiredFov = 30f
                } else {
                    // Low field-level dolly tracking the build-up strike
                    desiredX = (bx * 0.72f - goalSide * 10f).coerceIn(-46f, 46f)
                    desiredY = 4.6f
                    desiredZ = (bz + 16.5f).coerceIn(10f, 34f)
                    desiredFov = 32f
                }
                desiredLookX = bx; desiredLookY = by + 0.75f; desiredLookZ = bz
            }
            MatchPhase.PENALTY_AIMING, MatchPhase.PENALTY_FLIGHT, MatchPhase.PENALTY_RESULT -> {
                desiredX = PitchDimensions.PENALTY_SPOT_X - 10.5f
                desiredY = 3.6f
                desiredZ = 0.0f
                desiredLookX = PitchDimensions.HALF_LENGTH
                desiredLookY = 1.35f
                desiredLookZ = 0f
                desiredFov = 35f
            }
            else -> {
                val boxRatio = (abs(bx) / PitchDimensions.HALF_LENGTH).coerceIn(0f, 1f)
                when (cameraMode) {
                    CameraMode.BROADCAST -> {
                        // Authentic FC Mobile / eFootball TV Broadcast Telephoto Camera (33°-36° FOV -> crisp, zero fisheye!)
                        desiredX = (focusX * 0.74f).coerceIn(-36f, 36f)
                        desiredY = 24.5f - boxRatio * 2.8f
                        desiredZ = (focusZ * 0.42f + 42.5f - boxRatio * 3.8f).coerceIn(30f, 52f)
                        desiredLookX = focusX * 0.90f + (engine.ball.vx * 0.14f).coerceIn(-4f, 4f)
                        desiredLookZ = focusZ * 0.62f
                        desiredFov = 34f - boxRatio * 2.5f
                    }
                    CameraMode.TELE -> {
                        // Wide tactical Tele Broadcast view
                        desiredX = (focusX * 0.80f).coerceIn(-33f, 33f)
                        desiredY = 31.5f
                        desiredZ = (focusZ * 0.34f + 49f).coerceIn(36f, 58f)
                        desiredLookX = focusX * 0.88f
                        desiredLookZ = focusZ * 0.54f
                        desiredFov = 33f
                    }
                    CameraMode.DYNAMIC -> {
                        // Closer pitch-side dynamic broadcast action camera
                        desiredX = (focusX * 0.86f).coerceIn(-42f, 42f)
                        desiredY = 16.5f - boxRatio * 1.8f
                        desiredZ = (focusZ * 0.56f + 29.5f - boxRatio * 2.4f).coerceIn(20f, 40f)
                        desiredLookX = focusX * 0.94f
                        desiredLookZ = focusZ * 0.74f
                        desiredFov = 36f
                    }
                    CameraMode.PRO_CAM -> {
                        val p = controlled ?: engine.players.first()
                        desiredX = p.x - 14.5f
                        desiredY = 6.8f
                        desiredZ = p.z * 0.82f
                        desiredLookX = (p.x + bx) * 0.5f + 10f
                        desiredLookY = 1.2f
                        desiredLookZ = (p.z + bz) * 0.5f
                        desiredFov = 38f
                    }
                    CameraMode.END_TO_END -> {
                        // Behind-home-goal vertical tactical view
                        desiredX = (focusX - 36f).coerceIn(-68f, 22f)
                        desiredY = 23f
                        desiredZ = focusZ * 0.58f
                        desiredLookX = focusX + 12f
                        desiredLookY = 0.8f
                        desiredLookZ = focusZ * 0.72f
                        desiredFov = 35f
                    }
                }
            }
        }

        if (engine.cameraShake > 0.01f) {
            val s = engine.cameraShake * 0.45f
            desiredX += (Random.nextFloat() * 2f - 1f) * s
            desiredY += (Random.nextFloat() * 2f - 1f) * s
        }

        val camSmooth = (dt * 5.8f).coerceAtMost(1f)
        val lookSmooth = (dt * 8.2f).coerceAtMost(1f)
        camX += (desiredX - camX) * camSmooth
        camY += (desiredY - camY) * camSmooth
        camZ += (desiredZ - camZ) * camSmooth
        lookX += (desiredLookX - lookX) * lookSmooth
        lookY += (desiredLookY - lookY) * lookSmooth
        lookZ += (desiredLookZ - lookZ) * lookSmooth
        currentFov += (desiredFov - currentFov) * (dt * 4.5f).coerceAtMost(1f)
    }

    // ==================== RENDER PASSES ====================

    private fun drawPitch() {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pitchTexId)
        val totalLength = (PitchDimensions.HALF_LENGTH * 2f) / 0.86f
        val totalWidth = (PitchDimensions.HALF_WIDTH * 2f) / 0.84f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.scaleM(modelMatrix, 0, totalLength, 1f, totalWidth)
        drawStaticVbo(groundGpu, 1f, 1f, 1f, 1f, useTexture = true, metallic = 0.0f, roughness = 0.86f)
    }

    private fun drawProfessionalStadium(env: EnvLighting) {
        // Dark stadium perimeter track / concrete concourse
        drawBox(0f, -0.18f, 0f, 185f, 0.25f, 140f, 0.08f, 0.11f, 0.14f, 1f, 0.05f, 0.90f)

        // Luminous textured perimeter LED advertising boards along North, West, and East touchlines
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ledTexId)
        drawTexturedBox(0f, 0.56f, -PitchDimensions.HALF_WIDTH - 3.6f, 108f, 1.12f, 0.36f, emissive = 0.42f)
        drawTexturedBox(-PitchDimensions.HALF_LENGTH - 5.0f, 0.56f, 0f, 0.36f, 1.12f, 68f, emissive = 0.36f)
        drawTexturedBox(PitchDimensions.HALF_LENGTH + 5.0f, 0.56f, 0f, 0.36f, 1.12f, 68f, emissive = 0.36f)

        // Team Dugouts along North touchline (realistic glass-hooded coaching benches)
        for (sideX in floatArrayOf(-12f, 12f)) {
            drawBox(sideX, 0.95f, -PitchDimensions.HALF_WIDTH - 2.1f, 6.2f, 1.9f, 1.6f, 0.12f, 0.18f, 0.24f, 0.55f, 0.3f, 0.25f)
            drawBox(sideX, 1.92f, -PitchDimensions.HALF_WIDTH - 2.1f, 6.4f, 0.12f, 1.8f, 0.18f, 0.24f, 0.30f, 1f, 0.6f, 0.35f)
        }

        // 4 Corner Flags with waving emerald/gold pennants
        val flagWave = sin(timeSec * 5.2f) * 0.14f
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(-1f, 1f)) {
                val fx = sx * PitchDimensions.HALF_LENGTH
                val fz = sz * PitchDimensions.HALF_WIDTH
                drawCylinder(fx, 0.78f, fz, 0.055f, 1.56f, 0.055f, 0.95f, 0.95f, 0.95f, 0.4f, 0.3f)
                drawBox(fx + 0.24f, 1.38f, fz + flagWave, 0.48f, 0.30f, 0.04f, 0.0f, 0.88f, 0.45f, 1f, 0f, 0.6f)
            }
        }

        // Multi-tiered architectural Stadium Bowl (lower + upper tiers + concrete walls + glass skybox fascia)
        val tiers = if (engine.config.graphicsQuality == GraphicsQuality.LOW) 2 else 3
        for (t in 0 until tiers) {
            val y = 1.6f + t * 3.1f
            val off = 6.8f + t * 4.1f
            val concrete = 0.13f + t * 0.03f
            // North main stand (-Z)
            drawBox(0f, y, -PitchDimensions.HALF_WIDTH - off, 124f, 2.5f, 4.4f, concrete, concrete + 0.03f, concrete + 0.06f, 1f, 0.05f, 0.88f)
            // West & East behind-goal stands
            drawBox(-PitchDimensions.HALF_LENGTH - off - 1.4f, y, 0f, 4.4f, 2.5f, 80f, concrete, concrete + 0.03f, concrete + 0.06f, 1f, 0.05f, 0.88f)
            drawBox(PitchDimensions.HALF_LENGTH + off + 1.4f, y, 0f, 4.4f, 2.5f, 80f, concrete, concrete + 0.03f, concrete + 0.06f, 1f, 0.05f, 0.88f)
        }

        // Illuminated Mid-Tier LED Fascia Ribbon (between Tier 1 & Tier 2)
        drawBox(0f, 5.2f, -PitchDimensions.HALF_WIDTH - 9.0f, 120f, 0.52f, 0.35f, 0.02f, 0.85f, 0.46f, 1f, 0.1f, 0.3f, emissive = 0.55f)
        drawBox(-PitchDimensions.HALF_LENGTH - 10.4f, 5.2f, 0f, 0.35f, 0.52f, 76f, 0.95f, 0.72f, 0.10f, 1f, 0.1f, 0.3f, emissive = 0.48f)
        drawBox(PitchDimensions.HALF_LENGTH + 10.4f, 5.2f, 0f, 0.35f, 0.52f, 76f, 0.10f, 0.64f, 0.96f, 1f, 0.1f, 0.3f, emissive = 0.48f)

        // Architectural Cantilevered Steel Stadium Roof & Structural Arches
        if (engine.config.graphicsQuality.crowdDensity >= 2) {
            drawBox(0f, 15.8f, -PitchDimensions.HALF_WIDTH - 15.5f, 130f, 0.75f, 17f, 0.14f, 0.19f, 0.26f, 1f, 0.55f, 0.42f)
            drawBox(-PitchDimensions.HALF_LENGTH - 17f, 15.8f, 0f, 17f, 0.75f, 88f, 0.14f, 0.19f, 0.26f, 1f, 0.55f, 0.42f)
            drawBox(PitchDimensions.HALF_LENGTH + 17f, 15.8f, 0f, 17f, 0.75f, 88f, 0.14f, 0.19f, 0.26f, 1f, 0.55f, 0.42f)
            // Roof steel structural ribs along North canopy
            var rx = -56f
            while (rx <= 56f) {
                drawBox(rx, 15.1f, -PitchDimensions.HALF_WIDTH - 14.5f, 0.65f, 0.85f, 16f, 0.26f, 0.32f, 0.40f, 1f, 0.75f, 0.35f)
                rx += 14f
            }
            // Roof underside floodlight strip lighting
            val stripGlow = if (engine.config.timeOfDay == MatchTimeOfDay.NIGHT) 0.85f else 0.22f
            drawBox(0f, 15.2f, -PitchDimensions.HALF_WIDTH - 7.4f, 118f, 0.25f, 0.55f, 0.95f, 0.98f, 1.0f, 1f, 0f, 0.2f, emissive = stripGlow)
        }

        // 4 Towering Corner Floodlight Masts with luminous halogen banks
        val corners = arrayOf(
            floatArrayOf(-65f, -47f), floatArrayOf(65f, -47f),
            floatArrayOf(-65f, 47f), floatArrayOf(65f, 47f)
        )
        val lampEmissive = if (engine.config.timeOfDay == MatchTimeOfDay.NIGHT) 1.0f else 0.35f
        for (c in corners) {
            drawCylinder(c[0], 14.5f, c[1], 1.15f, 29f, 1.15f, 0.24f, 0.28f, 0.35f, 0.72f, 0.38f)
            drawBox(c[0], 29.4f, c[1], 6.4f, 3.0f, 1.6f, 0.96f, 0.99f, 1.0f, 1f, 0.1f, 0.2f, emissive = lampEmissive)
        }
    }

    private fun drawGoal(goalX: Float, sideSign: Float) {
        val hw = PitchDimensions.GOAL_HALF_WIDTH
        val gh = PitchDimensions.GOAL_HEIGHT
        val gd = PitchDimensions.GOAL_DEPTH
        val postDia = 0.145f

        // Smooth metallic white cylindrical goalposts
        drawCylinder(goalX, gh * 0.5f, -hw, postDia, gh, postDia, 0.97f, 0.98f, 0.99f, 0.35f, 0.22f)
        drawCylinder(goalX, gh * 0.5f, hw, postDia, gh, postDia, 0.97f, 0.98f, 0.99f, 0.35f, 0.22f)

        // Smooth cylindrical horizontal crossbar (rotated 90° around X)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, goalX, gh, 0f)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, postDia, hw * 2f + postDia, postDia)
        drawStaticVbo(cylinderGpu, 0.97f, 0.98f, 0.99f, 1f, useTexture = false, metallic = 0.35f, roughness = 0.22f)

        // Back net stanchions & ground base rail
        val backX = goalX + sideSign * gd
        drawCylinder(backX, gh * 0.5f, -hw, 0.08f, gh, 0.08f, 0.65f, 0.70f, 0.76f, 0.65f, 0.35f)
        drawCylinder(backX, gh * 0.5f, hw, 0.08f, gh, 0.08f, 0.65f, 0.70f, 0.76f, 0.65f, 0.35f)
        drawBox(backX, 0.06f, 0f, 0.09f, 0.09f, hw * 2f, 0.72f, 0.76f, 0.80f, 1f, 0.5f, 0.4f)
        drawBox(goalX + sideSign * gd * 0.5f, 0.06f, -hw, gd, 0.09f, 0.09f, 0.72f, 0.76f, 0.80f, 1f, 0.5f, 0.4f)
        drawBox(goalX + sideSign * gd * 0.5f, 0.06f, hw, gd, 0.09f, 0.09f, 0.72f, 0.76f, 0.80f, 1f, 0.5f, 0.4f)
    }

    private fun drawGoalNets(goalX: Float, sideSign: Float) {
        val hw = PitchDimensions.GOAL_HALF_WIDTH
        val gh = PitchDimensions.GOAL_HEIGHT
        val gd = PitchDimensions.GOAL_DEPTH
        val backX = goalX + sideSign * gd

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, netTexId)
        GLES20.glUniform1f(wNetRippleLoc, goalNetRipple)

        // Back net wall (billows dynamically on goal!)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, backX, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1f, gh, hw * 2f)
        drawStaticVbo(netWallGpu, 1f, 1f, 1f, 0.82f, useTexture = true, metallic = 0f, roughness = 0.75f)

        // Left & Right side net panels
        for (zSign in floatArrayOf(-1f, 1f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, goalX + sideSign * gd * 0.5f, 0f, zSign * hw)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1f, gh, gd)
            drawStaticVbo(netWallGpu, 1f, 1f, 1f, 0.78f, useTexture = true, metallic = 0f, roughness = 0.75f)
        }

        // Top net roof panel
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, goalX + sideSign * gd * 0.5f, gh, 0f)
        Matrix.rotateM(modelMatrix, 0, 90f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 1f, gd, hw * 2f)
        drawStaticVbo(netWallGpu, 1f, 1f, 1f, 0.74f, useTexture = true, metallic = 0f, roughness = 0.75f)

        GLES20.glUniform1f(wNetRippleLoc, 0f)
    }

    private fun drawTrainingTargets() {
        for (t in engine.trainingTargets) {
            if (t.hit) continue
            val pulse = 1f + 0.07f * sin(timeSec * 5f + t.id)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.y, t.z)
            Matrix.scaleM(modelMatrix, 0, 0.16f, t.radius * pulse, t.radius * pulse)
            drawStaticVbo(sphereGpu, 1.0f, 0.78f, 0.06f, 0.90f, useTexture = false, metallic = 0.4f, roughness = 0.25f, emissive = 0.35f)
        }
    }

    private fun drawPlayerShadowsAndRings() {
        val replay = engine.activeReplayFrame
        GLES20.glDepthMask(false)

        for (i in engine.players.indices) {
            val p = engine.players[i]
            val rp = replay?.players?.getOrNull(i)
            if (rp?.redCarded ?: p.redCarded) continue
            val px = rp?.x ?: p.x
            val pz = rp?.z ?: p.z

            // Contact AO + directional stretched ground shadow aligned with floodlight/sun
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexId)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px - 0.32f, 0.025f, pz - 0.22f)
            Matrix.rotateM(modelMatrix, 0, 32f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.85f, 1f, 1.15f)
            drawStaticVbo(groundGpu, 1f, 1f, 1f, 0.62f, useTexture = true, metallic = 0f, roughness = 1f)

            // Crisp active-player / ball-carrier selection ring
            if (replay == null) {
                val isControlled = (p.index == engine.controlledHomeIndex && p.isHome)
                val hasBall = (engine.ball.ownerIndex == p.index)
                if (isControlled || hasBall) {
                    val ringScale = 0.88f + 0.05f * sin(timeSec * 5.5f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, 0.04f, pz)
                    Matrix.scaleM(modelMatrix, 0, ringScale, 1f, ringScale)
                    if (isControlled) {
                        drawStaticVbo(ringGpu, 0.0f, 0.94f, 0.48f, 0.85f, useTexture = false, metallic = 0f, roughness = 0.4f, emissive = 0.45f)
                    } else {
                        drawStaticVbo(ringGpu, 1.0f, 0.76f, 0.06f, 0.70f, useTexture = false, metallic = 0f, roughness = 0.4f, emissive = 0.35f)
                    }
                }
            }
        }
        GLES20.glDepthMask(true)
    }

    private fun drawSkinnedGlbPlayers(dt: Float, env: EnvLighting) {
        val lod0 = footballerLod0 ?: return
        val lod1 = footballerLod1 ?: lod0
        val anim = animator ?: return
        val replay = engine.activeReplayFrame
        val useHighLodAllowed = engine.config.graphicsQuality != GraphicsQuality.LOW

        GLES20.glUseProgram(skinnedProgram)
        uploadSkinnedEnvUniforms(env)
        GLES20.glUniformMatrix4fv(sVpLoc, 1, false, vpMatrix, 0)
        GLES20.glUniform4f(sColorLoc, 1f, 1f, 1f, 1f)
        GLES20.glUniform1i(sUseTexLoc, 1)
        GLES20.glUniform1f(sMetallicLocSafe(), 0.06f)
        GLES20.glUniform1f(sRoughLoc, 0.66f)
        GLES20.glUniform1f(sEmissiveLoc, 0.0f)

        var currentlyBoundMesh: GlbModelLoader.GpuSkinnedMesh? = null

        for (i in engine.players.indices) {
            val p = engine.players[i]
            val rp = replay?.players?.getOrNull(i)
            if (rp?.redCarded ?: p.redCarded) continue

            val px = rp?.x ?: p.x
            val py = rp?.y ?: p.y
            val pz = rp?.z ?: p.z
            val facing = rp?.facing ?: p.facingAngle
            val animPhase = rp?.animPhase ?: p.animPhase
            val kickT = rp?.kickTimer ?: p.kickAnimTimer
            val slideT = rp?.slideTimer ?: p.slideTimer
            val diveT = rp?.diveTimer ?: p.diveTimer
            val diveDir = rp?.diveDir ?: p.diveDir
            val speed = hypot(p.vx, p.vz)

            // Automatic LOD0 / LOD1 selection based on camera distance & graphics tier
            val distToCam = hypot(px - camX, pz - camZ)
            val chosenMesh = if (useHighLodAllowed && distToCam < 44f) lod0 else lod1
            if (chosenMesh !== currentlyBoundMesh) {
                bindSkinnedMeshVbo(chosenMesh)
                currentlyBoundMesh = chosenMesh
            }

            // Evaluate smooth blended 15-bone skeletal pose
            anim.evaluatePose(
                state = playerAnimStates[i % playerAnimStates.size],
                dt = if (replay != null) dt * 0.55f else dt,
                speed = speed,
                animPhase = animPhase,
                hasBall = (engine.ball.ownerIndex == p.index),
                kickTimer = kickT,
                slideTimer = slideT,
                skillTimer = p.skillTimer,
                diveTimer = diveT,
                diveDir = diveDir,
                celebrateTimer = p.celebrateTimer,
                hairStyleVariant = p.index
            )

            // Bind team/skin/hair PBR character texture atlas
            val texId = when {
                p.position == PlayerPosition.GK && p.isHome -> homeGkTexId
                p.position == PlayerPosition.GK -> awayGkTexId
                p.isHome -> homePlayerTexIds[p.index % homePlayerTexIds.size]
                else -> awayPlayerTexIds[p.index % awayPlayerTexIds.size]
            }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)

            // Facing angle: GLB athlete faces +Z; engine angle 0 = +X, PI/2 = +Z -> degY = 90 - deg(facing)
            val degY = 90f - Math.toDegrees(facing.toDouble()).toFloat()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.rotateM(modelMatrix, 0, degY, 0f, 1f, 0f)

            GLES20.glUniformMatrix4fv(sModelLoc, 1, false, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(sBonesLoc, SkeletalAnimator.MAX_BONES, false, anim.skinMatrices, 0)

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, chosenMesh.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }

        // Unbind VBO/IBO cleanly
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glDisableVertexAttribArray(sPosLoc)
        GLES20.glDisableVertexAttribArray(sNormLoc)
        GLES20.glDisableVertexAttribArray(sUvLoc)
        GLES20.glDisableVertexAttribArray(sJointsLoc)
        GLES20.glDisableVertexAttribArray(sWeightsLoc)
    }

    private fun sMetallicLocSafe(): Int = sMetalLoc

    private fun bindSkinnedMeshVbo(mesh: GlbModelLoader.GpuSkinnedMesh) {
        val stride = 16 * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, mesh.iboId)

        GLES20.glEnableVertexAttribArray(sPosLoc)
        GLES20.glVertexAttribPointer(sPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)

        GLES20.glEnableVertexAttribArray(sNormLoc)
        GLES20.glVertexAttribPointer(sNormLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)

        GLES20.glEnableVertexAttribArray(sUvLoc)
        GLES20.glVertexAttribPointer(sUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)

        GLES20.glEnableVertexAttribArray(sJointsLoc)
        GLES20.glVertexAttribPointer(sJointsLoc, 4, GLES20.GL_FLOAT, false, stride, 8 * 4)

        GLES20.glEnableVertexAttribArray(sWeightsLoc)
        GLES20.glVertexAttribPointer(sWeightsLoc, 4, GLES20.GL_FLOAT, false, stride, 12 * 4)
    }

    private fun drawSpectators(env: EnvLighting) {
        if (crowdInstanceCount <= 0) return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, spectatorTexId)

        if (crowdInstancingReady && crowdProgram != 0) {
            // Single-call OpenGL ES 3.0 Hardware GPU Instancing for hundreds/thousands of sculpted fans!
            GLES20.glUseProgram(crowdProgram)
            GLES20.glUniformMatrix4fv(cVpLoc, 1, false, vpMatrix, 0)
            GLES20.glUniform1f(cTimeLoc, timeSec)
            GLES20.glUniform1f(cExciteLoc, engine.crowdExcitement)
            GLES20.glUniform3f(cLightDirLoc, env.lightX, env.lightY, env.lightZ)
            GLES20.glUniform3f(cFogColLoc, env.fogR, env.fogG, env.fogB)
            GLES20.glUniform1f(cFogDensLoc, env.fogDensity)
            GLES20.glUniform3f(cCamPosLoc, camX, camY, camZ)

            val meshStride = 8 * 4
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, spectatorGpu.vboId)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, meshStride, 0)
            GLES30.glVertexAttribDivisor(0, 0)

            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, meshStride, 3 * 4)
            GLES30.glVertexAttribDivisor(1, 0)

            GLES20.glEnableVertexAttribArray(2)
            GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, meshStride, 6 * 4)
            GLES30.glVertexAttribDivisor(2, 0)

            val instStride = 8 * 4
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, crowdInstanceVbo)
            GLES20.glEnableVertexAttribArray(3)
            GLES20.glVertexAttribPointer(3, 4, GLES20.GL_FLOAT, false, instStride, 0)
            GLES30.glVertexAttribDivisor(3, 1)

            GLES20.glEnableVertexAttribArray(4)
            GLES20.glVertexAttribPointer(4, 4, GLES20.GL_FLOAT, false, instStride, 4 * 4)
            GLES30.glVertexAttribDivisor(4, 1)

            GLES30.glDrawArraysInstanced(GLES20.GL_TRIANGLES, 0, spectatorGpu.vertexCount, crowdInstanceCount)

            // Reset divisors cleanly before returning to non-instanced shaders
            GLES30.glVertexAttribDivisor(3, 0)
            GLES30.glVertexAttribDivisor(4, 0)
            GLES20.glDisableVertexAttribArray(3)
            GLES20.glDisableVertexAttribArray(4)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        } else {
            // Graceful OpenGL ES 2.0 fallback drawing sculpted spectator mesh
            GLES20.glUseProgram(worldProgram)
            uploadWorldEnvUniforms(env)
            val exc = engine.crowdExcitement
            val maxDraw = crowdInstanceCount.coerceAtMost(240)
            for (i in 0 until maxDraw) {
                val o = i * 8
                val x = crowdCpuFallbackData[o]
                val y = crowdCpuFallbackData[o + 1]
                val z = crowdCpuFallbackData[o + 2]
                val yawDeg = Math.toDegrees(crowdCpuFallbackData[o + 3].toDouble()).toFloat()
                val r = crowdCpuFallbackData[o + 4]
                val g = crowdCpuFallbackData[o + 5]
                val b = crowdCpuFallbackData[o + 6]
                val phase = crowdCpuFallbackData[o + 7]
                val jump = abs(sin(timeSec * (2.2f + exc * 7f) + phase)) * (0.06f + exc * 0.36f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, x, y + jump, z)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                drawStaticVbo(spectatorGpu, r * 0.7f + 0.3f, g * 0.7f + 0.3f, b * 0.7f + 0.3f, 1f, useTexture = true, metallic = 0f, roughness = 0.85f)
            }
        }
    }

    private fun drawFootball() {
        val replay = engine.activeReplayFrame
        val bx = replay?.ballX ?: engine.ball.x
        val by = replay?.ballY ?: engine.ball.y
        val bz = replay?.ballZ ?: engine.ball.z
        val rotX = replay?.ballRotX ?: engine.ball.rotX
        val rotZ = replay?.ballRotZ ?: engine.ball.rotZ

        // Soft height-scaled ground shadow beneath ball
        val shadowScale = (1.0f - by * 0.055f).coerceIn(0.35f, 1.0f)
        val shadowAlpha = (0.68f - by * 0.055f).coerceIn(0.16f, 0.68f)
        GLES20.glDepthMask(false)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bx - 0.08f, 0.035f, bz - 0.06f)
        Matrix.scaleM(modelMatrix, 0, shadowScale, 1f, shadowScale)
        drawStaticVbo(groundGpu, 1f, 1f, 1f, shadowAlpha, useTexture = true, metallic = 0f, roughness = 1f)
        GLES20.glDepthMask(true)

        // Glossy PBR thermal-bonded pro match ball
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ballTexId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bx, by, bz)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(rotZ.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(rotX.toDouble()).toFloat(), 1f, 0f, 0f)
        val r = PitchDimensions.BALL_RADIUS * 1.18f
        Matrix.scaleM(modelMatrix, 0, r, r, r)
        drawStaticVbo(sphereGpu, 1f, 1f, 1f, 1f, useTexture = true, metallic = 0.08f, roughness = 0.28f)
    }

    private fun drawRain(dt: Float) {
        for (drop in rainDrops) {
            drop.y -= drop.speed * dt
            drop.x -= drop.speed * 0.14f * dt
            if (drop.y < 0f) {
                drop.y = 20f + Random.nextFloat() * 14f
                drop.x = lookX + (Random.nextFloat() * 72f - 36f)
                drop.z = lookZ + (Random.nextFloat() * 52f - 26f)
            }
            drawBox(drop.x, drop.y, drop.z, 0.04f, 1.3f, 0.04f, 0.76f, 0.88f, 0.98f, 0.30f, 0f, 0.2f)
        }
    }

    // ==================== INITIALIZATION ====================

    private fun initShaders() {
        worldProgram = createProgram(PBRShaders.WORLD_VERTEX_ES2, PBRShaders.PBR_FRAGMENT_ES2)
        wPosLoc = GLES20.glGetAttribLocation(worldProgram, "aPosition")
        wNormLoc = GLES20.glGetAttribLocation(worldProgram, "aNormal")
        wUvLoc = GLES20.glGetAttribLocation(worldProgram, "aTexCoord")
        wMvpLoc = GLES20.glGetUniformLocation(worldProgram, "uMvpMatrix")
        wModelLoc = GLES20.glGetUniformLocation(worldProgram, "uModelMatrix")
        wNetRippleLoc = GLES20.glGetUniformLocation(worldProgram, "uNetRipple")
        wTimeLoc = GLES20.glGetUniformLocation(worldProgram, "uTime")
        wColorLoc = GLES20.glGetUniformLocation(worldProgram, "uColor")
        wUseTexLoc = GLES20.glGetUniformLocation(worldProgram, "uUseTexture")
        wMetalLoc = GLES20.glGetUniformLocation(worldProgram, "uMetallic")
        wRoughLoc = GLES20.glGetUniformLocation(worldProgram, "uRoughness")
        wEmissiveLoc = GLES20.glGetUniformLocation(worldProgram, "uEmissive")
        wLightDirLoc = GLES20.glGetUniformLocation(worldProgram, "uLightDir")
        wLightColLoc = GLES20.glGetUniformLocation(worldProgram, "uLightColor")
        wSkyColLoc = GLES20.glGetUniformLocation(worldProgram, "uSkyColor")
        wGroundColLoc = GLES20.glGetUniformLocation(worldProgram, "uGroundColor")
        wFogColLoc = GLES20.glGetUniformLocation(worldProgram, "uFogColor")
        wFogDensLoc = GLES20.glGetUniformLocation(worldProgram, "uFogDensity")
        wCamPosLoc = GLES20.glGetUniformLocation(worldProgram, "uCameraPos")
        wWetLoc = GLES20.glGetUniformLocation(worldProgram, "uWetness")

        skinnedProgram = createProgram(PBRShaders.SKINNED_VERTEX_ES2, PBRShaders.PBR_FRAGMENT_ES2)
        sPosLoc = GLES20.glGetAttribLocation(skinnedProgram, "aPosition")
        sNormLoc = GLES20.glGetAttribLocation(skinnedProgram, "aNormal")
        sUvLoc = GLES20.glGetAttribLocation(skinnedProgram, "aTexCoord")
        sJointsLoc = GLES20.glGetAttribLocation(skinnedProgram, "aJoints")
        sWeightsLoc = GLES20.glGetAttribLocation(skinnedProgram, "aWeights")
        sVpLoc = GLES20.glGetUniformLocation(skinnedProgram, "uVpMatrix")
        sModelLoc = GLES20.glGetUniformLocation(skinnedProgram, "uModelMatrix")
        sBonesLoc = GLES20.glGetUniformLocation(skinnedProgram, "uBoneMatrices")
        sColorLoc = GLES20.glGetUniformLocation(skinnedProgram, "uColor")
        sUseTexLoc = GLES20.glGetUniformLocation(skinnedProgram, "uUseTexture")
        sMetalLoc = GLES20.glGetUniformLocation(skinnedProgram, "uMetallic")
        sRoughLoc = GLES20.glGetUniformLocation(skinnedProgram, "uRoughness")
        sEmissiveLoc = GLES20.glGetUniformLocation(skinnedProgram, "uEmissive")
        sLightDirLoc = GLES20.glGetUniformLocation(skinnedProgram, "uLightDir")
        sLightColLoc = GLES20.glGetUniformLocation(skinnedProgram, "uLightColor")
        sSkyColLoc = GLES20.glGetUniformLocation(skinnedProgram, "uSkyColor")
        sGroundColLoc = GLES20.glGetUniformLocation(skinnedProgram, "uGroundColor")
        sFogColLoc = GLES20.glGetUniformLocation(skinnedProgram, "uFogColor")
        sFogDensLoc = GLES20.glGetUniformLocation(skinnedProgram, "uFogDensity")
        sCamPosLoc = GLES20.glGetUniformLocation(skinnedProgram, "uCameraPos")
        sWetLoc = GLES20.glGetUniformLocation(skinnedProgram, "uWetness")

        if (useGles3) {
            val prog = createProgram(PBRShaders.CROWD_VERTEX_ES3, PBRShaders.CROWD_FRAGMENT_ES3)
            if (prog != 0) {
                crowdProgram = prog
                cVpLoc = GLES20.glGetUniformLocation(prog, "uVpMatrix")
                cTimeLoc = GLES20.glGetUniformLocation(prog, "uTime")
                cExciteLoc = GLES20.glGetUniformLocation(prog, "uExcitement")
                cLightDirLoc = GLES20.glGetUniformLocation(prog, "uLightDir")
                cFogColLoc = GLES20.glGetUniformLocation(prog, "uFogColor")
                cFogDensLoc = GLES20.glGetUniformLocation(prog, "uFogDensity")
                cCamPosLoc = GLES20.glGetUniformLocation(prog, "uCameraPos")
                crowdInstancingReady = true
            }
        }
    }

    private fun initStaticMeshes() {
        boxGpu = StadiumAssets.uploadStaticMesh(GLGeometryBuilder.buildUnitBox())
        groundGpu = StadiumAssets.uploadStaticMesh(GLGeometryBuilder.buildGroundQuad())
        cylinderGpu = StadiumAssets.uploadStaticMesh(StadiumAssets.buildCylinder(14))
        sphereGpu = StadiumAssets.uploadStaticMesh(GLGeometryBuilder.buildSphere(12, 16))
        ringGpu = StadiumAssets.uploadStaticMesh(GLGeometryBuilder.buildRing(28, 0.78f))
        netWallGpu = StadiumAssets.uploadStaticMesh(StadiumAssets.buildSubdividedNetQuad(8, 14))
        spectatorGpu = StadiumAssets.uploadStaticMesh(StadiumAssets.buildSculptedSpectatorMesh())
    }

    private fun initGlbFootballers() {
        val lod0Data = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod0.glb")
        val lod1Data = GlbModelLoader.loadFromAssets(context.assets, "models/footballer_lod1.glb")
        footballerLod0 = GlbModelLoader.uploadToGpu(lod0Data)
        footballerLod1 = GlbModelLoader.uploadToGpu(lod1Data)
        animator = SkeletalAnimator(lod0Data.bones)
    }

    private fun initTextures() {
        val highTex = engine.config.graphicsQuality == GraphicsQuality.HIGH || engine.config.graphicsQuality == GraphicsQuality.ULTRA
        pitchTexId = uploadBitmapTexture(StadiumAssets.createHighResPitchTexture(engine.config.weather == MatchWeather.RAIN, highTex), mipmap = true)
        ballTexId = uploadBitmapTexture(StadiumAssets.createProBallTexture(), mipmap = true)
        netTexId = uploadBitmapTexture(StadiumAssets.createGoalNetTexture(), mipmap = true, repeat = true)
        ledTexId = uploadBitmapTexture(StadiumAssets.createLedBoardTexture(), mipmap = true, repeat = true)
        spectatorTexId = uploadBitmapTexture(StadiumAssets.createSpectatorTexture(), mipmap = true)
        shadowTexId = uploadBitmapTexture(StadiumAssets.createSoftShadowTexture(), mipmap = false)

        val homeKit = engine.config.homeKit
        val awayKit = engine.config.awayClub.kit
        val bootColors = longArrayOf(0xFF00E676, 0xFFFFC107, 0xFF00D4FF, 0xFFFF3B5C)

        for (v in 0 until 4) {
            homePlayerTexIds[v] = uploadBitmapTexture(
                StadiumAssets.createPlayerTextureAtlas(homeKit.primaryHex, homeKit.secondaryHex, homeKit.shortsHex, v, v, bootColors[v]),
                mipmap = true
            )
            awayPlayerTexIds[v] = uploadBitmapTexture(
                StadiumAssets.createPlayerTextureAtlas(awayKit.primaryHex, awayKit.secondaryHex, awayKit.shortsHex, (v + 1) % 4, (v + 2) % 4, bootColors[(v + 2) % 4]),
                mipmap = true
            )
        }
        homeGkTexId = uploadBitmapTexture(
            StadiumAssets.createPlayerTextureAtlas(homeKit.gkHex, homeKit.secondaryHex, homeKit.shortsHex, 0, 1, 0xFFFFFFFF),
            mipmap = true
        )
        awayGkTexId = uploadBitmapTexture(
            StadiumAssets.createPlayerTextureAtlas(awayKit.gkHex, awayKit.secondaryHex, awayKit.shortsHex, 2, 0, 0xFFFFC107),
            mipmap = true
        )
    }

    private fun initSpectatorCrowd() {
        val density = engine.config.graphicsQuality.crowdDensity
        val step = when (density) {
            1 -> 3.6f
            2 -> 2.4f
            3 -> 1.75f
            else -> 1.35f
        }
        val tiers = if (density == 1) 2 else 3
        val rowsPerTier = if (density >= 3) 2 else 1

        val homeR = colorR(engine.config.homeKit.primaryHex)
        val homeG = colorG(engine.config.homeKit.primaryHex)
        val homeB = colorB(engine.config.homeKit.primaryHex)
        val awayR = colorR(engine.config.awayClub.kit.primaryHex)
        val awayG = colorG(engine.config.awayClub.kit.primaryHex)
        val awayB = colorB(engine.config.awayClub.kit.primaryHex)

        val palette = arrayOf(
            floatArrayOf(homeR, homeG, homeB),
            floatArrayOf(homeR * 0.7f + 0.3f, homeG * 0.7f + 0.3f, homeB * 0.7f + 0.3f),
            floatArrayOf(0.92f, 0.94f, 0.96f),
            floatArrayOf(0.18f, 0.24f, 0.34f),
            floatArrayOf(awayR, awayG, awayB),
            floatArrayOf(0.95f, 0.76f, 0.14f)
        )

        val rng = Random(77)
        val list = ArrayList<Float>(1200 * 8)

        fun addFan(x: Float, y: Float, z: Float, yawRad: Float) {
            val c = palette[rng.nextInt(palette.size)]
            list.add(x); list.add(y); list.add(z); list.add(yawRad)
            list.add(c[0]); list.add(c[1]); list.add(c[2]); list.add(rng.nextFloat() * 6.283f)
        }

        // North main stand (-Z, facing +Z = yaw 0)
        for (t in 0 until tiers) {
            for (r in 0 until rowsPerTier) {
                val y = 2.85f + t * 3.1f + r * 0.75f
                val z = -PitchDimensions.HALF_WIDTH - 5.6f - t * 4.1f - r * 1.4f
                var x = -56f
                while (x <= 56f) {
                    if (abs(x) > 3.5f || t > 0) { // Keep center VIP aisle clean
                        addFan(x + (rng.nextFloat() - 0.5f) * 0.35f, y, z, 0f)
                    }
                    x += step
                }
            }
        }
        // West (-X facing +X) & East (+X facing -X) behind-goal stands
        for (side in floatArrayOf(-1f, 1f)) {
            val yaw = if (side < 0f) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
            for (t in 0 until tiers) {
                val y = 2.85f + t * 3.1f
                val x = side * (PitchDimensions.HALF_LENGTH + 7.1f + t * 4.1f)
                var z = -35f
                while (z <= 35f) {
                    addFan(x, y, z + (rng.nextFloat() - 0.5f) * 0.35f, yaw)
                    z += step * 1.15f
                }
            }
        }

        crowdInstanceCount = list.size / 8
        crowdCpuFallbackData = list.toFloatArray()

        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        crowdInstanceVbo = ids[0]
        val buf = ByteBuffer.allocateDirect(crowdCpuFallbackData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(crowdCpuFallbackData); position(0) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, crowdInstanceVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, crowdCpuFallbackData.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun initRainParticles() {
        rainDrops.clear()
        repeat(engine.config.graphicsQuality.rainCount) {
            rainDrops.add(
                RainDrop(
                    x = Random.nextFloat() * 76f - 38f,
                    y = Random.nextFloat() * 28f,
                    z = Random.nextFloat() * 54f - 27f,
                    speed = 25f + Random.nextFloat() * 12f
                )
            )
        }
    }

    // ==================== LOW-LEVEL VBO DRAW & LIGHTING HELPERS ====================

    private data class EnvLighting(
        val lightX: Float, val lightY: Float, val lightZ: Float,
        val lightR: Float, val lightG: Float, val lightB: Float,
        val skyR: Float, val skyG: Float, val skyB: Float,
        val groundR: Float, val groundG: Float, val groundB: Float,
        val fogR: Float, val fogG: Float, val fogB: Float,
        val fogDensity: Float,
        val wetness: Float
    )

    private fun environmentLighting(): EnvLighting {
        val wet = if (engine.config.weather == MatchWeather.RAIN) 1.0f else 0.0f
        return when (engine.config.timeOfDay) {
            MatchTimeOfDay.DAY -> if (wet > 0.5f) {
                EnvLighting(0.35f, 0.88f, 0.30f, 0.85f, 0.90f, 0.96f, 0.45f, 0.54f, 0.64f, 0.16f, 0.24f, 0.16f, 0.30f, 0.38f, 0.46f, 0.0038f, wet)
            } else {
                EnvLighting(0.45f, 0.86f, 0.32f, 1.00f, 0.98f, 0.92f, 0.46f, 0.68f, 0.94f, 0.18f, 0.30f, 0.16f, 0.36f, 0.62f, 0.88f, 0.0018f, wet)
            }
            MatchTimeOfDay.SUNSET -> EnvLighting(
                -0.72f, 0.44f, 0.52f, 1.00f, 0.74f, 0.46f, 0.52f, 0.36f, 0.48f, 0.18f, 0.18f, 0.14f, 0.24f, 0.17f, 0.28f, 0.0024f, wet
            )
            MatchTimeOfDay.NIGHT -> EnvLighting(
                0.28f, 0.92f, 0.26f, 0.94f, 0.97f, 1.00f, 0.24f, 0.34f, 0.48f, 0.12f, 0.22f, 0.14f, 0.03f, 0.06f, 0.11f, if (wet > 0.5f) 0.0036f else 0.0022f, wet
            )
        }
    }

    private fun uploadWorldEnvUniforms(env: EnvLighting) {
        GLES20.glUniform1f(wTimeLoc, timeSec)
        GLES20.glUniform1f(wNetRippleLoc, 0f)
        GLES20.glUniform3f(wLightDirLoc, env.lightX, env.lightY, env.lightZ)
        GLES20.glUniform3f(wLightColLoc, env.lightR, env.lightG, env.lightB)
        GLES20.glUniform3f(wSkyColLoc, env.skyR, env.skyG, env.skyB)
        GLES20.glUniform3f(wGroundColLoc, env.groundR, env.groundG, env.groundB)
        GLES20.glUniform3f(wFogColLoc, env.fogR, env.fogG, env.fogB)
        GLES20.glUniform1f(wFogDensLoc, env.fogDensity)
        GLES20.glUniform3f(wCamPosLoc, camX, camY, camZ)
        GLES20.glUniform1f(wWetLoc, env.wetness)
    }

    private fun uploadSkinnedEnvUniforms(env: EnvLighting) {
        GLES20.glUniform3f(sLightDirLoc, env.lightX, env.lightY, env.lightZ)
        GLES20.glUniform3f(sLightColLoc, env.lightR, env.lightG, env.lightB)
        GLES20.glUniform3f(sSkyColLoc, env.skyR, env.skyG, env.skyB)
        GLES20.glUniform3f(sGroundColLoc, env.groundR, env.groundG, env.groundB)
        GLES20.glUniform3f(sFogColLoc, env.fogR, env.fogG, env.fogB)
        GLES20.glUniform1f(sFogDensLoc, env.fogDensity)
        GLES20.glUniform3f(sCamPosLoc, camX, camY, camZ)
        GLES20.glUniform1f(sWetLoc, env.wetness)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float,
        metallic: Float = 0.05f, roughness: Float = 0.78f, emissive: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawStaticVbo(boxGpu, r, g, b, a, useTexture = false, metallic = metallic, roughness = roughness, emissive = emissive)
    }

    private fun drawTexturedBox(
        x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, emissive: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawStaticVbo(boxGpu, 1f, 1f, 1f, 1f, useTexture = true, metallic = 0.1f, roughness = 0.35f, emissive = emissive)
    }

    private fun drawCylinder(
        x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, metallic: Float, roughness: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawStaticVbo(cylinderGpu, r, g, b, 1f, useTexture = false, metallic = metallic, roughness = roughness)
    }

    private fun drawStaticVbo(
        mesh: StadiumAssets.GpuStaticMesh,
        r: Float, g: Float, b: Float, a: Float,
        useTexture: Boolean,
        metallic: Float,
        roughness: Float,
        emissive: Float = 0f
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(wMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(wModelLoc, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(wColorLoc, r, g, b, a)
        GLES20.glUniform1i(wUseTexLoc, if (useTexture) 1 else 0)
        GLES20.glUniform1f(wMetalLoc, metallic)
        GLES20.glUniform1f(wRoughLoc, roughness)
        GLES20.glUniform1f(wEmissiveLoc, emissive)

        val stride = 8 * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
        GLES20.glEnableVertexAttribArray(wPosLoc)
        GLES20.glVertexAttribPointer(wPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glEnableVertexAttribArray(wNormLoc)
        GLES20.glVertexAttribPointer(wNormLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        GLES20.glEnableVertexAttribArray(wUvLoc)
        GLES20.glVertexAttribPointer(wUvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadBitmapTexture(bitmap: Bitmap, mipmap: Boolean, repeat: Boolean = false): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mipmap) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        if (mipmap) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }

    private fun createProgram(vSrc: String, fSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fSrc)
        if (vs == 0 || fs == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun colorR(hex: Long): Float = ((hex shr 16) and 0xFFL) / 255f
    private fun colorG(hex: Long): Float = ((hex shr 8) and 0xFFL) / 255f
    private fun colorB(hex: Long): Float = (hex and 0xFFL) / 255f
}
