package com.github.rtabc.instruction_ae.program.services.script_class;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParserRegistries;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import com.github.rtabc.instruction_ae.program.services.storage.StoragePort;
import com.github.rtabc.instruction_ae.program.services.transfer.PortCache;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
import com.github.rtabc.instruction_ae.program.services.transfer.port.MEStoragePort;
import net.minecraft.world.level.Level;
import org.graalvm.polyglot.HostAccess;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ScriptMEStorage implements StoragePort {
    private static final int DEFAULT_LIST_MAX = 128;
    private static final int HARD_LIST_MAX = 512;

    private final MEStorage storage;

    public ScriptMEStorage(MEStorage storage) {
        this.storage = storage;
    }

    @HostAccess.Export
    public long getCount(String id) {
        AEKey key = parseKey(id);
        if (key == null) return 0L;
        return storage.getAvailableStacks().get(key);
    }

    @HostAccess.Export
    public boolean has(String id) {
        return getCount(id) > 0;
    }

    /** @param type null means matching any type */
    @HostAccess.Export
    public ResourceStack[] list(int max, ResourceType type) {
        int limit = Math.min(Math.max(max, 0), HARD_LIST_MAX);
        KeyCounter counter = storage.getAvailableStacks();
        List<ResourceStack> items = new ArrayList<>();
        for (Map.Entry<AEKey, Long> entry : counter) {
            if (items.size() >= limit) break;
            AEKey key = entry.getKey();
            if (key == null) continue;
            ResourceKey rk = ResourceParserRegistries.parse(key);
            if (rk == null) continue;
            if (type != null && rk.getType() != type) continue;
            items.add(new ResourceStack(rk, entry.getValue()));
        }
        return items.toArray(new ResourceStack[0]);
    }

    @HostAccess.Export
    public ResourceStack[] list(ResourceType type) {
        return list(DEFAULT_LIST_MAX, type);
    }

    @HostAccess.Export
    public ResourceStack[] list() {
        return list(ResourceType.ITEM);
    }

    @HostAccess.Export
    @Override
    public String describe() {
        return "ME storage";
    }

    @Override
    public Optional<ResourcePort> openPort(Level level, ResourceType type,
                                           TransferOptions options, PortCache cache) {
        return Optional.of(new MEStoragePort(storage));
    }

    private AEKey parseKey(String filter) {
        ResourceKey key = ResourceParserRegistries.parseFullID(filter);
        return key == null ? null : key.toAEKey();
    }
}