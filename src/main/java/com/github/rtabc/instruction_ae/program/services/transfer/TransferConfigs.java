package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.program.convert.ObjectConverter;
import net.minecraft.core.Direction;

import java.util.List;
import java.util.Locale;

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

    private static final ObjectConverter<TransferConfig> CONVERTER =
            new ObjectConverter.Builder<>(TransferConfig.class, TransferConfig::new)
                    .key("batchMax", TransferConfigs::asLong,
                            (config, value) -> config.batchMax((Long) value))
                    .key("insertSide", TransferConfigs::asDirection,
                            (config, value) -> config.insertSide((Direction) value))
                    .key("extractSide", TransferConfigs::asDirection,
                            (config, value) -> config.extractSide((Direction) value))
                    .key("insertSlots", TransferConfigs::asSlots,
                            (config, value) -> config.insertSlots((int[]) value))
                    .key("extractSlots", TransferConfigs::asSlots,
                            (config, value) -> config.extractSlots((int[]) value))
                    .key("strategy", TransferConfigs::asStrategy,
                            (config, value) -> config.strategy((String) value))
                    .finisher(TransferConfig::freeze)
                    .unknownKeysMessage("unknown config key: %s (expected " + KNOWN_KEYS + ")")
                    .typeMessage("transfer config must be an object with keys " + KNOWN_KEYS + ", got %s")
                    .build();

    private TransferConfigs() {}

    public static TransferConfig from(Object raw) {
        return CONVERTER.from(raw);
    }

    private static long asLong(String key, Object value) {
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

    private static Direction asDirection(String key, Object value) {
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

    private static int[] asSlots(String key, Object value) {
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

    private static String asStrategy(String key, Object value) {
        if (value == null) {
            throw new IllegalArgumentException(key + " must not be null");
        }
        return String.valueOf(value).trim().toUpperCase(Locale.ROOT);
    }

    private static String describe(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }
}
