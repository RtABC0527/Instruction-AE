package com.github.rtabc.instruction_ae.client.highlight;

import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

public class ClientHighlightManager {
    private static final Map<String ,Set<BlockPos>> highlightBlocks = new HashMap<>();
    private static final Map<BlockPos, Set<String>> cache = new HashMap<>();
    private static boolean dirty = true;

    private static final Logger LOGGER = LoggerFactory.getLogger(ClientHighlightManager.class);

    public static void add(String label, BlockPos pos) {
        highlightBlocks.computeIfAbsent(label, k -> new HashSet<>()).add(pos);
        dirty = true;
    }

    public static void setAll(String label, Set<BlockPos> pos) {
        highlightBlocks.put(label, new HashSet<>(pos));
        dirty = true;
    }

    public static void remove(String label, BlockPos pos) {
        if (highlightBlocks.get(label) == null) {
            return;
        }
        highlightBlocks.get(label).remove(pos);
        dirty = true;
    }

    public static void remove(String label) {
        highlightBlocks.remove(label);
        dirty = true;
    }

    public static void clear() {
        highlightBlocks.clear();
        dirty = true;
    }

    public static Set<BlockPos> get(String label) {
        if (highlightBlocks.get(label) == null) {
            return Set.of();
        }
        return Collections.unmodifiableSet(highlightBlocks.get(label));
    }

    public static Set<BlockPos> getAll() {
        Set<BlockPos> set = new HashSet<>();
        highlightBlocks.values().forEach(set::addAll);
        return Collections.unmodifiableSet(set);
    }

    public static Set<String> getLabels() {
        return Collections.unmodifiableSet(highlightBlocks.keySet());
    }

    public static Set<Map.Entry<String, Set<BlockPos>>> entries() {
        return Collections.unmodifiableSet(highlightBlocks.entrySet());
    }

    public static int size() {
        return highlightBlocks.size();
    }

    public static int size(String label) {
        if (highlightBlocks.get(label) == null) {
            return 0;
        }
        return highlightBlocks.get(label).size();
    }

    public static Map<BlockPos, Set<String>> toPosLabelsMap(){
        if (dirty) {
            cache.clear();
            highlightBlocks.forEach((label, pos) -> {
                pos.forEach(blockPos -> {
                    if(!cache.containsKey(blockPos)) {
                        cache.put(blockPos, new HashSet<>());
                    }
                    cache.get(blockPos).add(label);
                });
            });
            dirty = false;
        }
        return cache;
    }
}
