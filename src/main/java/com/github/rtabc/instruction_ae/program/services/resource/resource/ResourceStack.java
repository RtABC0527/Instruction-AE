package com.github.rtabc.instruction_ae.program.services.resource.resource;

import com.github.rtabc.instruction_ae.program.program.convert.ObjectConverter;

public record ResourceStack(ResourceKey key, long amount) {

    private static final String KNOWN_KEYS = "type, id, amount, count";

    /**
     * Converts a script argument ({@code {id: ..., amount: ...}}) into a draft, which is turned
     * into the record by {@link #from(Object)}. Keys can come in any order: {@code type} and
     * {@code id} are resolved together at the end.
     */
    private static final ObjectConverter<Draft> CONVERTER =
            new ObjectConverter.Builder<>(Draft.class, Draft::new)
                    .key("type", ObjectConverter::asString,
                            (draft, value) -> draft.type = (String) value)
                    .key("id", ObjectConverter::asString,
                            (draft, value) -> draft.id = (String) value)
                    .key("amount", ObjectConverter::asLong,
                            (draft, value) -> draft.amount = (Long) value)
                    .key("count", ObjectConverter::asLong,
                            (draft, value) -> draft.amount = (Long) value)
                    .unknownKeysMessage("unknown config key: %s (expected " + KNOWN_KEYS + ")")
                    .typeMessage("resource stack must be an object with keys " + KNOWN_KEYS + ", got %s")
                    .build();

    public ResourceStack {
        amount = Math.max(0, amount);
    }

    /**
     * Accepts a {@code ResourceStack} (pass-through), {@code null} (an empty stack, so the
     * caller turns it into a failed result instead of an exception), or a map with
     * {@code id} / {@code type} / {@code amount} (or {@code count}).
     */
    public static ResourceStack from(Object raw) {
        if (raw == null) {
            return new ResourceStack(null, 0);
        }
        if (raw instanceof ResourceStack stack) {
            return stack;
        }
        return CONVERTER.from(raw).toStack();
    }

    public boolean isEmpty() {
        return key == null || amount <= 0;
    }

    public ResourceType getType() {
        return key == null ? null : key.getType();
    }

    public String getID() {
        return key == null ? "" : key.getID();
    }

    public String getDisplayName() {
        return key == null ? "" : key.getDisplayName();
    }

    /**
     * @return a new ResourceStack with newAmount
     */
    public ResourceStack withAmount(long newAmount) {
        return new ResourceStack(key, newAmount);
    }

    public ResourceStack split(long take) {
        return new ResourceStack(key, Math.min(take, amount));
    }

    public boolean isSameResource(ResourceStack other) {
        if (other == null) return false;
        if (key == null) return other.key == null;
        return key.equals(other.key);
    }

    public boolean isValid() {
        return key != null && amount > 0;
    }

    @Override
    public String toString() {
        return isEmpty() ? "empty" : getID() + " x" + amount;
    }

    /** Mutable intermediate so the record itself stays immutable. */
    private static final class Draft {
        private String type;
        private String id;
        private long amount;

        private ResourceStack toStack() {
            if (amount <= 0) {
                throw new IllegalArgumentException("Amount must >0");
            }

            ResourceKey key;
            if (id != null && id.chars().filter(c -> c == ':').count() == 2) {
                // "item:minecraft:stone" carries its own type
                key = ResourceParserRegistries.parseFullID(id);
            } else if (type != null) {
                key = ResourceParserRegistries.parse(ResourceType.byId(type), id == null ? "" : id);
            } else {
                key = ResourceParserRegistries.parseFullID(id);
            }

            if (key == null) {
                throw new IllegalArgumentException(
                        "Unknown resource location: " + (id == null ? type : id));
            }
            return new ResourceStack(key, amount);
        }
    }
}
