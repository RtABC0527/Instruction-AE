package com.github.rtabc.instruction_ae.program.event;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventBusTest {

    private final EventBus bus = EventBus.get();

    @AfterEach
    void tearDown() {
        bus.clear();
    }

    @Test
    void ignoresUnsubscribedTargets() {
        FakeSink sink = new FakeSink(ProgramTickEvent.TOPIC);

        assertFalse(bus.publish(sink, new ProgramTickEvent(0L, 0L)));
        assertEquals(0, sink.queue().size());
    }

    @Test
    void deliversToSubscribers() {
        FakeSink sink = new FakeSink(ProgramTickEvent.TOPIC);
        bus.subscribe(sink);

        assertTrue(bus.publish(sink, new ProgramTickEvent(0L, 0L)));
        assertEquals(1, sink.queue().size());
        assertEquals(ProgramTickEvent.TOPIC, sink.queue().poll().topic());
    }

    @Test
    void coalescesPendingTicks() {
        FakeSink sink = new FakeSink(ProgramTickEvent.TOPIC);
        bus.subscribe(sink);

        assertTrue(bus.publish(sink, new ProgramTickEvent(0L, 1L)));
        assertFalse(bus.publish(sink, new ProgramTickEvent(0L, 2L)), "a pending tick already covers this tick");
        assertEquals(1, sink.queue().size());
    }

    @Test
    void allowsAPendingTickToBeReplacedAfterDispatch() {
        FakeSink sink = new FakeSink(ProgramTickEvent.TOPIC);
        bus.subscribe(sink);

        bus.publish(sink, new ProgramTickEvent(0L, 1L));
        sink.queue().poll();

        assertTrue(bus.publish(sink, new ProgramTickEvent(1L, 2L)));
    }

    @Test
    void stopsDeliveryAfterUnsubscribe() {
        FakeSink sink = new FakeSink(ProgramTickEvent.TOPIC);
        bus.subscribe(sink);
        assertEquals(1, bus.subscriberCount());

        bus.unsubscribe(sink);

        assertEquals(0, bus.subscriberCount());
        assertFalse(bus.publish(sink, new ProgramTickEvent(0L, 0L)));
    }

    private static final class FakeSink implements ProgramEventSink {

        private final Set<String> topics;
        private final EventQueue queue = new EventQueue(4);

        private FakeSink(String... topics) {
            this.topics = Set.of(topics);
        }

        @Override
        public Set<String> subscribedTopics() {
            return topics;
        }

        @Override
        public EventQueue queue() {
            return queue;
        }
    }
}
