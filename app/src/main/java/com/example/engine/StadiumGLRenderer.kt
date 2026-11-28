package com.example.engine

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.data.CameraMode
import com.example.data.MatchTimeOfDay
import com.example.data.MatchWeather
import com.example.data.PlayerPosition
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-accelerated OpenGL ES 2.0 3D Stadium, Animated 11v11 Player, Crowd, Weather, and Broadcast Camera Renderer.
 */
class StadiumGLRenderer(
    private val engine: FootballEngine,
    @Volatile var cameraMode: CameraMode
) : GLSurfaceView.Renderer {

    private var program = 0
    private var aPositionLoc = 0
    private var aNormalLoc = 0
    private var aTexCoordLoc = 0
    private var uMvpLoc = 0
    private var uModelLoc = 0
    private var uColorLoc = 0
    private var uUseTextureLoc = 0
    private var uLightDirLoc = 0
    private var uAmbientLoc = 0
    private var uFogColorLoc = 0
    private var uFogDensityLoc = 0
    private var uCameraPosLoc = 0

    private lateinit var boxMesh: GLGeometryBuilder.Mesh
    private lateinit var groundMesh: GLGeometryBuilder.Mesh
    private lateinit var discMesh: GLGeometryBuilder.Mesh
    private lateinit var ringMesh: GLGeometryBuilder.Mesh
    private lateinit var sphereMesh: GLGeometryBuilder.Mesh

    private var pitchTexId = 0
    private var ballTexId = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Smooth spring-damped camera state
    private var camX = 0f
    private var camY = 26f
    private var camZ = 42f
    private var lookX = 0f
    private var lookY = 0f
    private var lookZ = 0f
    private var timeSec = 0f
    private var lastFrameNano = 0L

    // Pre-generated rain drops & stadium crowd seats
    private data class RainDrop(var x: Float, var y: Float, var z: Float, val speed: Float)
    private val rainDrops = mutableListOf<RainDrop>()

    private data class CrowdBlock(val x: Float, val y: Float, val z: Float, val r: Float, val g: Float, val b: Float, val phase: Float)
    private val crowdBlocks = mutableListOf<CrowdBlock>()

    private val skinColors = arrayOf(
        floatArrayOf(0.92f, 0.74f, 0.59f),
        floatArrayOf(0.76f, 0.56f, 0.40f),
        floatArrayOf(0.54f, 0.36f, 0.24f),
        floatArrayOf(0.84f, 0.66f, 0.50f)
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = createShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(program, "aNormal")
        aTexCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord")
        uMvpLoc = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        uModelLoc = GLES20.glGetUniformLocation(program, "uModelMatrix")
        uColorLoc = GLES20.glGetUniformLocation(program, "uColor")
        uUseTextureLoc = GLES20.glGetUniformLocation(program, "uUseTexture")
        uLightDirLoc = GLES20.glGetUniformLocation(program, "uLightDir")
        uAmbientLoc = GLES20.glGetUniformLocation(program, "uAmbient")
        uFogColorLoc = GLES20.glGetUniformLocation(program, "uFogColor")
        uFogDensityLoc = GLES20.glGetUniformLocation(program, "uFogDensity")
        uCameraPosLoc = GLES20.glGetUniformLocation(program, "uCameraPos")

        boxMesh = GLGeometryBuilder.buildUnitBox()
        groundMesh = GLGeometryBuilder.buildGroundQuad()
        discMesh = GLGeometryBuilder.buildDisc(18)
        ringMesh = GLGeometryBuilder.buildRing(24, 0.72f)
        sphereMesh = GLGeometryBuilder.buildSphere(10, 14)

        val pitchBmp = GLGeometryBuilder.createPitchTextureBitmap(engine.config.weather == MatchWeather.RAIN)
        pitchTexId = uploadTexture(pitchBmp)
        pitchBmp.recycle()

        val ballBmp = GLGeometryBuilder.createBallTextureBitmap()
        ballTexId = uploadTexture(ballBmp)
        ballBmp.recycle()

        buildStadiumCrowd()
        buildRainParticles()
        lastFrameNano = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 1.0f, 260f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = ((now - lastFrameNano) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNano = now
        timeSec += rawDt

        // Frame pacing for configured FPS target (30 / 60 / 90 / 120)
        val targetFrameMs = (1000L / engine.config.targetFps.fps.coerceIn(30, 120))
        val frameStartMs = System.currentTimeMillis()

        // Step the real-time 3D football physics & AI
        engine.step(rawDt)

        val sky = skyColors()
        GLES20.glClearColor(sky[0], sky[1], sky[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        updateCamera(rawDt)
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Upload lighting & atmospheric fog uniforms
        val lightDir = when (engine.config.timeOfDay) {
            MatchTimeOfDay.DAY -> floatArrayOf(0.45f, 0.85f, 0.35f)
            MatchTimeOfDay.SUNSET -> floatArrayOf(-0.75f, 0.42f, 0.50f)
            MatchTimeOfDay.NIGHT -> floatArrayOf(0.25f, 0.92f, 0.28f)
        }
        val ambient = when (engine.config.timeOfDay) {
            MatchTimeOfDay.DAY -> 0.58f
            MatchTimeOfDay.SUNSET -> 0.46f
            MatchTimeOfDay.NIGHT -> 0.42f
        }
        GLES20.glUniform3f(uLightDirLoc, lightDir[0], lightDir[1], lightDir[2])
        GLES20.glUniform1f(uAmbientLoc, ambient)
        GLES20.glUniform3f(uFogColorLoc, sky[0], sky[1], sky[2])
        GLES20.glUniform1f(uFogDensityLoc, if (engine.config.weather == MatchWeather.RAIN) 0.0046f else 0.0024f)
        GLES20.glUniform3f(uCameraPosLoc, camX, camY, camZ)

        // 1. Lush Textured 3D Stadium Pitch
        drawPitch()

        // 2. Stadium Architecture: Perimeter LED Ad-Boards, 4 Tiered Stands, Roofs, Animated Crowd, 4 Floodlight Towers
        drawStadiumArchitecture()

        // 3. 3D Goals with White Posts, Crossbars & Semi-Transparent Nets
        drawGoal(-PitchDimensions.HALF_LENGTH, -1f)
        drawGoal(PitchDimensions.HALF_LENGTH, 1f)

        // 4. Training Targets (if in Training Arena)
        if (engine.config.mode == com.example.data.GameMode.TRAINING_ARENA) {
            drawTrainingTargets()
        }

        // 5. All 22 Articulated 3D Players (or Replay Snapshot poses!)
        drawAllPlayers()

        // 6. 3D Football + Dynamic Height-Scaled Ground Shadow
        drawFootball()

        // 7. Dynamic 3D Rain Particles (when Weather == RAIN)
        if (engine.config.weather == MatchWeather.RAIN) {
            drawRain(rawDt)
        }

        // Respect target FPS cap cleanly for 30 FPS battery saver mode
        val elapsedMs = System.currentTimeMillis() - frameStartMs
        if (engine.config.targetFps.fps < 60 && elapsedMs < targetFrameMs) {
            try {
                Thread.sleep((targetFrameMs - elapsedMs).coerceAtMost(33L))
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun updateCamera(dt: Float) {
        val replay = engine.activeReplayFrame
        val bx = replay?.ballX ?: engine.ball.x
        val by = replay?.ballY ?: engine.ball.y
        val bz = replay?.ballZ ?: engine.ball.z

        var desiredX: Float
        var desiredY: Float
        var desiredZ: Float
        var desiredLookX = bx
        var desiredLookY = 0.6f
        var desiredLookZ = bz

        when (engine.phase) {
            MatchPhase.STADIUM_INTRO -> {
                val angle = timeSec * 0.42f
                desiredX = cos(angle) * 44f
                desiredY = 24f + sin(timeSec * 0.7f) * 3f
                desiredZ = sin(angle) * 38f
                desiredLookX = 0f; desiredLookY = 1.5f; desiredLookZ = 0f
            }
            MatchPhase.GOAL_CELEBRATION -> {
                val scorer = engine.players.getOrNull(engine.celebrationScorerIndex)
                val sx = scorer?.x ?: bx
                val sz = scorer?.z ?: bz
                val orbit = timeSec * 1.4f
                desiredX = sx + cos(orbit) * 7.5f
                desiredY = 3.2f
                desiredZ = sz + sin(orbit) * 7.5f
                desiredLookX = sx; desiredLookY = 1.3f; desiredLookZ = sz
            }
            MatchPhase.INSTANT_REPLAY -> {
                // Dramatic low-angle slow-motion TV replay camera behind the action
                desiredX = (bx * 0.68f - 14f).coerceIn(-46f, 46f)
                desiredY = 6.5f
                desiredZ = (bz + 17f).coerceIn(10f, 36f)
                desiredLookX = bx; desiredLookY = by + 0.8f; desiredLookZ = bz
            }
            MatchPhase.PENALTY_AIMING, MatchPhase.PENALTY_FLIGHT, MatchPhase.PENALTY_RESULT -> {
                desiredX = PitchDimensions.PENALTY_SPOT_X - 11.5f
                desiredY = 4.4f
                desiredZ = 0.0f
                desiredLookX = PitchDimensions.HALF_LENGTH
                desiredLookY = 1.4f
                desiredLookZ = 0f
            }
            else -> {
                when (cameraMode) {
                    CameraMode.BROADCAST -> {
                        val boxZoom = (abs(bx) / PitchDimensions.HALF_LENGTH).coerceIn(0f, 1f)
                        desiredX = (bx * 0.82f).coerceIn(-38f, 38f)
                        desiredY = 22.5f - boxZoom * 3.5f
                        desiredZ = (bz * 0.45f + 33.5f - boxZoom * 4.0f).coerceIn(22f, 44f)
                        desiredLookX = bx * 0.92f
                        desiredLookZ = bz * 0.65f
                    }
                    CameraMode.TELE -> {
                        desiredX = (bx * 0.88f).coerceIn(-34f, 34f)
                        desiredY = 31f
                        desiredZ = (bz * 0.35f + 39f).coerceIn(28f, 48f)
                        desiredLookX = bx * 0.9f
                        desiredLookZ = bz * 0.55f
                    }
                    CameraMode.DYNAMIC -> {
                        desiredX = (bx * 0.9f - 4f).coerceIn(-42f, 42f)
                        desiredY = 14.5f
                        desiredZ = (bz * 0.62f + 22f).coerceIn(14f, 36f)
                        desiredLookX = bx + 2f
                        desiredLookZ = bz * 0.8f
                    }
                    CameraMode.PRO_CAM -> {
                        val p = engine.players.getOrNull(engine.controlledHomeIndex) ?: engine.players.first()
                        desiredX = p.x - 13.5f
                        desiredY = 7.8f
                        desiredZ = p.z * 0.82f
                        desiredLookX = (p.x + bx) * 0.5f + 8f
                        desiredLookY = 1.1f
                        desiredLookZ = (p.z + bz) * 0.5f
                    }
                }
            }
        }

        // Camera shake on power shots & goals
        if (engine.cameraShake > 0.01f) {
            val s = engine.cameraShake * 0.65f
            desiredX += (Random.nextFloat() * 2f - 1f) * s
            desiredY += (Random.nextFloat() * 2f - 1f) * s
        }

        val smooth = (dt * 6.5f).coerceAtMost(1f)
        camX += (desiredX - camX) * smooth
        camY += (desiredY - camY) * smooth
        camZ += (desiredZ - camZ) * smooth
        lookX += (desiredLookX - lookX) * (dt * 9f).coerceAtMost(1f)
        lookY += (desiredLookY - lookY) * (dt * 9f).coerceAtMost(1f)
        lookZ += (desiredLookZ - lookZ) * (dt * 9f).coerceAtMost(1f)
    }

    private fun drawPitch() {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pitchTexId)
        // Outer apron is included in the 7%/8% border of the texture, so scale accordingly
        val totalLength = (PitchDimensions.HALF_LENGTH * 2f) / 0.86f
        val totalWidth = (PitchDimensions.HALF_WIDTH * 2f) / 0.84f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.scaleM(modelMatrix, 0, totalLength, 1f, totalWidth)
        drawMesh(groundMesh, 1f, 1f, 1f, 1f, useTexture = true)
    }

    private fun drawStadiumArchitecture() {
        // Dark concrete stadium surround floor
        drawBox(0f, -0.15f, 0f, 175f, 0.2f, 130f, 0.08f, 0.11f, 0.16f, 1f)

        // Glowing perimeter LED Ad-Boards around all 4 touchlines
        val pulse = 0.55f + 0.45f * sin(timeSec * 2.5f)
        val boardR = 0.04f; val boardG = 0.72f * pulse + 0.18f; val boardB = 0.48f
        drawBox(0f, 0.55f, -PitchDimensions.HALF_WIDTH - 3.6f, 108f, 1.1f, 0.45f, boardR, boardG, boardB, 1f)
        drawBox(0f, 0.55f, PitchDimensions.HALF_WIDTH + 3.6f, 108f, 1.1f, 0.45f, 0.06f, 0.14f, 0.24f, 1f)
        drawBox(-PitchDimensions.HALF_LENGTH - 5.2f, 0.55f, 0f, 0.45f, 1.1f, 70f, 0.14f, 0.56f, 0.92f * pulse, 1f)
        drawBox(PitchDimensions.HALF_LENGTH + 5.2f, 0.55f, 0f, 0.45f, 1.1f, 70f, 0.92f * pulse, 0.68f, 0.08f, 1f)

        // Tiered 3D stadium stands (North, South, West, East)
        val tiers = if (engine.config.graphicsQuality.crowdDensity >= 2) 3 else 2
        for (tier in 0 until tiers) {
            val y = 2.0f + tier * 3.2f
            val offset = 7.5f + tier * 3.8f
            val shade = 0.11f + tier * 0.03f
            // North stand (-Z, always visible behind broadcast camera view!)
            drawBox(0f, y, -PitchDimensions.HALF_WIDTH - offset, 118f, 2.8f, 4.2f, shade, shade + 0.04f, shade + 0.09f, 1f)
            // West & East behind-goal stands
            drawBox(-PitchDimensions.HALF_LENGTH - offset - 1.5f, y, 0f, 4.2f, 2.8f, 76f, shade, shade + 0.04f, shade + 0.09f, 1f)
            drawBox(PitchDimensions.HALF_LENGTH + offset + 1.5f, y, 0f, 4.2f, 2.8f, 76f, shade, shade + 0.04f, shade + 0.09f, 1f)
        }

        // Cantilevered futuristic stadium roof canopy over North, West, East stands
        if (engine.config.graphicsQuality.crowdDensity >= 2) {
            drawBox(0f, 14.5f, -PitchDimensions.HALF_WIDTH - 15f, 122f, 0.8f, 15f, 0.10f, 0.15f, 0.22f, 1f)
            drawBox(-PitchDimensions.HALF_LENGTH - 16.5f, 14.5f, 0f, 15f, 0.8f, 82f, 0.10f, 0.15f, 0.22f, 1f)
            drawBox(PitchDimensions.HALF_LENGTH + 16.5f, 14.5f, 0f, 15f, 0.8f, 82f, 0.10f, 0.15f, 0.22f, 1f)
            // Emerald neon roof trim strip
            drawBox(0f, 14.0f, -PitchDimensions.HALF_WIDTH - 7.8f, 116f, 0.28f, 0.4f, 0.0f, 0.90f, 0.46f, 0.9f)
        }

        // Animated 3D spectators jumping with crowdExcitement!
        val excitement = engine.crowdExcitement
        for (c in crowdBlocks) {
            val bounce = abs(sin(timeSec * (2.6f + excitement * 7.5f) + c.phase)) * (0.14f + excitement * 0.65f)
            drawBox(c.x, c.y + bounce, c.z, 1.35f, 1.15f, 1.0f, c.r, c.g, c.b, 1f)
        }

        // 4 Towering Stadium Floodlight Pylons in corners
        val corners = arrayOf(
            floatArrayOf(-64f, -46f), floatArrayOf(64f, -46f),
            floatArrayOf(-64f, 46f), floatArrayOf(64f, 46f)
        )
        val glow = if (engine.config.timeOfDay == MatchTimeOfDay.NIGHT) 1.0f else 0.72f
        for (corner in corners) {
            drawBox(corner[0], 14f, corner[1], 1.4f, 28f, 1.4f, 0.22f, 0.26f, 0.34f, 1f)
            drawBox(corner[0], 28.5f, corner[1], 5.6f, 3.2f, 2.2f, 0.94f * glow, 0.98f * glow, 1.0f * glow, 1f)
        }
    }

    private fun drawGoal(goalX: Float, sideSign: Float) {
        val hw = PitchDimensions.GOAL_HALF_WIDTH
        val gh = PitchDimensions.GOAL_HEIGHT
        val gd = PitchDimensions.GOAL_DEPTH
        val postThick = 0.16f

        // Left & Right front posts + Crossbar
        drawBox(goalX, gh * 0.5f, -hw, postThick, gh, postThick, 0.96f, 0.97f, 0.99f, 1f)
        drawBox(goalX, gh * 0.5f, hw, postThick, gh, postThick, 0.96f, 0.97f, 0.99f, 1f)
        drawBox(goalX, gh, 0f, postThick, postThick, hw * 2f + postThick, 0.96f, 0.97f, 0.99f, 1f)

        // Back stanchion supports
        val backX = goalX + sideSign * gd
        drawBox(backX, gh * 0.5f, -hw, 0.10f, gh, 0.10f, 0.75f, 0.78f, 0.82f, 1f)
        drawBox(backX, gh * 0.5f, hw, 0.10f, gh, 0.10f, 0.75f, 0.78f, 0.82f, 1f)
        drawBox(backX, gh, 0f, 0.10f, 0.10f, hw * 2f, 0.75f, 0.78f, 0.82f, 1f)

        // Translucent 3D goal net walls (back, top, left side, right side)
        val midX = goalX + sideSign * (gd * 0.5f)
        drawBox(backX, gh * 0.5f, 0f, 0.06f, gh, hw * 2f, 0.88f, 0.93f, 0.98f, 0.28f)
        drawBox(midX, gh, 0f, gd, 0.05f, hw * 2f, 0.88f, 0.93f, 0.98f, 0.24f)
        drawBox(midX, gh * 0.5f, -hw, gd, gh, 0.05f, 0.88f, 0.93f, 0.98f, 0.24f)
        drawBox(midX, gh * 0.5f, hw, gd, gh, 0.05f, 0.88f, 0.93f, 0.98f, 0.24f)
    }

    private fun drawTrainingTargets() {
        for (t in engine.trainingTargets) {
            if (t.hit) continue
            val pulse = 1f + 0.08f * sin(timeSec * 5f + t.id)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.y, t.z)
            Matrix.scaleM(modelMatrix, 0, 0.18f, t.radius * pulse, t.radius * pulse)
            drawMesh(sphereMesh, 1.0f, 0.76f, 0.05f, 0.88f, useTexture = false)
        }
    }

    private fun drawAllPlayers() {
        val replay = engine.activeReplayFrame
        val homeKit = engine.config.homeKit
        val awayKit = engine.config.awayClub.kit

        for (i in engine.players.indices) {
            val p = engine.players[i]
            val rp = replay?.players?.getOrNull(i)
            val isRed = rp?.redCarded ?: p.redCarded
            if (isRed) continue

            val px = rp?.x ?: p.x
            val py = rp?.y ?: p.y
            val pz = rp?.z ?: p.z
            val facing = rp?.facing ?: p.facingAngle
            val anim = rp?.animPhase ?: p.animPhase
            val kickT = rp?.kickTimer ?: p.kickAnimTimer
            val slideT = rp?.slideTimer ?: p.slideTimer
            val diveT = rp?.diveTimer ?: p.diveTimer
            val diveDir = rp?.diveDir ?: p.diveDir

            val kit = if (p.isHome) homeKit else awayKit
            val jerseyHex = if (p.position == PlayerPosition.GK) kit.gkHex else kit.primaryHex
            val jr = colorR(jerseyHex); val jg = colorG(jerseyHex); val jb = colorB(jerseyHex)
            val sr = colorR(kit.shortsHex); val sg = colorG(kit.shortsHex); val sb = colorB(kit.shortsHex)
            val ar = colorR(kit.secondaryHex); val ag = colorG(kit.secondaryHex); val ab = colorB(kit.secondaryHex)
            val skin = skinColors[p.skinToneIndex % skinColors.size]

            // 1. Soft dark ground shadow disc beneath player
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, 0.03f, pz)
            Matrix.scaleM(modelMatrix, 0, 0.78f, 1f, 0.78f)
            drawMesh(discMesh, 0.02f, 0.05f, 0.03f, 0.42f, useTexture = false)

            // 2. Selection indicator ring for active user player or ball carrier
            if (replay == null) {
                val isControlled = (p.index == engine.controlledHomeIndex && p.isHome)
                val hasBall = (engine.ball.ownerIndex == p.index)
                if (isControlled || hasBall) {
                    val ringScale = 1.02f + 0.08f * sin(timeSec * 6f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, 0.05f, pz)
                    Matrix.scaleM(modelMatrix, 0, ringScale, 1f, ringScale)
                    if (isControlled) {
                        drawMesh(ringMesh, 0.0f, 0.94f, 0.48f, 0.88f, useTexture = false)
                    } else {
                        drawMesh(ringMesh, 1.0f, 0.76f, 0.05f, 0.72f, useTexture = false)
                    }
                }
            }

            // 3. Articulated 3D Player Body Hierarchy
            val degY = -Math.toDegrees(facing.toDouble()).toFloat() + 90f
            val isSliding = slideT > 0f
            val isDiving = diveT > 0f
            val stride = sin(anim)
            val rightLegSwing = if (kickT > 0f) -58f * (kickT / 0.34f) else stride * 34f
            val leftLegSwing = -stride * 34f
            val celebrateArms = if (p.celebrateTimer > 0f) 145f else 0f

            fun drawLimb(
                localX: Float, localY: Float, localZ: Float,
                sx: Float, sy: Float, sz: Float,
                pitchDeg: Float, rollDeg: Float,
                r: Float, g: Float, b: Float,
                isSphere: Boolean = false
            ) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, px, py, pz)
                Matrix.rotateM(modelMatrix, 0, degY, 0f, 1f, 0f)
                if (isSliding) {
                    Matrix.translateM(modelMatrix, 0, 0f, 0.35f, 0f)
                    Matrix.rotateM(modelMatrix, 0, -68f, 1f, 0f, 0f)
                } else if (isDiving) {
                    Matrix.translateM(modelMatrix, 0, 0f, 0.65f, 0f)
                    Matrix.rotateM(modelMatrix, 0, diveDir * 72f, 0f, 0f, 1f)
                }
                Matrix.translateM(modelMatrix, 0, localX, localY, localZ)
                if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
                drawMesh(if (isSphere) sphereMesh else boxMesh, r, g, b, 1f, useTexture = false)
            }

            val bobY = if (isSliding || isDiving) 0f else abs(cos(anim)) * 0.08f

            // Left & Right Legs (socks + boots)
            drawLimb(-0.16f, 0.42f, 0f, 0.17f, 0.78f, 0.18f, leftLegSwing, 0f, ar * 0.85f + 0.1f, ag * 0.85f + 0.1f, ab * 0.85f + 0.1f)
            drawLimb(0.16f, 0.42f, 0f, 0.17f, 0.78f, 0.18f, rightLegSwing, 0f, ar * 0.85f + 0.1f, ag * 0.85f + 0.1f, ab * 0.85f + 0.1f)
            // Shorts
            drawLimb(0f, 0.86f + bobY, 0f, 0.52f, 0.34f, 0.30f, 0f, 0f, sr, sg, sb)
            // Torso Jersey
            drawLimb(0f, 1.32f + bobY, 0f, 0.56f, 0.62f, 0.31f, 0f, 0f, jr, jg, jb)
            // Kit chest accent band
            drawLimb(0f, 1.38f + bobY, 0.01f, 0.58f, 0.14f, 0.32f, 0f, 0f, ar, ag, ab)
            // Left & Right Swinging Arms
            drawLimb(-0.38f, 1.28f + bobY, 0f, 0.15f, 0.56f, 0.15f, -leftLegSwing * 0.8f - celebrateArms, if (celebrateArms > 0f) -28f else 8f, jr, jg, jb)
            drawLimb(0.38f, 1.28f + bobY, 0f, 0.15f, 0.56f, 0.15f, -rightLegSwing * 0.8f - celebrateArms, if (celebrateArms > 0f) 28f else -8f, jr, jg, jb)
            // Head (skin sphere + hair cap)
            drawLimb(0f, 1.82f + bobY, 0f, 0.21f, 0.23f, 0.21f, 0f, 0f, skin[0], skin[1], skin[2], isSphere = true)
            drawLimb(0f, 1.92f + bobY, -0.02f, 0.20f, 0.11f, 0.20f, 0f, 0f, 0.10f, 0.08f, 0.07f, isSphere = true)
        }
    }

    private fun drawFootball() {
        val replay = engine.activeReplayFrame
        val bx = replay?.ballX ?: engine.ball.x
        val by = replay?.ballY ?: engine.ball.y
        val bz = replay?.ballZ ?: engine.ball.z
        val rotX = replay?.ballRotX ?: engine.ball.rotX
        val rotZ = replay?.ballRotZ ?: engine.ball.rotZ

        // Ground shadow scales smoothly with ball altitude for crisp 3D depth perception
        val shadowScale = (0.48f - by * 0.035f).coerceIn(0.18f, 0.48f)
        val shadowAlpha = (0.50f - by * 0.04f).coerceIn(0.14f, 0.50f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bx, 0.04f, bz)
        Matrix.scaleM(modelMatrix, 0, shadowScale, 1f, shadowScale)
        drawMesh(discMesh, 0.02f, 0.04f, 0.02f, shadowAlpha, useTexture = false)

        // Textured rotating 3D match ball
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ballTexId)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, bx, by, bz)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(rotZ.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(rotX.toDouble()).toFloat(), 1f, 0f, 0f)
        val r = PitchDimensions.BALL_RADIUS * 1.28f // Slightly boosted visual readability on mobile screens
        Matrix.scaleM(modelMatrix, 0, r, r, r)
        drawMesh(sphereMesh, 1f, 1f, 1f, 1f, useTexture = true)
    }

    private fun drawRain(dt: Float) {
        for (drop in rainDrops) {
            drop.y -= drop.speed * dt
            drop.x -= drop.speed * 0.16f * dt
            if (drop.y < 0f) {
                drop.y = 22f + Random.nextFloat() * 14f
                drop.x = lookX + (Random.nextFloat() * 76f - 38f)
                drop.z = lookZ + (Random.nextFloat() * 54f - 27f)
            }
            drawBox(drop.x, drop.y, drop.z, 0.05f, 1.35f, 0.05f, 0.72f, 0.86f, 0.98f, 0.34f)
        }
    }

    private fun buildStadiumCrowd() {
        crowdBlocks.clear()
        val density = engine.config.graphicsQuality.crowdDensity
        val step = when (density) {
            1 -> 6.5f
            2 -> 4.6f
            3 -> 3.4f
            else -> 2.7f
        }
        val palette = arrayOf(
            floatArrayOf(0.0f, 0.85f, 0.45f),
            floatArrayOf(0.95f, 0.96f, 0.98f),
            floatArrayOf(0.95f, 0.74f, 0.08f),
            floatArrayOf(0.15f, 0.52f, 0.95f),
            floatArrayOf(0.90f, 0.18f, 0.32f)
        )
        val tiers = if (density >= 2) 3 else 2
        // North stand spectators
        for (t in 0 until tiers) {
            val y = 3.9f + t * 3.2f
            val z = -PitchDimensions.HALF_WIDTH - 7.0f - t * 3.8f
            var x = -54f
            while (x <= 54f) {
                val c = palette[Random.nextInt(palette.size)]
                crowdBlocks.add(CrowdBlock(x, y, z, c[0], c[1], c[2], Random.nextFloat() * 6.28f))
                x += step
            }
        }
        // West & East behind-goal spectators
        for (side in floatArrayOf(-1f, 1f)) {
            for (t in 0 until tiers) {
                val y = 3.9f + t * 3.2f
                val x = side * (PitchDimensions.HALF_LENGTH + 8.6f + t * 3.8f)
                var z = -34f
                while (z <= 34f) {
                    val c = palette[Random.nextInt(palette.size)]
                    crowdBlocks.add(CrowdBlock(x, y, z, c[0], c[1], c[2], Random.nextFloat() * 6.28f))
                    z += step * 1.15f
                }
            }
        }
    }

    private fun buildRainParticles() {
        rainDrops.clear()
        val count = engine.config.graphicsQuality.rainCount
        repeat(count) {
            rainDrops.add(
                RainDrop(
                    x = Random.nextFloat() * 80f - 40f,
                    y = Random.nextFloat() * 28f,
                    z = Random.nextFloat() * 58f - 29f,
                    speed = 24f + Random.nextFloat() * 12f
                )
            )
        }
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(boxMesh, r, g, b, a, useTexture = false)
    }

    private fun drawMesh(
        mesh: GLGeometryBuilder.Mesh,
        r: Float, g: Float, b: Float, a: Float,
        useTexture: Boolean
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(uColorLoc, r, g, b, a)
        GLES20.glUniform1i(uUseTextureLoc, if (useTexture) 1 else 0)

        val stride = 8 * 4
        val buf = mesh.vertexBuffer
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 3, GLES20.GL_FLOAT, false, stride, buf)

        buf.position(3)
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        GLES20.glVertexAttribPointer(aNormalLoc, 3, GLES20.GL_FLOAT, false, stride, buf)

        buf.position(6)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, stride, buf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun skyColors(): FloatArray = when (engine.config.timeOfDay) {
        MatchTimeOfDay.DAY -> if (engine.config.weather == MatchWeather.RAIN) {
            floatArrayOf(0.28f, 0.36f, 0.44f)
        } else {
            floatArrayOf(0.22f, 0.56f, 0.88f)
        }
        MatchTimeOfDay.SUNSET -> floatArrayOf(0.24f, 0.16f, 0.28f)
        MatchTimeOfDay.NIGHT -> floatArrayOf(0.03f, 0.06f, 0.11f)
    }

    private fun uploadTexture(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return ids[0]
    }

    private fun createShaderProgram(vSrc: String, fSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun colorR(hex: Long): Float = ((hex shr 16) and 0xFFL) / 255f
    private fun colorG(hex: Long): Float = ((hex shr 8) and 0xFFL) / 255f
    private fun colorB(hex: Long): Float = (hex and 0xFFL) / 255f

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            varying vec3 vNormal;
            varying vec2 vTexCoord;
            varying vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModelMatrix) * aNormal);
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            uniform int uUseTexture;
            uniform sampler2D uTexture;
            uniform vec3 uLightDir;
            uniform float uAmbient;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            varying vec3 vNormal;
            varying vec2 vTexCoord;
            varying vec3 vWorldPos;
            void main() {
                vec4 baseCol = uColor;
                if (uUseTexture == 1) {
                    baseCol = texture2D(uTexture, vTexCoord) * uColor;
                }
                vec3 norm = normalize(vNormal);
                float diff = max(dot(norm, normalize(uLightDir)), 0.0);
                // Subtle stadium floodlight overhead rim
                float flood = max(dot(norm, vec3(0.0, 1.0, 0.0)), 0.0) * 0.22;
                float light = clamp(uAmbient + diff * 0.62 + flood, 0.28, 1.18);
                vec3 lit = baseCol.rgb * light;
                float dist = length(uCameraPos - vWorldPos);
                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.5)), 0.25, 1.0);
                vec3 finalRgb = mix(uFogColor, lit, fogFactor);
                gl_FragColor = vec4(finalRgb, baseCol.a);
            }
        """
    }
}
