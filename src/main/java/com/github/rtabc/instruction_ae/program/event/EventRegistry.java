package com.github.rtabc.instruction_ae.program.event;

import com.github.rtabc.instruction_ae.program.program.convert.ProgramFunction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The handlers a script registered through {@code API.on/once}.
 *
 * <p>Handlers are language-neutral {@link ProgramFunction}s kept alive by the session; the
 * registry only records which topic (and how often) each one wants.</p>
 */
public final class EventRegistry {

    /** Fire on every event of the topic. */
    public static final int EVERY_EVENT = 0;

    private final List<EventHandler> eventHandlers = new ArrayList<>();

    public EventHandler register(String topic, int intervalTicks, ProgramFunction function, boolean once) {
        EventHandler eventHandler = new EventHandler(topic, intervalTicks, function, once);
        eventHandlers.add(eventHandler);
        return eventHandler;
    }

    public void unregister(EventHandler eventHandler) {
        eventHandlers.remove(eventHandler);
    }

    public boolean isEmpty() {
        return eventHandlers.isEmpty();
    }

    public int size() {
        return eventHandlers.size();
    }

    /** Topics that currently have at least one handler; drives the runtime's subscription. */
    public Set<String> topics() {
        Set<String> topics = new HashSet<>();
        for (EventHandler eventHandler : eventHandlers) {
            topics.add(eventHandler.topic);
        }
        return topics;
    }

    /** Snapshot of the handlers that should run for this event, in registration order. */
    public List<EventHandler> matching(String topic) {
        List<EventHandler> matched = new ArrayList<>();
        for (EventHandler eventHandler : eventHandlers) {
            if (eventHandler.topic.equals(topic) && eventHandler.shouldFire()) {
                matched.add(eventHandler);
            }
        }
        return matched;
    }

    /** One registration, also used as the opaque handle returned to the script for {@code API.off}. */
    public static final class EventHandler {

        private final String topic;
        private final int intervalTicks;
        private final ProgramFunction function;
        private final boolean once;
        private long seen;

        private EventHandler(String topic, int intervalTicks, ProgramFunction function, boolean once) {
            this.topic = topic;
            this.intervalTicks = intervalTicks;
            this.function = function;
            this.once = once;
        }

        public String topic() {
            return topic;
        }

        public ProgramFunction function() {
            return function;
        }

        public boolean isOnce() {
            return once;
        }

        /**
         * Interval filter, counted in events rather than in game time.
         *
         * <p>Tick events for a controller only arrive on its phase slot, so filtering by
         * {@code gameTime % n} would silently never fire for most controllers. Counting the
         * events this handler actually receives has no such trap: interval 1 is every event,
         * interval 2 is every second one.</p>
         */
        private boolean shouldFire() {
            seen++;
            return intervalTicks <= 0 || seen % intervalTicks == 0;
        }
    }
}
