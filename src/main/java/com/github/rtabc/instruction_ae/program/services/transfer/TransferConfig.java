package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.program.convert.ObjectConverter;
import net.minecraft.core.Direction;
import org.graalvm.polyglot.HostAccess;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

import javax.annotation.Nullable;

/**
 * Transfer parameters.
 *
 * <p>A script builds a mutable one through {@code API.transcfg.cfg()} or an object literal.
 * Before planning starts it is {@linkplain #freeze() frozen}: planning, execution and the
 * result all share one immutable snapshot, so editing the builder afterward cannot change a
 * transfer that was already submitted.</p>
 */
public final class TransferConfig {

    private static final String KNOWN_KEYS =
            "batchMax, insertSide, extractSide, insertSlots, extractSlots, strategy";

    private static final ObjectConverter<TransferConfig> CONVERTER =
            new ObjectConverter.Builder<>(TransferConfig.class, TransferConfig::new)
                    .key("batchMax", ObjectConverter::asLong,
                            (config, value) -> config.batchMax((Long) value))
                    .key("insertSide",
                            (key, value) -> ObjectConverter.asNullableEnum(Direction.class, key, value),
                            (config, value) -> config.insertSide((Direction) value))
                    .key("extractSide",
                            (key, value) -> ObjectConverter.asNullableEnum(Direction.class, key, value),
                            (config, value) -> config.extractSide((Direction) value))
                    .key("insertSlots", ObjectConverter::asIntArray,
                            (config, value) -> config.insertSlots((int[]) value))
                    .key("extractSlots", ObjectConverter::asIntArray,
                            (config, value) -> config.extractSlots((int[]) value))
                    .key("strategy",
                            (key, value) -> ObjectConverter.asEnum(TransferStrategy.class, key, value),
                            (config, value) -> config.strategy((TransferStrategy) value))
                    .finisher(TransferConfig::freeze)
                    .unknownKeysMessage("unknown config key: %s (expected " + KNOWN_KEYS + ")")
                    .typeMessage("transfer config must be an object with keys " + KNOWN_KEYS + ", got %s")
                    .build();

    /**
     * Builds a frozen config from a script argument: {@code null} gives the defaults,
     * {@code TransferConfig} is copied and frozen, and a {@code Map} (JS object literal) is
     * parsed key by key. Unknown keys and unparsable values throw.
     */
    public static TransferConfig from(Object raw) {
        return CONVERTER.from(raw);
    }

    private long batchMax = Long.MAX_VALUE;
    @Nullable private Direction insertSide;
    @Nullable private int[] insertSlots;
    @Nullable private Direction extractSide;
    @Nullable private int[] extractSlots;
    @NotNull private TransferStrategy strategy = TransferStrategy.AVERAGE;

    private boolean immutable;

    @HostAccess.Export
    public long getBatchMax() {
        return batchMax;
    }

    @HostAccess.Export
    public TransferConfig batchMax(long batchMax) {
        checkMutable();
        this.batchMax = batchMax;
        return this;
    }

    @HostAccess.Export
    public @Nullable Direction getInsertSide() {
        return insertSide;
    }

    @HostAccess.Export
    public TransferConfig insertSide(Direction insertSide) {
        checkMutable();
        this.insertSide = insertSide;
        return this;
    }

    /** Copy of the slot indexes, so a frozen config cannot be changed through its array. */
    @HostAccess.Export
    public int[] getInsertSlots() {
        return insertSlots == null ? null : insertSlots.clone();
    }

    @HostAccess.Export
    public TransferConfig insertSlots(int[] insertSlots) {
        checkMutable();
        this.insertSlots = insertSlots == null ? null : insertSlots.clone();
        return this;
    }

    @HostAccess.Export
    public @Nullable Direction getExtractSide() {
        return extractSide;
    }

    @HostAccess.Export
    public TransferConfig extractSide(Direction extractSide) {
        checkMutable();
        this.extractSide = extractSide;
        return this;
    }

    /** Copy of the slot indexes, so a frozen config cannot be changed through its array. */
    @HostAccess.Export
    public int[] getExtractSlots() {
        return extractSlots == null ? null : extractSlots.clone();
    }

    @HostAccess.Export
    public TransferConfig extractSlots(int[] extractSlots) {
        checkMutable();
        this.extractSlots = extractSlots == null ? null : extractSlots.clone();
        return this;
    }

    @HostAccess.Export
    public @NotNull TransferStrategy getStrategy() {
        return strategy;
    }

    @HostAccess.Export
    public TransferConfig strategy(@NotNull String strategy) {
        return strategy(TransferStrategy.valueOf(strategy.trim().toUpperCase(Locale.ROOT)));
    }

    private TransferConfig strategy(@NotNull TransferStrategy strategy) {
        checkMutable();
        this.strategy = strategy;
        return this;
    }

    /** True once this instance is a snapshot that no longer accepts writes. */
    public boolean isImmutable() {
        return immutable;
    }

    /**
     * Returns a frozen copy. The receiver stays mutable, so a script can keep reusing its
     * builder while the transfer works on an independent snapshot.
     */
    public TransferConfig freeze() {
        if (immutable) {
            return this;
        }
        TransferConfig copy = copy();
        copy.immutable = true;
        return copy;
    }

    /**
     * Upper bound of a single move: the whole batch when {@code batchMax} is unset, never above
     * the amount planned for this transfer.
     */
    public long effectiveBatchMax(long planned) {
        if (planned <= 0) {
            return 1L;
        }
        long max = batchMax <= 0 ? planned : Math.min(batchMax, planned);
        return Math.max(1L, max);
    }

    private TransferConfig copy() {
        TransferConfig copy = new TransferConfig();
        copy.batchMax = batchMax;
        copy.insertSide = insertSide;
        copy.insertSlots = insertSlots == null ? null : insertSlots.clone();
        copy.extractSide = extractSide;
        copy.extractSlots = extractSlots == null ? null : extractSlots.clone();
        copy.strategy = strategy;
        return copy;
    }

    private void checkMutable() {
        if (immutable) {
            throw new IllegalStateException(
                    "transfer config is immutable; create a new one with API.transcfg.cfg()");
        }
    }

    public enum TransferStrategy {
        AVERAGE,
        PRIORITY,
        RANDOM
    }


}
