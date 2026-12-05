package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandlerRegistryTest {

    @Test
    void everyEventIntervalAlwaysFires() {
        assertTrue(HandlerRegistry.isDue(HandlerRegistry.EVERY_EVENT, 0L));
        assertTrue(HandlerRegistry.isDue(HandlerRegistry.EVERY_EVENT, 12_345L));
        assertTrue(HandlerRegistry.isDue(-5, 7L), "negative intervals are treated as every event");
    }

    @Test
    void intervalUsesGameTimeMultiples() {
        assertTrue(HandlerRegistry.isDue(20, 0L));
        assertTrue(HandlerRegistry.isDue(20, 20L));
        assertTrue(HandlerRegistry.isDue(20, 100L));
        assertFalse(HandlerRegistry.isDue(20, 21L));
        assertFalse(HandlerRegistry.isDue(20, 39L));
    }

    @Test
    void intervalOneFiresEveryTime() {
        for (long gameTime = 0; gameTime < 10; gameTime++) {
            assertTrue(HandlerRegistry.isDue(1, gameTime));
        }
    }
}
