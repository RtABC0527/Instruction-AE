package com.github.rtabc.instruction_ae.program.services.transfer;

import net.minecraft.core.Direction;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds a {@link TransferConfig} from whatever a script passes in.
 *
 * <p>The returned config is always {@linkplain TransferConfig#freeze() frozen}.</p>
 *
 * <p>GraalJS maps a JavaScript object literal to a {@link Map}, so scripts can write
 * {@code API.IO.transfer(a, b, stack, { batchMax: 8 }) } instead of chaining builder calls.
 * A {@link TransferConfig} is still accepted for the old style.</p>
 *
 * <p>Keys are matched case-insensitively and ignore underscores, so {@code batchMax} and
 * {@code batch_max} are the same key. Unknown keys are rejected: silently ignoring a typo in a
 * config object is worse than a clear error.</p>
 */
public final class TransferConfigs {

    private static final String KNOWN_KEYS =
            "batchMax, insertSide, extractSide, insertSlots, extractSlots, strategy";

    private TransferConfigs() {
    }

    public static TransferConfig from(Object raw) {
        if (raw == null) {
            return new TransferConfig().freeze();
        }
        if (raw instanceof TransferConfig config) {
            // Freeze a copy: the script keeps its mutable builder, the transfer keeps a snapshot.
            return config.freeze();
        }
        if (raw instanceof Map<?, ?> map) {
            return fromMap(map).freeze();
        }
        throw new IllegalArgumentException(
                "transfer config must be an object with keys " + KNOWN_KEYS
                        + ", got " + raw.getClass().getSimpleName());
    }

    private static TransferConfig fromMap(Map<?, ?> map) {
        TransferConfig config = new TransferConfig();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = normalize(String.valueOf(entry.getKey()));
            Object value = entry.getValue();

            switch (key) {
                case "batchmax" -> config.batchMax(asLong(entry.getKey(), value));
                case "insertside" -> config.insertSide(asDirection(entry.getKey(), value));
                case "extractside" -> config.extractSide(asDirection(entry.getKey(), value));
                case "insertslots" -> config.insertSlots(asSlots(entry.getKey(), value));
                case "extractslots" -> config.extractSlots(asSlots(entry.getKey(), value));
                case "strategy" -> config.strategy(asStrategy(entry.getKey(), value));
                default -> throw new IllegalArgumentException(
                        "unknown config key: " + entry.getKey() + " (expected " + KNOWN_KEYS + ")");
            }
        }

        return config;
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT).replace("_", "");
    }

    private static long asLong(Object key, Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                // fall through to the error below
            }
        }
        throw new IllegalArgumentException(key + " must be a number, got " + describe(value));
    }

    private static Direction asDirection(Object key, Object value) {
        if (value == null) {
            return null;
        }
        String name = String.valueOf(value).trim();
        for (Direction direction : Direction.values()) {
            if (direction.getName().equalsIgnoreCase(name)) {
                return direction;
            }
        }
        throw new IllegalArgumentException(
                key + " must be one of up/down/north/south/east/west, got " + name);
    }

    private static int[] asSlots(Object key, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof int[] slots) {
            return slots.clone();
        }
        if (value instanceof List<?> list) {
            int[] slots = new int[list.size()];
            for (int i = 0; i < list.size(); i++) {
                slots[i] = (int) asLong(key + "[" + i + "]", list.get(i));
            }
            return slots;
        }
        throw new IllegalArgumentException(
                key + " must be an array of slot indexes, got " + describe(value));
    }

    private static String asStrategy(Object key, Object value) {
        if (value == null) {
            throw new IllegalArgumentException(key + " must not be null");
        }
        return String.valueOf(value).trim().toUpperCase(Locale.ROOT);
    }

    private static String describe(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }
}
