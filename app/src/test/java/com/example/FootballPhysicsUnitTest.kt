package com.example

import com.example.data.Formation
import com.example.data.KrasRepository
import com.example.data.MatchWeather
import com.example.data.OriginalClubCatalog
import com.example.engine.BallState
import com.example.engine.FootballPhysicsAndRules
import com.example.engine.PitchDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootballPhysicsUnitTest {

    @Test
    fun ballCrossingRightGoalLineInsideFrameScoresHomeGoal() {
        val ball = BallState().apply {
            x = PitchDimensions.HALF_LENGTH - 0.5f
            y = 1.1f
            z = 0.0f
            vx = 24f
            vy = 0f
            vz = 0f
            ownerIndex = -1
        }
        var scoredHome = false
        repeat(10) {
            val ev = FootballPhysicsAndRules.stepBallPhysics(ball, 0.016f, MatchWeather.CLEAR, trainingMode = false)
            if (ev is FootballPhysicsAndRules.BallBoundaryEvent.GoalScored && ev.scoringTeamIsHome) {
                scoredHome = true
            }
        }
        assertTrue("Ball shot into right goal should register a home goal", scoredHome)
    }

    @Test
    fun magnusSpinCurvesBallLaterally() {
        val ball = BallState().apply {
            x = 20f
            y = 2.0f
            z = 0f
            vx = 22f
            vy = 2f
            vz = 0f
            spinY = 9.0f
            ownerIndex = -1
        }
        repeat(15) {
            FootballPhysicsAndRules.stepBallPhysics(ball, 0.016f, MatchWeather.CLEAR, trainingMode = true)
        }
        assertTrue("Positive sidespin should curve ball laterally", ball.vz > 0.1f)
    }

    @Test
    fun starterSquadCalculatesValidOvrAndChemistry() {
        val starters = OriginalClubCatalog.starterEntities()
        val ovr = KrasRepository.calculateTeamOvr(starters)
        val chem = KrasRepository.calculateChemistry(starters, Formation.F_433)
        assertTrue("Starter team OVR should be between 70 and 85", ovr in 70..85)
        assertTrue("Starter 4-3-3 chemistry should be high", chem >= 90)
        assertEquals(15, starters.size)
    }
}
