package com.github.rtabc.instruction_ae.program.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TickScheduleTest {

    @Test
    void phaseFitsOneOfTwentySlots() {
        assertEquals(0, TickSchedule.phaseOf(0));
        assertEquals(19, TickSchedule.phaseOf(-1));
        assertEquals(0, TickSchedule.phaseOf(20));
        assertEquals(15, TickSchedule.phaseOf(Integer.MIN_VALUE + 3));
    }

    @Test
    void everyPhaseIsDueExactlyOncePerPeriod() {
        for (int phase = 0; phase < TickSchedule.PERIOD_TICKS; phase++) {
            int matches = 0;
            for (long gameTime = 0; gameTime < TickSchedule.PERIOD_TICKS; gameTime++) {
                if (TickSchedule.isDue(gameTime, phase)) {
                    matches++;
                }
            }
            assertEquals(1, matches, "phase " + phase + " must fire once per period");
        }
    }

    @Test
    void dueTimesRepeatEveryPeriod() {
        int phase = 7;
        assertTrue(TickSchedule.isDue(13L, phase));
        assertTrue(TickSchedule.isDue(33L, phase));
        assertFalse(TickSchedule.isDue(14L, phase));
    }

    @Test
    void negativeGameTimeStillBehaves() {
        assertTrue(TickSchedule.isDue(-20L, 0));
        assertFalse(TickSchedule.isDue(-19L, 0));
    }
}
