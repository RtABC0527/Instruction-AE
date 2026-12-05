package com.github.rtabc.instruction_ae.client.navigation;

import net.minecraft.core.BlockPos;

import java.util.Set;

public final class ClientNavigationManager {
    private static String currentLabel = null;
    private static Set<BlockPos> targets = Set.of();

    public static void start(String label, Set<BlockPos> positions) {
        currentLabel = label;
        targets = positions;
    }

    public static void stop() {
        currentLabel = null;
        targets = Set.of();
    }

    public static boolean isNavigating() { return currentLabel != null; }

    public static Set<BlockPos> getTargets() { return targets; }
    public static String getCurrentLabel() { return currentLabel; }
}