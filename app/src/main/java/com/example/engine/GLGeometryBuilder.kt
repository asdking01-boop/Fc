package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural 3D mesh buffers (position + normal + uv) and high-res stadium pitch texture builder.
 */
object GLGeometryBuilder {

    data class Mesh(
        val vertexBuffer: FloatBuffer, // Interleaved: x, y, z, nx, ny, nz, u, v (8 floats / vertex)
        val vertexCount: Int
    )

    fun floatBufferOf(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    /**
     * Unit box centered at origin [-0.5..0.5] on all axes with smooth per-face normals.
     */
    fun buildUnitBox(): Mesh {
        val verts = ArrayList<Float>(36 * 8)
        fun quad(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            fun push(x: Float, y: Float, z: Float, u: Float, v: Float) {
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(u); verts.add(v)
            }
            push(x0, y0, z0, 0f, 0f)
            push(x1, y1, z1, 1f, 0f)
            push(x2, y2, z2, 1f, 1f)
            push(x0, y0, z0, 0f, 0f)
            push(x2, y2, z2, 1f, 1f)
            push(x3, y3, z3, 0f, 1f)
        }
        val h = 0.5f
        // Front (+Z)
        quad(-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0f, 0f, 1f)
        // Back (-Z)
        quad(h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0f, 0f, -1f)
        // Left (-X)
        quad(-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1f, 0f, 0f)
        // Right (+X)
        quad(h, -h, h, h, -h, -h, h, h, -h, h, h, h, 1f, 0f, 0f)
        // Top (+Y)
        quad(-h, h, h, h, h, h, h, h, -h, -h, h, -h, 0f, 1f, 0f)
        // Bottom (-Y)
        quad(-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0f, -1f, 0f)

        val arr = verts.toFloatArray()
        return Mesh(floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Horizontal quad on Y=0 spanning [-0.5..0.5] in X and Z with UV [0..1].
     */
    fun buildGroundQuad(): Mesh {
        val data = floatArrayOf(
            -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            -0.5f, 0f, 0.5f, 0f, 1f, 0f, 0f, 1f,
            0.5f, 0f, 0.5f, 0f, 1f, 0f, 1f, 1f,
            -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0f, 0.5f, 0f, 1f, 0f, 1f, 1f,
            0.5f, 0f, -0.5f, 0f, 1f, 0f, 1f, 0f
        )
        return Mesh(floatBufferOf(data), 6)
    }

    /**
     * Flat disc on Y=0 of radius 1.0 (used for soft player shadows & ball shadow).
     */
    fun buildDisc(segments: Int = 20): Mesh {
        val verts = ArrayList<Float>(segments * 3 * 8)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            fun push(x: Float, z: Float) {
                verts.add(x); verts.add(0f); verts.add(z)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(0.5f); verts.add(0.5f)
            }
            push(0f, 0f)
            push(cos(a1), sin(a1))
            push(cos(a0), sin(a0))
        }
        val arr = verts.toFloatArray()
        return Mesh(floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Flat hollow ring on Y=0 (inner radius 0.72, outer 1.0) for active player selection indicator.
     */
    fun buildRing(segments: Int = 24, innerRadius: Float = 0.72f): Mesh {
        val verts = ArrayList<Float>(segments * 6 * 8)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            fun push(x: Float, z: Float) {
                verts.add(x); verts.add(0f); verts.add(z)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(0.5f); verts.add(0.5f)
            }
            push(c0 * innerRadius, s0 * innerRadius)
            push(c0, s0)
            push(c1, s1)
            push(c0 * innerRadius, s0 * innerRadius)
            push(c1, s1)
            push(c1 * innerRadius, s1 * innerRadius)
        }
        val arr = verts.toFloatArray()
        return Mesh(floatBufferOf(arr), arr.size / 8)
    }

    /**
     * UV sphere of radius 1.0 (for football, player heads, targets).
     */
    fun buildSphere(stacks: Int = 10, slices: Int = 14): Mesh {
        val verts = ArrayList<Float>(stacks * slices * 6 * 8)
        for (i in 0 until stacks) {
            val phi0 = (PI * i / stacks).toFloat()
            val phi1 = (PI * (i + 1) / stacks).toFloat()
            for (j in 0 until slices) {
                val th0 = (2.0 * PI * j / slices).toFloat()
                val th1 = (2.0 * PI * (j + 1) / slices).toFloat()
                fun push(phi: Float, th: Float, u: Float, v: Float) {
                    val x = sin(phi) * cos(th)
                    val y = cos(phi)
                    val z = sin(phi) * sin(th)
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(x); verts.add(y); verts.add(z)
                    verts.add(u); verts.add(v)
                }
                val u0 = j.toFloat() / slices
                val u1 = (j + 1).toFloat() / slices
                val v0 = i.toFloat() / stacks
                val v1 = (i + 1).toFloat() / stacks
                push(phi0, th0, u0, v0)
                push(phi1, th0, u0, v1)
                push(phi1, th1, u1, v1)
                push(phi0, th0, u0, v0)
                push(phi1, th1, u1, v1)
                push(phi0, th1, u1, v0)
            }
        }
        val arr = verts.toFloatArray()
        return Mesh(floatBufferOf(arr), arr.size / 8)
    }

    /**
     * Generates a crisp 1024x1024 procedural mowed stadium grass texture with full FIFA-proportioned pitch lines.
     */
    fun createPitchTextureBitmap(isRainy: Boolean): Bitmap {
        val w = 1024
        val h = 1024
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Outer apron turf (deep stadium green)
        val apronColor = if (isRainy) Color.rgb(18, 66, 36) else Color.rgb(22, 82, 43)
        canvas.drawColor(apronColor)

        // Playable pitch rectangle inside apron margin (margin = 7% on each edge)
        val left = w * 0.07f
        val right = w * 0.93f
        val top = h * 0.08f
        val bottom = h * 0.92f
        val pitchW = right - left
        val pitchH = bottom - top

        // 18 crisp alternating mowed grass stripes
        val stripeCount = 18
        val stripeW = pitchW / stripeCount
        val lightGrass = if (isRainy) Color.rgb(34, 118, 57) else Color.rgb(44, 146, 68)
        val darkGrass = if (isRainy) Color.rgb(26, 98, 47) else Color.rgb(34, 122, 56)

        for (i in 0 until stripeCount) {
            paint.color = if (i % 2 == 0) lightGrass else darkGrass
            paint.style = Paint.Style.FILL
            canvas.drawRect(left + i * stripeW, top, left + (i + 1) * stripeW + 1f, bottom, paint)
        }

        // Subtle cross-mow shading bands for hyper-realistic stadium pitch feel
        paint.color = Color.argb(14, 255, 255, 255)
        val bandH = pitchH / 8f
        for (j in 0 until 8 step 2) {
            canvas.drawRect(left, top + j * bandH, right, top + (j + 1) * bandH, paint)
        }

        // Crisp white stadium chalk pitch lines
        paint.color = Color.argb(235, 245, 250, 248)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5.5f

        // Outer touchlines & goal lines
        canvas.drawRect(left, top, right, bottom, paint)
        // Halfway line
        val midX = (left + right) * 0.5f
        val midY = (top + bottom) * 0.5f
        canvas.drawLine(midX, top, midX, bottom, paint)

        // Center circle (9.15m / 105m ratio)
        val circleRx = pitchW * (9.15f / 105f)
        val circleRy = pitchH * (9.15f / 68f)
        canvas.drawOval(RectF(midX - circleRx, midY - circleRy, midX + circleRx, midY + circleRy), paint)

        // Center spot
        paint.style = Paint.Style.FILL
        canvas.drawCircle(midX, midY, 6f, paint)

        // Penalty areas (16.5m x 40.32m) & 6-yard boxes (5.5m x 18.32m)
        paint.style = Paint.Style.STROKE
        val penW = pitchW * (16.5f / 105f)
        val penH = pitchH * (40.32f / 68f)
        val sixW = pitchW * (5.5f / 105f)
        val sixH = pitchH * (18.32f / 68f)
        val spotDist = pitchW * (11.0f / 105f)

        // Left penalty area
        canvas.drawRect(left, midY - penH * 0.5f, left + penW, midY + penH * 0.5f, paint)
        canvas.drawRect(left, midY - sixH * 0.5f, left + sixW, midY + sixH * 0.5f, paint)
        // Left D-arc
        canvas.drawArc(
            RectF(left + spotDist - circleRx, midY - circleRy, left + spotDist + circleRx, midY + circleRy),
            -52f, 104f, false, paint
        )

        // Right penalty area
        canvas.drawRect(right - penW, midY - penH * 0.5f, right, midY + penH * 0.5f, paint)
        canvas.drawRect(right - sixW, midY - sixH * 0.5f, right, midY + sixH * 0.5f, paint)
        // Right D-arc
        canvas.drawArc(
            RectF(right - spotDist - circleRx, midY - circleRy, right - spotDist + circleRx, midY + circleRy),
            128f, 104f, false, paint
        )

        // Penalty spots
        paint.style = Paint.Style.FILL
        canvas.drawCircle(left + spotDist, midY, 5.5f, paint)
        canvas.drawCircle(right - spotDist, midY, 5.5f, paint)

        // Corner arcs
        paint.style = Paint.Style.STROKE
        val cr = 20f
        canvas.drawArc(RectF(left - cr, top - cr, left + cr, top + cr), 0f, 90f, false, paint)
        canvas.drawArc(RectF(right - cr, top - cr, right + cr, top + cr), 90f, 90f, false, paint)
        canvas.drawArc(RectF(left - cr, bottom - cr, left + cr, bottom + cr), 270f, 90f, false, paint)
        canvas.drawArc(RectF(right - cr, bottom - cr, right + cr, bottom + cr), 180f, 90f, false, paint)

        return bmp
    }

    /**
     * Generates a classic pro-match paneled football texture (white panels + obsidian/emerald geometric accents).
     */
    fun createBallTextureBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(245, 248, 252))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (row in 0 until 4) {
            for (col in 0 until 6) {
                val cx = (col + 0.5f) * (size / 6f)
                val cy = (row + 0.5f) * (size / 4f)
                paint.color = if ((row + col) % 2 == 0) Color.rgb(16, 26, 40) else Color.rgb(0, 210, 110)
                canvas.drawCircle(cx, cy, if ((row + col) % 2 == 0) 15f else 9f, paint)
            }
        }
        return bmp
    }
}
