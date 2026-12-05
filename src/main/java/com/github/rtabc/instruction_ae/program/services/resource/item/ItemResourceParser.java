package com.github.rtabc.instruction_ae.program.services.resource.item;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ItemResourceParser implements ResourceParser {
    @Override public ResourceType getType() { return ResourceType.ITEM; }
    @Override public ResourceKey parse(String id) {
        try {
            ResourceLocation loc = ResourceLocation.parse(id);
            Item item = BuiltInRegistries.ITEM.get(loc);
            if (item == Items.AIR) return null;
            return new ItemResourceKey(AEItemKey.of(new ItemStack(item)));
        } catch (Exception e) {
            return null;   // invalid id
        }
    }

    @Override
    public ResourceKey parse(AEKey key) {
        return key instanceof AEItemKey i ? new ItemResourceKey(i) : null;
    }
}