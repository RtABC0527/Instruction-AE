package com.github.rtabc.instruction_ae.program.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventQueueTest {

    @Test
    void keepsFifoOrder() {
        EventQueue queue = new EventQueue(4);

        assertTrue(queue.offer(new ProgramTickEvent(1L, 1L)));
        assertTrue(queue.offer(new ProgramTickEvent(2L, 2L)));

        assertEquals(1L, queue.poll().gameTime());
        assertEquals(2L, queue.poll().gameTime());
        assertNull(queue.poll());
        assertTrue(queue.isEmpty());
    }

    @Test
    void dropsOldestWhenFull() {
        EventQueue queue = new EventQueue(3);

        for (int i = 0; i < 5; i++) {
            queue.offer(new ProgramTickEvent(i, i));
        }

        assertEquals(3, queue.size());
        assertEquals(2L, queue.droppedCount());
        // The two oldest events are gone, the surviving window is 2..4.
        assertEquals(2L, queue.poll().gameTime());
        assertEquals(3L, queue.poll().gameTime());
        assertEquals(4L, queue.poll().gameTime());
    }

    @Test
    void offerReportsOverflow() {
        EventQueue queue = new EventQueue(1);

        assertTrue(queue.offer(new ProgramTickEvent(0L, 0L)));
        assertFalse(queue.offer(new ProgramTickEvent(1L, 1L)), "second offer must report the drop");
    }

    @Test
    void reportsTopicPresence() {
        EventQueue queue = new EventQueue(2);

        assertFalse(queue.hasTopic(ProgramTickEvent.TOPIC));
        queue.offer(new ProgramTickEvent(0L, 0L));
        assertTrue(queue.hasTopic(ProgramTickEvent.TOPIC));
        assertFalse(queue.hasTopic("grid:state"));
    }

    @Test
    void clearForgetsPendingEventsButNotCounters() {
        EventQueue queue = new EventQueue(2);
        queue.offer(new ProgramTickEvent(0L, 0L));
        queue.offer(new ProgramTickEvent(1L, 1L));
        queue.offer(new ProgramTickEvent(2L, 2L));

        queue.clear();

        assertTrue(queue.isEmpty());
        assertEquals(1L, queue.droppedCount());
    }
}
