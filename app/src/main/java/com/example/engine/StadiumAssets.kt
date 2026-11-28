package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES20
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generates photorealistic PBR textures, tangent-space normal maps, sculpted stadium crowd meshes,
 * pro broadcast selected-player indicators, and GPU-VBO geometry for KRAS FC.
 */
object StadiumAssets {

    class GpuStaticMesh(
        val vboId: Int,
        val vertexCount: Int
    )

    fun uploadStaticMesh(mesh: GLGeometryBuilder.Mesh): GpuStaticMesh {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        mesh.vertexBuffer.position(0)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, mesh.vertexCount * 8 * 4, mesh.vertexBuffer, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return GpuStaticMesh(ids[0], mesh.vertexCount)
    }

    /**
     * Smooth cylinder along Y in [-0.5..+0.5] of radius 0.5 (goalposts, crossbars, floodlight masts, corner flags).
     */
    fun buildCylinder(segments: Int = 16): GLGeometryBuilder.Mesh {
        val verts = ArrayList<Float>(segments * 6 * 8)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / segments
            val u1 = (i + 1).toFloat() / segments
            fun push(x: Float, y: Float, z: Float, nx: Float, nz: Float, u: Float, v: Float) {
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(nx); verts.add(0f); verts.add(nz)
                verts.add(u); verts.add(v)
            }
            push(c0 * 0.5f, -0.5f, s0 * 0.5f, c0, s0, u0, 0f)
            push(c1 * 0.5f, -0.5f, s1 * 0.5f, c1, s1, u1, 0f)
            push(c1 * 0.5f, 0.5f, s1 * 0.5f, c1, s1, u1, 1f)
            push(c0 * 0.5f, -0.5f, s0 * 0.5f, c0, s0, u0, 0f)
            push(c1 * 0.5f, 0.5f, s1 * 0.5f, c1, s1, u1, 1f)
            push(c0 * 0.5f, 0.5f, s0 * 0.5f, c0, s0, u0, 1f)
        }
        val arr = verts.toFloatArray()
        return GLGeometryBuilder.Mesh(GLGeometryBuilder.floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Subdivided 3D goal net wall quad (X=0, Y in [0..1], Z in [-0.5..+0.5]) for dynamic billowing ripples.
     */
    fun buildSubdividedNetQuad(rows: Int = 8, cols: Int = 14): GLGeometryBuilder.Mesh {
        val verts = ArrayList<Float>(rows * cols * 6 * 8)
        for (r in 0 until rows) {
            val y0 = r.toFloat() / rows
            val y1 = (r + 1).toFloat() / rows
            for (c in 0 until cols) {
                val z0 = -0.5f + c.toFloat() / cols
                val z1 = -0.5f + (c + 1).toFloat() / cols
                val u0 = c.toFloat() / cols * 4f
                val u1 = (c + 1).toFloat() / cols * 4f
                val v0 = y0 * 2.5f
                val v1 = y1 * 2.5f
                fun push(y: Float, z: Float, u: Float, v: Float) {
                    verts.add(0f); verts.add(y); verts.add(z)
                    verts.add(1f); verts.add(0f); verts.add(0f)
                    verts.add(u); verts.add(v)
                }
                push(y0, z0, u0, v0); push(y0, z1, u1, v0); push(y1, z1, u1, v1)
                push(y0, z0, u0, v0); push(y1, z1, u1, v1); push(y1, z0, u0, v1)
            }
        }
        val arr = verts.toFloatArray()
        return GLGeometryBuilder.Mesh(GLGeometryBuilder.floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Realistic multi-part human spectator model (~150 tris) optimized for GPU instancing:
     * Seated thighs & knees, shins, contoured athletic torso & shoulders, neck, sculpted head & hair crown,
     * and two articulated cheering/clapping arms.
     */
    fun buildSculptedSpectatorMesh(): GLGeometryBuilder.Mesh {
        val verts = ArrayList<Float>(180 * 3 * 8)

        fun addPart(
            cx0: Float, y0: Float, cz0: Float, rx0: Float, rz0: Float,
            cx1: Float, y1: Float, cz1: Float, rx1: Float, rz1: Float,
            segs: Int, vTop: Float, vBot: Float
        ) {
            for (i in 0 until segs) {
                val a0 = (2.0 * PI * i / segs).toFloat()
                val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val u0 = i.toFloat() / segs
                val u1 = (i + 1).toFloat() / segs
                fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(nx); verts.add(ny); verts.add(nz)
                    verts.add(u); verts.add(v)
                }
                push(cx0 + rx0 * c0, y0, cz0 + rz0 * s0, c0, 0.05f, s0, u0, vBot)
                push(cx0 + rx0 * c1, y0, cz0 + rz0 * s1, c1, 0.05f, s1, u1, vBot)
                push(cx1 + rx1 * c1, y1, cz1 + rz1 * s1, c1, 0.16f, s1, u1, vTop)

                push(cx0 + rx0 * c0, y0, cz0 + rz0 * s0, c0, 0.05f, s0, u0, vBot)
                push(cx1 + rx1 * c1, y1, cz1 + rz1 * s1, c1, 0.16f, s1, u1, vTop)
                push(cx1 + rx1 * c0, y1, cz1 + rz1 * s0, c0, 0.16f, s0, u0, vTop)
            }
        }

        // Left & right seated lower legs (trousers region v in 0.82..1.0)
        addPart(-0.11f, 0.00f, 0.24f, 0.075f, 0.075f, -0.11f, 0.36f, 0.22f, 0.085f, 0.085f, 6, 0.82f, 1.0f)
        addPart(0.11f, 0.00f, 0.24f, 0.075f, 0.075f, 0.11f, 0.36f, 0.22f, 0.085f, 0.085f, 6, 0.82f, 1.0f)
        // Seated pelvis & lap
        addPart(0f, 0.26f, 0.08f, 0.21f, 0.16f, 0f, 0.44f, 0.03f, 0.22f, 0.15f, 8, 0.80f, 0.94f)
        // Natural tapered jacket/jersey torso (v in 0.43..0.79)
        addPart(0f, 0.42f, 0.01f, 0.21f, 0.135f, 0f, 0.72f, 0.01f, 0.24f, 0.145f, 9, 0.56f, 0.79f)
        addPart(0f, 0.72f, 0.01f, 0.24f, 0.145f, 0f, 0.94f, 0.00f, 0.265f, 0.155f, 9, 0.43f, 0.56f)
        // Rounded shoulder-to-collar taper
        addPart(0f, 0.94f, 0.00f, 0.265f, 0.155f, 0f, 1.01f, 0.00f, 0.10f, 0.09f, 8, 0.42f, 0.46f)
        // Articulated left & right cheering arms (upper arm + bent forearm)
        addPart(-0.27f, 0.88f, 0.01f, 0.07f, 0.07f, -0.32f, 0.64f, 0.08f, 0.058f, 0.058f, 6, 0.48f, 0.72f)
        addPart(-0.32f, 0.64f, 0.08f, 0.055f, 0.055f, -0.25f, 0.84f, 0.22f, 0.044f, 0.044f, 5, 0.30f, 0.38f)
        addPart(0.27f, 0.88f, 0.01f, 0.07f, 0.07f, 0.32f, 0.64f, 0.08f, 0.058f, 0.058f, 6, 0.48f, 0.72f)
        addPart(0.32f, 0.64f, 0.08f, 0.055f, 0.055f, 0.25f, 0.84f, 0.22f, 0.044f, 0.044f, 5, 0.30f, 0.38f)
        // Neck + Sculpted Head + Hair Crown (v in 0.02..0.40)
        addPart(0f, 0.99f, 0.01f, 0.065f, 0.065f, 0f, 1.08f, 0.02f, 0.068f, 0.068f, 6, 0.34f, 0.40f)
        addPart(0f, 1.07f, 0.02f, 0.095f, 0.105f, 0f, 1.24f, 0.02f, 0.132f, 0.142f, 9, 0.21f, 0.38f)
        addPart(0f, 1.24f, 0.02f, 0.135f, 0.145f, 0f, 1.37f, 0.01f, 0.045f, 0.050f, 9, 0.02f, 0.20f)

        val arr = verts.toFloatArray()
        return GLGeometryBuilder.Mesh(GLGeometryBuilder.floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Pro broadcast Selected-Player ground tactical ring with a sharp forward-facing directional aim chevron (+Z).
     */
    fun buildDirectionalIndicatorMesh(segments: Int = 36): GLGeometryBuilder.Mesh {
        val verts = ArrayList<Float>((segments * 6 + 6) * 8)
        val innerR = 0.74f
        val outerR = 0.88f

        fun push(x: Float, y: Float, z: Float, u: Float, v: Float) {
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(0f); verts.add(1f); verts.add(0f)
            verts.add(u); verts.add(v)
        }

        // Crisp thin tactical circle ring
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            push(c0 * innerR, 0f, s0 * innerR, 0f, 0f)
            push(c0 * outerR, 0f, s0 * outerR, 1f, 0f)
            push(c1 * outerR, 0f, s1 * outerR, 1f, 1f)

            push(c0 * innerR, 0f, s0 * innerR, 0f, 0f)
            push(c1 * outerR, 0f, s1 * outerR, 1f, 1f)
            push(c1 * innerR, 0f, s1 * innerR, 0f, 1f)
        }

        // Sleek forward directional pointer arrow pointing toward +Z (matches GLB athlete facing!)
        push(-0.24f, 0f, outerR + 0.05f, 0f, 0f)
        push(0.24f, 0f, outerR + 0.05f, 1f, 0f)
        push(0.00f, 0f, outerR + 0.44f, 0.5f, 1f)

        val arr = verts.toFloatArray()
        return GLGeometryBuilder.Mesh(GLGeometryBuilder.floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Crisp 3D downward-pointing broadcast chevron hovering above the selected player's head.
     */
    fun buildOverheadChevronMesh(): GLGeometryBuilder.Mesh {
        val verts = ArrayList<Float>(12 * 3 * 8)
        fun tri(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, nx: Float, ny: Float, nz: Float) {
            verts.add(x0); verts.add(y0); verts.add(z0); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(0f); verts.add(0f)
            verts.add(x1); verts.add(y1); verts.add(z1); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(1f); verts.add(0f)
            verts.add(x2); verts.add(y2); verts.add(z2); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(0.5f); verts.add(1f)
        }
        // Inverted 4-sided diamond prism pointer (tip at y=0, crown at y=0.34)
        val w = 0.17f
        val d = 0.09f
        val h = 0.32f
        tri(0f, 0f, 0f,  w, h, 0f,  0f, h, d,  0.4f, 0.2f, 0.9f)
        tri(0f, 0f, 0f,  0f, h, d, -w, h, 0f, -0.4f, 0.2f, 0.9f)
        tri(0f, 0f, 0f, -w, h, 0f,  0f, h, -d, -0.4f, 0.2f, -0.9f)
        tri(0f, 0f, 0f,  0f, h, -d,  w, h, 0f,  0.4f, 0.2f, -0.9f)
        // Top cap
        tri(-w, h, 0f, 0f, h, d, w, h, 0f, 0f, 1f, 0f)
        tri(-w, h, 0f, w, h, 0f, 0f, h, -d, 0f, 1f, 0f)

        val arr = verts.toFloatArray()
        return GLGeometryBuilder.Mesh(GLGeometryBuilder.floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Generates a photorealistic 2048x2048 stadium turf albedo texture:
     * - Clean alternating mowed grass stripes (18 Premier-grade bands along 105m length — ZERO checkerboard!)
     * - Multi-scale organic grass grain & subtle biological turf color patches
     * - Realistic worn grass near goalmouths & penalty spots
     * - Razor-sharp FIFA 105m x 68m chalk pitch markings
     */
    fun createHighResPitchTexture(isRainy: Boolean, highDetail: Boolean): Bitmap {
        val size = if (highDetail) 2048 else 1024
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val scale = size / 1024f

        // Deep stadium perimeter synthetic turf surround
        canvas.drawColor(if (isRainy) Color.rgb(17, 56, 30) else Color.rgb(22, 74, 38))

        val left = size * 0.07f
        val right = size * 0.93f
        val top = size * 0.08f
        val bottom = size * 0.92f
        val pitchW = right - left
        val pitchH = bottom - top

        // 18 authentic alternating mowed grass stripes (matches shader's 5.833m anisotropic mowing bands!)
        val stripeCount = 18
        val stripeW = pitchW / stripeCount
        val lightGrass = if (isRainy) Color.rgb(34, 108, 48) else Color.rgb(49, 138, 56)
        val darkGrass = if (isRainy) Color.rgb(24, 86, 38) else Color.rgb(36, 114, 44)

        for (i in 0 until stripeCount) {
            val sx0 = left + i * stripeW
            val sx1 = sx0 + stripeW + 1f
            paint.style = Paint.Style.FILL
            paint.color = if (i % 2 == 0) lightGrass else darkGrass
            canvas.drawRect(sx0, top, sx1, bottom, paint)
            // Subtle soft mower-roller edge highlight along stripe seams
            paint.shader = LinearGradient(
                sx0, top, sx0 + stripeW * 0.14f, top,
                Color.argb(18, 255, 255, 230), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(sx0, top, sx0 + stripeW * 0.14f, bottom, paint)
            paint.shader = null
        }

        // Subtle organic variation patches (natural turf micro-tone variation, never geometric grid!)
        val rng = Random(2026)
        val patchCount = if (highDetail) 420 else 180
        for (k in 0 until patchCount) {
            val px = left + rng.nextFloat() * pitchW
            val py = top + rng.nextFloat() * pitchH
            val rx = (18f + rng.nextFloat() * 44f) * scale
            val ry = (14f + rng.nextFloat() * 34f) * scale
            paint.color = if (k % 2 == 0) Color.argb(10, 170, 215, 95) else Color.argb(11, 14, 52, 20)
            canvas.drawOval(RectF(px - rx, py - ry, px + rx, py + ry), paint)
        }

        // Fine organic grass blade micro-grain
        val grainCount = if (highDetail) 38000 else 14000
        for (k in 0 until grainCount) {
            val gx = left + rng.nextFloat() * pitchW
            val gy = top + rng.nextFloat() * pitchH
            paint.color = when (k % 4) {
                0 -> Color.argb(24, 178, 224, 110)
                1 -> Color.argb(20, 14, 54, 22)
                2 -> Color.argb(16, 128, 168, 72)
                else -> Color.argb(18, 26, 74, 30)
            }
            canvas.drawRect(gx, gy, gx + 1.5f * scale, gy + 2.8f * scale, paint)
        }

        // Realistic turf scuff & soil wear in 6-yard boxes & around penalty spots
        val midY = (top + bottom) * 0.5f
        val spotDist = pitchW * (11.0f / 105f)
        paint.color = Color.argb(32, 116, 98, 56)
        canvas.drawOval(RectF(left + 2f * scale, midY - 34f * scale, left + 30f * scale, midY + 34f * scale), paint)
        canvas.drawOval(RectF(right - 30f * scale, midY - 34f * scale, right - 2f * scale, midY + 34f * scale), paint)
        canvas.drawCircle(left + spotDist, midY, 10f * scale, paint)
        canvas.drawCircle(right - spotDist, midY, 10f * scale, paint)

        // Crisp FIFA 105m x 68m chalk pitch markings
        paint.color = Color.argb(242, 246, 250, 248)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4.2f * scale

        canvas.drawRect(left, top, right, bottom, paint)
        val midX = (left + right) * 0.5f
        canvas.drawLine(midX, top, midX, bottom, paint)

        val circleRx = pitchW * (9.15f / 105f)
        val circleRy = pitchH * (9.15f / 68f)
        canvas.drawOval(RectF(midX - circleRx, midY - circleRy, midX + circleRx, midY + circleRy), paint)

        paint.style = Paint.Style.FILL
        canvas.drawCircle(midX, midY, 4.6f * scale, paint)

        paint.style = Paint.Style.STROKE
        val penW = pitchW * (16.5f / 105f)
        val penH = pitchH * (40.32f / 68f)
        val sixW = pitchW * (5.5f / 105f)
        val sixH = pitchH * (18.32f / 68f)

        // Left & Right penalty areas + 6-yard boxes + D-arcs
        canvas.drawRect(left, midY - penH * 0.5f, left + penW, midY + penH * 0.5f, paint)
        canvas.drawRect(left, midY - sixH * 0.5f, left + sixW, midY + sixH * 0.5f, paint)
        canvas.drawArc(RectF(left + spotDist - circleRx, midY - circleRy, left + spotDist + circleRx, midY + circleRy), -53f, 106f, false, paint)

        canvas.drawRect(right - penW, midY - penH * 0.5f, right, midY + penH * 0.5f, paint)
        canvas.drawRect(right - sixW, midY - sixH * 0.5f, right, midY + sixH * 0.5f, paint)
        canvas.drawArc(RectF(right - spotDist - circleRx, midY - circleRy, right - spotDist + circleRx, midY + circleRy), 127f, 106f, false, paint)

        paint.style = Paint.Style.FILL
        canvas.drawCircle(left + spotDist, midY, 4.4f * scale, paint)
        canvas.drawCircle(right - spotDist, midY, 4.4f * scale, paint)

        // Corner arcs & North technical areas
        paint.style = Paint.Style.STROKE
        val cr = 16f * scale
        canvas.drawArc(RectF(left - cr, top - cr, left + cr, top + cr), 0f, 90f, false, paint)
        canvas.drawArc(RectF(right - cr, top - cr, right + cr, top + cr), 90f, 90f, false, paint)
        canvas.drawArc(RectF(left - cr, bottom - cr, left + cr, bottom + cr), 270f, 90f, false, paint)
        canvas.drawArc(RectF(right - cr, bottom - cr, right + cr, bottom + cr), 180f, 90f, false, paint)

        paint.strokeWidth = 2.4f * scale
        paint.color = Color.argb(175, 240, 246, 245)
        canvas.drawRect(midX - 135f * scale, top - 28f * scale, midX - 45f * scale, top - 6f * scale, paint)
        canvas.drawRect(midX + 45f * scale, top - 28f * scale, midX + 135f * scale, top - 6f * scale, paint)

        return bmp
    }

    /**
     * Generates a seamless tiling Tangent-Space Grass Blade Normal Map (512x512 or 256x256)
     * so sunlight and floodlights glint realistically across individual turf blades.
     */
    fun createGrassNormalMap(highDetail: Boolean): Bitmap {
        val size = if (highDetail) 512 else 256
        val heights = FloatArray(size * size)
        val rng = Random(9137)

        // Synthesize multi-scale seamless grass blade heightfield
        for (i in heights.indices) {
            heights[i] = rng.nextFloat() * 0.42f
        }
        val bladeCount = if (highDetail) 9000 else 3000
        for (b in 0 until bladeCount) {
            val bx = rng.nextInt(size)
            val by = rng.nextInt(size)
            val len = 3 + rng.nextInt(5)
            val dx = if (rng.nextBoolean()) 1 else -1
            for (s in 0 until len) {
                val x = (bx + (s / 2) * dx + size) % size
                val y = (by + s) % size
                heights[y * size + x] = (heights[y * size + x] + 0.35f + s * 0.08f).coerceAtMost(1f)
            }
        }

        val pixels = IntArray(size * size)
        val strength = 2.4f
        for (y in 0 until size) {
            val ym = (y - 1 + size) % size
            val yp = (y + 1) % size
            for (x in 0 until size) {
                val xm = (x - 1 + size) % size
                val xp = (x + 1) % size
                val hL = heights[y * size + xm]
                val hR = heights[y * size + xp]
                val hD = heights[ym * size + x]
                val hU = heights[yp * size + x]
                var nx = (hL - hR) * strength
                var ny = (hD - hU) * strength
                var nz = 1.0f
                val invLen = 1.0f / sqrt(nx * nx + ny * ny + nz * nz)
                nx *= invLen; ny *= invLen; nz *= invLen
                val r = ((nx * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val g = ((ny * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val b = ((nz * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                pixels[y * size + x] = Color.rgb(r, g, b)
            }
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    /**
     * Generates a high-resolution 1024x1024 (or 512x512) Footballer Texture Atlas matching the upgraded GLB UV layout:
     * - Detailed breathable athletic jersey (jacquard knit, V-collar, shoulder stripes, crest, sponsor, back number)
     * - Tailored football shorts with side stripe piping
     * - Ribbed knee-high football socks with cuff bands
     * - Realistic athletic human face (eye sockets, eyelids, irises + catchlight, eyebrows, nose bridge/nostrils, lips, cheekbones, beard/stubble)
     * - Textured modern hair
     * - Sleek speed football boots with aerodynamic stripe & cleat outsole
     * - Exposed muscular skin limbs AND dedicated Hands / Padded Goalkeeper Gloves island!
     */
    fun createPlayerTextureAtlas(
        jerseyPrimaryHex: Long,
        jerseyAccentHex: Long,
        shortsHex: Long,
        skinToneIndex: Int,
        hairToneIndex: Int,
        bootAccentHex: Long,
        isGoalkeeper: Boolean = false,
        highDetail: Boolean = true
    ): Bitmap {
        val sz = if (highDetail) 1024 else 512
        val sc = sz / 512f
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(sc, sc)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val prim = jerseyPrimaryHex.toInt() or 0xFF000000.toInt()
        val acc = jerseyAccentHex.toInt() or 0xFF000000.toInt()
        val shCol = shortsHex.toInt() or 0xFF000000.toInt()
        val bootCol = bootAccentHex.toInt() or 0xFF000000.toInt()

        val skinPalette = intArrayOf(
            Color.rgb(236, 192, 160),
            Color.rgb(204, 152, 114),
            Color.rgb(138, 90, 60),
            Color.rgb(218, 174, 138)
        )
        val hairPalette = intArrayOf(
            Color.rgb(22, 19, 17),
            Color.rgb(62, 40, 24),
            Color.rgb(108, 74, 38),
            Color.rgb(184, 148, 86)
        )
        val skin = skinPalette[skinToneIndex % skinPalette.size]
        val hair = hairPalette[hairToneIndex % hairPalette.size]

        // 1. JERSEY QUADRANT [0..256, 0..256] (u=0.5 -> x=128 is FRONT CHEST, u=0/1 -> x=0/256 is BACK!)
        p.color = prim
        c.drawRect(0f, 0f, 256f, 256f, p)
        // Subtle vertical breathable jacquard athletic stripe pattern
        p.color = Color.argb(24, Color.red(acc), Color.green(acc), Color.blue(acc))
        for (x in 0 until 256 step 24) {
            c.drawRect(x.toFloat(), 0f, (x + 10).toFloat(), 256f, p)
        }
        // Subtle horizontal athletic chest gradient & under-arm seam shadow
        p.shader = LinearGradient(0f, 0f, 0f, 256f, Color.argb(26, 255, 255, 255), Color.argb(42, 0, 0, 0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 256f, 256f, p)
        p.shader = null
        // Crisp V-neck collar & sleeve cuff accent trim
        p.color = acc
        c.drawRect(0f, 0f, 256f, 16f, p)
        c.drawRect(0f, 242f, 256f, 256f, p)
        // Modern chest stripe + club crest shield on left chest (x ~ 146) + sponsor logo centered at x=128
        p.color = Color.argb(225, Color.red(acc), Color.green(acc), Color.blue(acc))
        c.drawRect(88f, 102f, 168f, 126f, p)
        // Embroidered gold club crest shield
        p.color = Color.rgb(255, 204, 36)
        c.drawCircle(150f, 66f, 10f, p)
        p.color = prim
        c.drawCircle(150f, 66f, 6f, p)
        // Sponsor mark on front chest (x=128)
        p.color = Color.WHITE
        p.textSize = 18f
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        c.drawText("KRAS", 128f, 120f, p)
        // Clean jersey back number near u=0 / u=1 seam (edges x=0 and x=256)
        p.textSize = 54f
        p.color = Color.argb(235, 255, 255, 255)
        val backNum = if (isGoalkeeper) "1" else listOf("9", "10", "7", "8")[skinToneIndex % 4]
        c.drawText(backNum, 4f, 152f, p)
        c.drawText(backNum, 252f, 152f, p)

        // 2. TAILORED SHORTS QUADRANT [256..512, 0..128]
        p.color = shCol
        c.drawRect(256f, 0f, 512f, 128f, p)
        p.color = acc
        c.drawRect(256f, 0f, 512f, 10f, p)
        c.drawRect(256f, 116f, 512f, 128f, p)
        // Vertical side piping stripes on shorts legs
        c.drawRect(316f, 0f, 326f, 128f, p)
        c.drawRect(442f, 0f, 452f, 128f, p)

        // 3. RIBBED KNEE-HIGH SOCKS QUADRANT [256..512, 128..256]
        p.color = prim
        c.drawRect(256f, 128f, 512f, 256f, p)
        // Subtle knit ribbing
        p.color = Color.argb(18, 0, 0, 0)
        for (y in 128 until 256 step 6) {
            c.drawRect(256f, y.toFloat(), 512f, (y + 2).toFloat(), p)
        }
        // Double athletic cuff rings near knee
        p.color = acc
        c.drawRect(256f, 136f, 512f, 148f, p)
        c.drawRect(256f, 156f, 512f, 164f, p)

        // 4. REALISTIC ATHLETIC FACE QUADRANT [0..256, 256..512] (front center at x=128)
        p.color = skin
        c.drawRect(0f, 256f, 256f, 512f, p)
        // Natural facial shading: forehead warmth, cheekbone glow, jaw/neck ambient shadow
        p.shader = RadialGradient(128f, 384f, 118f, Color.argb(32, 255, 224, 200), Color.argb(56, 52, 24, 14), Shader.TileMode.CLAMP)
        c.drawRect(0f, 256f, 256f, 512f, p)
        p.shader = null
        // Tapered hairline & sideburns framing temples
        p.color = hair
        c.drawRect(0f, 256f, 256f, 320f, p)
        c.drawRect(0f, 256f, 58f, 424f, p)
        c.drawRect(198f, 256f, 256f, 424f, p)
        // Soft eye-socket occlusion shadows
        p.color = Color.argb(42, 68, 34, 22)
        c.drawOval(RectF(88f, 360f, 122f, 384f), p)
        c.drawOval(RectF(134f, 360f, 168f, 384f), p)
        // Sculpted athletic eyebrows
        p.color = hair
        p.strokeWidth = 4.2f
        p.strokeCap = Paint.Cap.ROUND
        c.drawLine(91f, 359f, 118f, 363f, p)
        c.drawLine(138f, 363f, 165f, 359f, p)
        // Detailed eyes: warm sclera, iris, dark pupil, bright studio catchlight & upper lash line
        p.color = Color.rgb(242, 240, 238)
        c.drawOval(RectF(95f, 368f, 116f, 379f), p)
        c.drawOval(RectF(140f, 368f, 161f, 379f), p)
        p.color = Color.rgb(54, 38, 26)
        c.drawCircle(106f, 373.5f, 4.4f, p)
        c.drawCircle(150f, 373.5f, 4.4f, p)
        p.color = Color.rgb(14, 12, 12)
        c.drawCircle(106f, 373.5f, 2.2f, p)
        c.drawCircle(150f, 373.5f, 2.2f, p)
        p.color = Color.WHITE
        c.drawCircle(107.6f, 372.2f, 1.1f, p)
        c.drawCircle(151.6f, 372.2f, 1.1f, p)
        // Upper eyelid crease
        p.color = Color.argb(145, 36, 20, 14)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.0f
        c.drawArc(RectF(94f, 366f, 117f, 380f), 195f, 150f, false, p)
        c.drawArc(RectF(139f, 366f, 162f, 380f), 195f, 150f, false, p)
        p.style = Paint.Style.FILL
        // Nose bridge highlight & subtle nostril shadows
        p.color = Color.argb(38, 255, 240, 225)
        c.drawOval(RectF(124f, 374f, 132f, 398f), p)
        p.color = Color.argb(65, 62, 32, 18)
        c.drawCircle(122f, 401f, 3.0f, p)
        c.drawCircle(134f, 401f, 3.0f, p)
        // Natural athletic lips with upper/lower shading
        p.color = Color.rgb(154, 88, 78)
        c.drawOval(RectF(112f, 414f, 144f, 422f), p)
        p.color = Color.rgb(186, 114, 102)
        c.drawOval(RectF(114f, 419f, 142f, 426f), p)
        // Natural modern footballer trimmed beard / stubble on half the players
        if ((skinToneIndex + hairToneIndex) % 2 == 0) {
            p.color = Color.argb(54, Color.red(hair), Color.green(hair), Color.blue(hair))
            c.drawArc(RectF(86f, 394f, 170f, 468f), 12f, 156f, true, p)
        }

        // 5. TEXTURED HAIR QUADRANT [256..384, 256..384]
        p.color = hair
        c.drawRect(256f, 256f, 384f, 384f, p)
        p.color = Color.argb(36, 255, 255, 255)
        p.strokeWidth = 2.0f
        for (i in 0 until 24) {
            c.drawLine(258f + i * 5.2f, 256f, 265f + i * 5.2f, 384f, p)
        }

        // 6. SPEED FOOTBALL BOOTS QUADRANT [384..512, 256..384]
        p.color = Color.rgb(16, 20, 28)
        c.drawRect(384f, 256f, 512f, 384f, p)
        p.color = bootCol
        val bootStripe = Path().apply {
            moveTo(384f, 282f); lineTo(512f, 314f); lineTo(512f, 342f); lineTo(384f, 310f); close()
        }
        c.drawPath(bootStripe, p)
        // Bright boot heel accent & lace strip
        p.color = Color.WHITE
        c.drawRect(436f, 260f, 460f, 304f, p)

        // 7. EXPOSED SKIN LIMBS QUADRANT [256..384, 384..512]
        p.color = skin
        c.drawRect(256f, 384f, 384f, 512f, p)
        // Subtle muscle definition & knee shadow
        p.color = Color.argb(26, 68, 36, 20)
        c.drawRect(256f, 438f, 384f, 464f, p)

        // 8. HANDS / GOALKEEPER LATEX GLOVES QUADRANT [384..512, 384..512]
        if (isGoalkeeper) {
            // Pro white & neon padded latex goalkeeper gloves with black wrist strap!
            p.color = Color.rgb(245, 248, 252)
            c.drawRect(384f, 384f, 512f, 512f, p)
            p.color = Color.rgb(22, 26, 34)
            c.drawRect(384f, 384f, 512f, 410f, p) // Wrist strap
            p.color = bootCol
            c.drawRect(384f, 428f, 512f, 462f, p) // Backhand grip graphic
        } else {
            p.color = skin
            c.drawRect(384f, 384f, 512f, 512f, p)
        }

        return bmp
    }

    /**
     * Generates a 512x512 Tangent-Space Micro-Detail Normal Map for GLB footballers:
     * cloth knit weave on jersey & shorts, ribbed horizontal bumps on socks, and leather panel seams on boots.
     */
    fun createPlayerNormalMap(): Bitmap {
        val size = 512
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                var nx = 0f
                var ny = 0f
                when {
                    x < 256 && y < 256 -> {
                        // Breathable jersey fabric diamond micro-weave + collar seam
                        nx = sin(x * 1.15f) * 0.22f
                        ny = cos(y * 1.15f) * 0.22f
                        if (y in 14..20) ny += 0.55f
                    }
                    x >= 256 && y < 128 -> {
                        // Tailored shorts fabric weave
                        nx = sin(x * 0.9f) * 0.16f
                        ny = cos(y * 0.9f) * 0.16f
                    }
                    x >= 256 && y in 128..255 -> {
                        // Ribbed knee-high football socks
                        ny = sin(y * 1.35f) * 0.42f
                        nx = sin(x * 0.7f) * 0.10f
                    }
                    x >= 384 && y in 256..383 -> {
                        // Football boot speed-texture ridges
                        nx = sin((x + y) * 0.65f) * 0.28f
                        ny = cos((x - y) * 0.65f) * 0.22f
                    }
                    else -> {
                        // Smooth skin & hair
                        nx = sin(x * 0.5f) * 0.04f
                        ny = cos(y * 0.5f) * 0.04f
                    }
                }
                val nz = 1.0f
                val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz)
                val r = ((nx * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val g = ((ny * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                val b = ((nz * invLen * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)
                pixels[y * size + x] = Color.rgb(r, g, b)
            }
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    /**
     * Crisp translucent diamond-mesh football goal net texture.
     */
    fun createGoalNetTexture(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 246, 249, 252)
            strokeWidth = 3.0f
            style = Paint.Style.STROKE
        }
        val step = 32f
        var x = -size.toFloat()
        while (x < size * 2f) {
            c.drawLine(x, 0f, x + size, size.toFloat(), p)
            c.drawLine(x, size.toFloat(), x + size, 0f, p)
            x += step
        }
        return bmp
    }

    /**
     * Glossy thermal-bonded FIFA Size 5 pro match ball texture (512x512).
     */
    fun createProBallTexture(): Bitmap {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(248, 250, 253))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (row in 0 until 4) {
            for (col in 0 until 6) {
                val cx = (col + 0.5f) * (size / 6f)
                val cy = (row + 0.5f) * (size / 4f)
                p.style = Paint.Style.FILL
                p.color = if ((row + col) % 2 == 0) Color.rgb(18, 26, 40) else Color.rgb(0, 194, 98)
                c.drawCircle(cx, cy, if ((row + col) % 2 == 0) 27f else 13f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 3f
                p.color = Color.rgb(206, 214, 224)
                c.drawCircle(cx, cy, 35f, p)
            }
        }
        return bmp
    }

    /**
     * Luminous perimeter stadium LED advertising board ribbon texture.
     */
    fun createLedBoardTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(1024, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, 1024f, 0f,
            intArrayOf(Color.rgb(6, 18, 30), Color.rgb(0, 82, 48), Color.rgb(10, 22, 44), Color.rgb(6, 18, 30)),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, 1024f, 128f, p)
        p.shader = null
        p.color = Color.rgb(0, 230, 118)
        c.drawRect(0f, 0f, 1024f, 8f, p)
        p.color = Color.rgb(255, 193, 7)
        c.drawRect(0f, 120f, 1024f, 128f, p)
        p.color = Color.WHITE
        p.textSize = 54f
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        c.drawText("KRAS FC   ★   STADIUM ARENA   ★   KRAS FC", 512f, 82f, p)
        return bmp
    }

    /**
     * Realistic multi-part spectator surface atlas (hair, face shading, clothing fold shading + scarf, dark trousers).
     */
    fun createSpectatorTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Hair crown [0..52]
        p.color = Color.rgb(220, 220, 220)
        c.drawRect(0f, 0f, 128f, 52f, p)
        // Neutral shaded face [52..105] (modulated by per-instance diverse skin tone in shader)
        p.color = Color.rgb(245, 242, 238)
        c.drawRect(0f, 52f, 128f, 105f, p)
        p.color = Color.argb(95, 50, 38, 30)
        c.drawCircle(52f, 78f, 4f, p)
        c.drawCircle(76f, 78f, 4f, p)
        c.drawRect(56f, 92f, 72f, 96f, p)
        // Shaded stadium jacket / jersey base [105..205] (tinted per-instance)
        p.shader = LinearGradient(0f, 105f, 0f, 205f, Color.rgb(248, 248, 250), Color.rgb(184, 188, 196), Shader.TileMode.CLAMP)
        c.drawRect(0f, 105f, 128f, 205f, p)
        p.shader = null
        // Supporter scarf collar accent
        p.color = Color.rgb(255, 214, 72)
        c.drawRect(0f, 106f, 128f, 120f, p)
        // Dark trousers / jeans [205..256]
        p.color = Color.rgb(30, 36, 48)
        c.drawRect(0f, 205f, 128f, 256f, p)
        return bmp
    }

    /**
     * Soft elongated directional ground shadow texture (projected along sun/floodlight vector).
     */
    fun createSoftShadowTexture(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            64f, 64f, 62f,
            intArrayOf(Color.argb(155, 0, 8, 4), Color.argb(82, 0, 8, 4), Color.TRANSPARENT),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(64f, 64f, 62f, p)
        return bmp
    }

    /**
     * Tight dark Contact Shadow / Ground Ambient Occlusion disc directly under cleats & 22cm ball.
     */
    fun createContactShadowTexture(): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            32f, 32f, 30f,
            intArrayOf(Color.argb(218, 0, 5, 2), Color.argb(115, 0, 6, 3), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(32f, 32f, 30f, p)
        return bmp
    }
}
