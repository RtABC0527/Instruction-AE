package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import org.graalvm.polyglot.Value;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The handlers a script registered through {@code API.on/once}.
 *
 * <p>Handlers are plain JS functions kept alive by the session's context; the registry only
 * records which topic (and how often) each one wants.</p>
 */
public final class HandlerRegistry {

    /** Fire on every event of the topic. */
    public static final int EVERY_EVENT = 0;

    private final List<Handler> handlers = new ArrayList<>();

    public Handler register(String topic, int intervalTicks, Value function, boolean once) {
        Handler handler = new Handler(topic, intervalTicks, function, once);
        handlers.add(handler);
        return handler;
    }

    public void unregister(Handler handler) {
        handlers.remove(handler);
    }

    public boolean isEmpty() {
        return handlers.isEmpty();
    }

    public int size() {
        return handlers.size();
    }

    /** Topics that currently have at least one handler; drives the runtime's subscription. */
    public Set<String> topics() {
        Set<String> topics = new HashSet<>();
        for (Handler handler : handlers) {
            topics.add(handler.topic);
        }
        return topics;
    }

    /** Snapshot of the handlers that should run for this event, in registration order. */
    public List<Handler> matching(String topic, long gameTime) {
        List<Handler> matched = new ArrayList<>();
        for (Handler handler : handlers) {
            if (handler.topic.equals(topic) && isDue(handler.intervalTicks, gameTime)) {
                matched.add(handler);
            }
        }
        return matched;
    }

    /**
     * Interval filter: 0 fires on every event, otherwise the handler fires when the game time
     * is a multiple of the interval. Using game time (not a per-handler counter) keeps it
     * predictable across pauses.
     */
    public static boolean isDue(int intervalTicks, long gameTime) {
        if (intervalTicks <= 0) {
            return true;
        }
        return gameTime % intervalTicks == 0;
    }

    /** One registration, also used as the opaque handle returned to the script for {@code API.off}. */
    public static final class Handler {

        private final String topic;
        private final int intervalTicks;
        private final Value function;
        private final boolean once;

        private Handler(String topic, int intervalTicks, Value function, boolean once) {
            this.topic = topic;
            this.intervalTicks = intervalTicks;
            this.function = function;
            this.once = once;
        }

        public String topic() {
            return topic;
        }

        public Value function() {
            return function;
        }

        public boolean isOnce() {
            return once;
        }
    }
}
