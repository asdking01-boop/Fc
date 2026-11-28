package com.example.engine

import com.example.data.MatchWeather
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure physics, collision, goal-line, out-of-bounds, and football rule evaluator.
 */
object FootballPhysicsAndRules {

    const val GRAVITY = -16.8f
    private const val GROUND_RESTITUTION = 0.56f
    private const val AIR_DRAG = 0.24f

    sealed class BallBoundaryEvent {
        data object None : BallBoundaryEvent()
        data class GoalScored(val scoringTeamIsHome: Boolean) : BallBoundaryEvent()
        data object PostClang : BallBoundaryEvent()
        data class OutOfBounds(
            val setPiece: SetPieceType,
            val spotX: Float,
            val spotZ: Float,
            val awardedToHome: Boolean
        ) : BallBoundaryEvent()
    }

    fun stepBallPhysics(
        ball: BallState,
        dt: Float,
        weather: MatchWeather,
        trainingMode: Boolean
    ): BallBoundaryEvent {
        if (ball.pickupCooldown > 0f) {
            ball.pickupCooldown = (ball.pickupCooldown - dt).coerceAtLeast(0f)
        }
        if (ball.ownerIndex >= 0) {
            return BallBoundaryEvent.None
        }

        // Magnus curve force from sidespin when airborne or moving fast
        val horizSpeed = hypot(ball.vx, ball.vz)
        if (horizSpeed > 2.0f && abs(ball.spinY) > 0.05f) {
            val nx = -ball.vz / horizSpeed
            val nz = ball.vx / horizSpeed
            val magnus = ball.spinY * horizSpeed * 0.14f
            ball.vx += nx * magnus * dt
            ball.vz += nz * magnus * dt
            ball.spinY *= (1f - 0.65f * dt).coerceAtLeast(0f)
        }

        // Gravity & air drag
        ball.vy += GRAVITY * dt
        val dragFactor = (1f - AIR_DRAG * dt).coerceAtLeast(0.85f)
        ball.vx *= dragFactor
        ball.vz *= dragFactor

        val prevX = ball.x
        ball.x += ball.vx * dt
        ball.y += ball.vy * dt
        ball.z += ball.vz * dt

        // Ground collision & grass rolling friction (wet grass skids faster)
        val grassFriction = if (weather == MatchWeather.RAIN) 1.05f else 1.48f
        if (ball.y <= PitchDimensions.BALL_RADIUS) {
            ball.y = PitchDimensions.BALL_RADIUS
            if (ball.vy < -1.2f) {
                ball.vy = -ball.vy * GROUND_RESTITUTION
                if (weather == MatchWeather.RAIN) {
                    ball.vx *= 1.04f
                    ball.vz *= 1.04f
                }
            } else {
                ball.vy = 0f
                val rollDecay = (1f - grassFriction * dt).coerceAtLeast(0f)
                ball.vx *= rollDecay
                ball.vz *= rollDecay
                if (hypot(ball.vx, ball.vz) < 0.08f) {
                    ball.vx = 0f
                    ball.vz = 0f
                }
            }
        }

        // Visual ball spin rotation proportional to travel velocity
        ball.rotZ -= (ball.vx * dt) / PitchDimensions.BALL_RADIUS
        ball.rotX += (ball.vz * dt) / PitchDimensions.BALL_RADIUS

        // Goalpost & crossbar collisions at both ends (+/- HALF_LENGTH)
        val postResult = resolveGoalFrameCollisions(ball, prevX)
        if (postResult != BallBoundaryEvent.None) {
            return postResult
        }

        // Goal detection: crossed X = +HALF_LENGTH (Home scores!) or -HALF_LENGTH (Away scores!)
        val inGoalMouthZ = abs(ball.z) < (PitchDimensions.GOAL_HALF_WIDTH - PitchDimensions.BALL_RADIUS * 0.4f)
        val underBar = ball.y < (PitchDimensions.GOAL_HEIGHT - PitchDimensions.BALL_RADIUS * 0.3f)

        if (ball.x > PitchDimensions.HALF_LENGTH + 0.12f && inGoalMouthZ && underBar) {
            dampenInGoalNet(ball, 1f)
            return BallBoundaryEvent.GoalScored(scoringTeamIsHome = true)
        }
        if (ball.x < -PitchDimensions.HALF_LENGTH - 0.12f && inGoalMouthZ && underBar) {
            dampenInGoalNet(ball, -1f)
            return BallBoundaryEvent.GoalScored(scoringTeamIsHome = false)
        }

        if (trainingMode) {
            // Soft bounce off perimeter walls in Training Arena so ball stays playable
            if (abs(ball.x) > PitchDimensions.HALF_LENGTH) {
                ball.x = sign(ball.x) * PitchDimensions.HALF_LENGTH
                ball.vx = -ball.vx * 0.6f
            }
            if (abs(ball.z) > PitchDimensions.HALF_WIDTH) {
                ball.z = sign(ball.z) * PitchDimensions.HALF_WIDTH
                ball.vz = -ball.vz * 0.6f
            }
            return BallBoundaryEvent.None
        }

        // Sideline Throw-In
        if (abs(ball.z) > PitchDimensions.HALF_WIDTH + 0.35f) {
            val spotX = ball.x.coerceIn(-PitchDimensions.HALF_LENGTH + 2f, PitchDimensions.HALF_LENGTH - 2f)
            val spotZ = sign(ball.z) * (PitchDimensions.HALF_WIDTH - 0.5f)
            val awardedToHome = (ball.lastTouchTeam != 0)
            return BallBoundaryEvent.OutOfBounds(SetPieceType.THROW_IN, spotX, spotZ, awardedToHome)
        }

        // Goal-line Corner Kick or Goal Kick (missed outside goal frame or over crossbar)
        if (abs(ball.x) > PitchDimensions.HALF_LENGTH + 0.45f) {
            val isRightGoalLine = ball.x > 0f // Away defends right goal (+X), Home defends left (-X)
            val lastTouchWasHome = (ball.lastTouchTeam == 0)
            return if (isRightGoalLine) {
                if (lastTouchWasHome) {
                    // Home kicked it out behind Away's goal -> Away Goal Kick
                    BallBoundaryEvent.OutOfBounds(
                        SetPieceType.GOAL_KICK,
                        PitchDimensions.HALF_LENGTH - 5.5f,
                        if (ball.z >= 0f) 4.5f else -4.5f,
                        awardedToHome = false
                    )
                } else {
                    // Away deflected behind own goal -> Home Corner Kick
                    BallBoundaryEvent.OutOfBounds(
                        SetPieceType.CORNER_KICK,
                        PitchDimensions.HALF_LENGTH - 0.8f,
                        if (ball.z >= 0f) PitchDimensions.HALF_WIDTH - 0.8f else -PitchDimensions.HALF_WIDTH + 0.8f,
                        awardedToHome = true
                    )
                }
            } else {
                if (!lastTouchWasHome) {
                    // Away kicked out behind Home's goal -> Home Goal Kick
                    BallBoundaryEvent.OutOfBounds(
                        SetPieceType.GOAL_KICK,
                        -PitchDimensions.HALF_LENGTH + 5.5f,
                        if (ball.z >= 0f) 4.5f else -4.5f,
                        awardedToHome = true
                    )
                } else {
                    // Home deflected behind own goal -> Away Corner Kick
                    BallBoundaryEvent.OutOfBounds(
                        SetPieceType.CORNER_KICK,
                        -PitchDimensions.HALF_LENGTH + 0.8f,
                        if (ball.z >= 0f) PitchDimensions.HALF_WIDTH - 0.8f else -PitchDimensions.HALF_WIDTH + 0.8f,
                        awardedToHome = false
                    )
                }
            }
        }

        return BallBoundaryEvent.None
    }

    private fun resolveGoalFrameCollisions(ball: BallState, prevX: Float): BallBoundaryEvent {
        val postRadius = 0.14f + PitchDimensions.BALL_RADIUS
        for (sideSign in floatArrayOf(-1f, 1f)) {
            val goalX = sideSign * PitchDimensions.HALF_LENGTH
            // Check left and right goalposts
            if (ball.y <= PitchDimensions.GOAL_HEIGHT + postRadius) {
                for (postZSign in floatArrayOf(-1f, 1f)) {
                    val postZ = postZSign * PitchDimensions.GOAL_HALF_WIDTH
                    val dx = ball.x - goalX
                    val dz = ball.z - postZ
                    val dist = sqrt(dx * dx + dz * dz)
                    if (dist < postRadius && dist > 0.001f) {
                        val nx = dx / dist
                        val nz = dz / dist
                        ball.x = goalX + nx * postRadius
                        ball.z = postZ + nz * postRadius
                        val dot = ball.vx * nx + ball.vz * nz
                        if (dot < 0f) {
                            ball.vx = (ball.vx - 2f * dot * nx) * 0.72f
                            ball.vz = (ball.vz - 2f * dot * nz) * 0.72f
                            return BallBoundaryEvent.PostClang
                        }
                    }
                }
            }
            // Check crossbar
            if (abs(ball.z) <= PitchDimensions.GOAL_HALF_WIDTH + postRadius) {
                val dx = ball.x - goalX
                val dy = ball.y - PitchDimensions.GOAL_HEIGHT
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < postRadius && dist > 0.001f && abs(prevX - goalX) < 3.5f) {
                    val nx = dx / dist
                    val ny = dy / dist
                    ball.x = goalX + nx * postRadius
                    ball.y = PitchDimensions.GOAL_HEIGHT + ny * postRadius
                    val dot = ball.vx * nx + ball.vy * ny
                    if (dot < 0f) {
                        ball.vx = (ball.vx - 2f * dot * nx) * 0.72f
                        ball.vy = (ball.vy - 2f * dot * ny) * 0.72f
                        return BallBoundaryEvent.PostClang
                    }
                }
            }
        }
        return BallBoundaryEvent.None
    }

    private fun dampenInGoalNet(ball: BallState, sideSign: Float) {
        val backNetX = sideSign * (PitchDimensions.HALF_LENGTH + PitchDimensions.GOAL_DEPTH - PitchDimensions.BALL_RADIUS)
        if (sideSign > 0f && ball.x > backNetX) {
            ball.x = backNetX
            ball.vx = -abs(ball.vx) * 0.18f
            ball.vz *= 0.35f
        } else if (sideSign < 0f && ball.x < backNetX) {
            ball.x = backNetX
            ball.vx = abs(ball.vx) * 0.18f
            ball.vz *= 0.35f
        }
    }

    fun resolvePlayerCollisions(players: List<MatchPlayer>) {
        val minDist = PitchDimensions.PLAYER_RADIUS * 2.0f
        val minDistSq = minDist * minDist
        for (i in players.indices) {
            val a = players[i]
            if (a.redCarded) continue
            for (j in i + 1 until players.size) {
                val b = players[j]
                if (b.redCarded) continue
                val dx = b.x - a.x
                val dz = b.z - a.z
                val distSq = dx * dx + dz * dz
                if (distSq < minDistSq && distSq > 0.0001f) {
                    val dist = sqrt(distSq)
                    val overlap = (minDist - dist) * 0.5f
                    val nx = dx / dist
                    val nz = dz / dist
                    a.x -= nx * overlap
                    a.z -= nz * overlap
                    b.x += nx * overlap
                    b.z += nz * overlap
                }
            }
        }
    }

    /**
     * Computes second-last defender X line for offside detection at moment of pass.
     */
    fun computeSecondLastDefenderX(players: List<MatchPlayer>, attackingHome: Boolean): Float {
        val defenders = players.filter { it.isHome != attackingHome && !it.redCarded }
        if (defenders.size < 2) return if (attackingHome) PitchDimensions.HALF_LENGTH else -PitchDimensions.HALF_LENGTH
        val sorted = if (attackingHome) {
            defenders.sortedByDescending { it.x }
        } else {
            defenders.sortedBy { it.x }
        }
        return sorted[1].x
    }

    fun isReceiverOffside(receiver: MatchPlayer, ball: BallState): Boolean {
        if (!ball.lastPassWasAttacking) return false
        val attackingHome = (ball.lastTouchTeam == 0)
        if (receiver.isHome != attackingHome) return false
        return if (attackingHome) {
            receiver.x > 0.5f && receiver.x > ball.offsideDefenderX + 0.65f
        } else {
            receiver.x < -0.5f && receiver.x < ball.offsideDefenderX - 0.65f
        }
    }

    fun angleBetween(fromX: Float, fromZ: Float, toX: Float, toZ: Float): Float =
        atan2(toZ - fromZ, toX - fromX)

    fun lerpAngle(current: Float, target: Float, alpha: Float): Float {
        var diff = target - current
        while (diff > Math.PI) diff -= (2.0 * Math.PI).toFloat()
        while (diff < -Math.PI) diff += (2.0 * Math.PI).toFloat()
        return current + diff * alpha.coerceIn(0f, 1f)
    }

    fun isInsidePenaltyBox(x: Float, z: Float, defendedByHome: Boolean): Boolean {
        val inZ = abs(z) <= PitchDimensions.PENALTY_BOX_Z
        return if (defendedByHome) {
            inZ && x <= -PitchDimensions.PENALTY_BOX_X
        } else {
            inZ && x >= PitchDimensions.PENALTY_BOX_X
        }
    }

    fun unitVec(angle: Float): Pair<Float, Float> = cos(angle) to sin(angle)
}
