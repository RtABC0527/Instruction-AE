package com.github.rtabc.instruction_ae.program.event;

import com.github.rtabc.instruction_ae.program.convert.ObjectConverter;

/**
 * Options for an event registration made through {@code API.on}.
 *
 * <p>This is the language-neutral target of the script-side configuration object. The only
 * option at the moment is {@code interval}, the number of matching events between handler
 * calls. A missing interval means every event.</p>
 */
public final class EventConfig {

    private static final String KNOWN_KEYS = "interval";

    private static final ObjectConverter<EventConfig> CONVERTER =
            new ObjectConverter.Builder<>(EventConfig.class, EventConfig::new)
                    .key("interval", EventConfig::parseInterval,
                            (config, value) -> config.interval = (Integer) value)
                    .unknownKeysMessage("unknown event config key: %s (expected " + KNOWN_KEYS + ")")
                    .typeMessage("event config must be an object with keys " + KNOWN_KEYS + ", got %s")
                    .build();

    private int interval = EventRegistry.EVERY_EVENT;

    private EventConfig() {
    }

    /**
     * Reads a script configuration object. {@code null} or a missing {@code interval} uses the
     * default of firing on every event.
     */
    public static EventConfig from(Object raw) {
        return CONVERTER.from(raw);
    }

    public int getInterval() {
        return interval;
    }

    private static int parseInterval(String key, Object value) {
        int interval = ObjectConverter.asInt(key, value);
        if (interval < 0) {
            throw new IllegalArgumentException(key + " must be >= 0, got " + interval);
        }
        return interval;
    }
}
