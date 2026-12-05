package com.github.rtabc.instruction_ae.program.event;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Routes events to the runtimes that asked for them.
 *
 * <p>The bus only enqueues; it never executes a script. Everything here runs on the server
 * thread, so no locking is needed.</p>
 */
public final class EventBus {

    private static final EventBus INSTANCE = new EventBus();

    private final Map<ProgramEventSink, Set<String>> subscriptions = new HashMap<>();

    private EventBus() {
    }

    public static EventBus get() {
        return INSTANCE;
    }

    public void subscribe(ProgramEventSink sink) {
        subscriptions.put(sink, Set.copyOf(sink.subscribedTopics()));
    }

    public void unsubscribe(ProgramEventSink sink) {
        subscriptions.remove(sink);
    }

    /**
     * Delivers one event to one sink.
     *
     * @return true when the event was enqueued without dropping an older one
     */
    public boolean publish(ProgramEventSink target, ProgramEvent event) {
        Set<String> topics = subscriptions.get(target);
        if (topics == null || !topics.contains(event.topic())) {
            return false;
        }
        // A pending tick already tells the runtime "you may run"; a second one adds nothing.
        if (ProgramTickEvent.TOPIC.equals(event.topic()) && target.queue().hasTopic(ProgramTickEvent.TOPIC)) {
            return false;
        }
        return target.queue().offer(event);
    }

    public int subscriberCount() {
        return subscriptions.size();
    }

    public void clear() {
        subscriptions.clear();
    }
}
