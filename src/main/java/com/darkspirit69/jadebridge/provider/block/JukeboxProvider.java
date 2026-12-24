package com.darkspirit69.jadebridge.provider.block;

import com.darkspirit69.jadebridge.ResourceId;
import com.darkspirit69.jadebridge.provider.BlockContext;
import com.darkspirit69.jadebridge.provider.BlockDataProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;

/** {@code minecraft:jukebox} — the disc currently in the jukebox. */
public final class JukeboxProvider implements BlockDataProvider {

    public static final JukeboxProvider INSTANCE = new JukeboxProvider();
    public static final ResourceId ID = ResourceId.withDefaultNamespace("jukebox");

    private JukeboxProvider() {
    }

    @Override
    public ResourceId id() {
        return ID;
    }

    @Override
    public void appendServerData(BlockContext context) {
        ItemStack disc = context.blockEntity(JukeboxBlockEntity.class).getTheItem();
        context.put(ID, ItemStack.OPTIONAL_STREAM_CODEC, disc);
    }
}
