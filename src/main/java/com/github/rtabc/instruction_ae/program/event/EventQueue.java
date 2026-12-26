package com.github.rtabc.instruction_ae.program.event;

import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Bounded FIFO event queue owned by one runtime.
 *
 * <p>Bounded on purpose: a misbehaving event source must never grow without limit. When the
 * queue is full the oldest event is dropped and counted, never thrown.</p>
 */
public final class EventQueue {

    public static final int DEFAULT_CAPACITY = 256;

    private final ArrayDeque<ProgramEvent> events;
    private final int capacity;
    private long dropped;

    public EventQueue() {
        this(DEFAULT_CAPACITY);
    }

    public EventQueue(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
        this.events = new ArrayDeque<>(capacity);
    }

    /**
     * Appends an event, dropping the oldest one when the queue is full.
     *
     * @return true when the event was queued without dropping anything
     */
    public boolean offer(ProgramEvent event) {
        Objects.requireNonNull(event, "event");
        boolean lost = false;
        while (events.size() >= capacity) {
            events.pollFirst();
            dropped++;
            lost = true;
        }
        events.addLast(event);
        return !lost;
    }

    public ProgramEvent poll() {
        return events.pollFirst();
    }

    public boolean isEmpty() {
        return events.isEmpty();
    }

    public int size() {
        return events.size();
    }

    public long droppedCount() {
        return dropped;
    }

    /** Whether an event with this topic is already waiting, used for coalescing. */
    public boolean hasTopic(String topic) {
        for (ProgramEvent event : events) {
            if (event.topic().equals(topic)) {
                return true;
            }
        }
        return false;
    }

    public void clear() {
        events.clear();
    }

    /** Removes only events of one topic, preserving one-shot events of other topics. */
    public void clearTopic(String topic) {
        events.removeIf(event -> event.topic().equals(topic));
    }
}
