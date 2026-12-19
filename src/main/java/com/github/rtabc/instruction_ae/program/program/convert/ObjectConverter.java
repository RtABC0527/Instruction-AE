package com.github.rtabc.instruction_ae.program.program.convert;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Converts a user-supplied object into a Java configuration object.
 *
 * <p>Accepts three shapes: {@code null} (a fresh default), an instance of the target type, or a
 * {@link Map} (what a GraalJS object literal becomes at the host boundary). Keys are matched
 * case-insensitively with underscores ignored, unknown keys are rejected, and a
 * {@code finisher} (for example {@code TransferConfig::freeze}) is applied to whatever is
 * returned, including the default and the pass-through case.</p>
 *
 * <p>Language neutral on purpose: this class knows nothing about Graal, only about
 * {@code Object} / {@code Map}.</p>
 */
public final class ObjectConverter<T> {

    private final Supplier<T> factory;
    private final Map<String, Field<T>> fields;
    private final UnaryOperator<T> finisher;
    private final String unknownKeyMessage;
    private final String typeMessage;
    private final Class<T> type;

    private ObjectConverter(Builder<T> builder) {
        this.factory = builder.factory;
        this.fields = Map.copyOf(builder.fields);
        this.finisher = builder.finisher;
        this.unknownKeyMessage = builder.unknownKeyMessage;
        this.typeMessage = builder.typeMessage;
        this.type = builder.type;
    }

    /**
     * @throws IllegalArgumentException when a key is unknown, a value cannot be parsed, or the
     *                                  input is neither the target type nor a map
     */
    public T from(Object raw) {
        if (raw == null) {
            return finish(factory.get());
        }
        if (type.isInstance(raw)) {
            return finish(type.cast(raw));
        }
        if (raw instanceof Map<?, ?> map) {
            T result = factory.get();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Field<T> field = fields.get(normalize(key));
                if (field == null) {
                    throw new IllegalArgumentException(unknownKeyMessage.formatted(key));
                }
                Object value = field.parser.apply(key, entry.getValue());
                field.setter.accept(result, value);
            }
            return finish(result);
        }
        throw new IllegalArgumentException(typeMessage.formatted(raw.getClass().getSimpleName()));
    }

    private T finish(T value) {
        return finisher.apply(value);
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT).replace("_", "");
    }

    // --- reusable value parsers ---------------------------------------------

    /** Accepts a {@link Number} or a string that parses as a long. */
    public static long asLong(String key, Object value) {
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

    /** Accepts a {@link Number} or a string that parses as an int. */
    public static int asInt(String key, Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                // fall through to the error below
            }
        }
        throw new IllegalArgumentException(key + " must be a number, got " + describe(value));
    }

    /** Accepts an {@code long[]} or a {@link List} of numbers; {@code null} stays {@code null}. */
    public static long[] asLongArray(String key, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof long[] longs) {
            return longs.clone();
        }
        if (value instanceof List<?> list) {
            long[] longs = new long[list.size()];
            for (int i = 0; i < list.size(); i++) {
                longs[i] = (long) asLong(key + "[" + i + "]", list.get(i));
            }
            return longs;
        }
        throw new IllegalArgumentException(
                key + " must be an array of numbers, got " + describe(value));
    }

    /** Accepts an {@code int[]} or a {@link List} of numbers; {@code null} stays {@code null}. */
    public static int[] asIntArray(String key, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof int[] ints) {
            return ints.clone();
        }
        if (value instanceof List<?> list) {
            int[] ints = new int[list.size()];
            for (int i = 0; i < list.size(); i++) {
                ints[i] = (int) asInt(key + "[" + i + "]", list.get(i));
            }
            return ints;
        }
        throw new IllegalArgumentException(
                key + " must be an array of slot indexes, got " + describe(value));
    }

    public static <E extends Enum<E>> E asEnum(Class<E> type, String key, Object value) {
        if (value == null) {
            throw new IllegalArgumentException(key + " must not be null");
        }
        String name = String.valueOf(value).trim();
        try {
            return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    key + " must be one of " + enumNames(type) + ", got " + name);
        }
    }

    public static <E extends Enum<E>> E asNullableEnum(Class<E> type, String key, Object value) {
        return value == null ? null : asEnum(type, key, value);
    }

    public static String asString(String key, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String str) {
            return str;
        }
        throw new IllegalArgumentException(
                key + " must be a string, got " + describe(value));
    }

    private static <E extends Enum<E>> String enumNames(Class<E> type) {
        StringBuilder names = new StringBuilder();
        for (E constant : type.getEnumConstants()) {
            if (!names.isEmpty()) {
                names.append('/');
            }
            names.append(constant.name().toLowerCase(Locale.ROOT));
        }
        return names.toString();
    }

    private static String describe(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }

    private record Field<T>(BiFunction<String, Object, Object> parser, BiConsumer<T, Object> setter) {
    }

    public static final class Builder<T> {

        private final Class<T> type;
        private final Supplier<T> factory;
        private final Map<String, Field<T>> fields = new HashMap<>();
        private UnaryOperator<T> finisher = UnaryOperator.identity();
        private String unknownKeyMessage = "unknown key: %s";
        private String typeMessage = "expected a %s or an object";

        public Builder(Class<T> type, Supplier<T> factory) {
            this.type = type;
            this.factory = factory;
        }

        /**
         * @param parser  turns one raw value into the value handed to the setter; receives the
         *                original key so its error message can name it
         * @param setter  applies the parsed value to the object being built
         */
        public Builder<T> key(String name,
                              BiFunction<String, Object, Object> parser,
                              BiConsumer<T, Object> setter) {
            fields.putIfAbsent(normalize(name), new Field<>(parser, setter));
            return this;
        }

        /** Message template for an unknown key, with one {@code %s} for the key as given. */
        public Builder<T> unknownKeysMessage(String format) {
            this.unknownKeyMessage = format;
            return this;
        }

        /** Message template for an input of the wrong type, with one {@code %s} for its type. */
        public Builder<T> typeMessage(String format) {
            this.typeMessage = format;
            return this;
        }

        /** Applied to every result, including defaults and pass-through instances. */
        public Builder<T> finisher(UnaryOperator<T> finisher) {
            this.finisher = finisher;
            return this;
        }

        public ObjectConverter<T> build() {
            return new ObjectConverter<>(this);
        }
    }
}
