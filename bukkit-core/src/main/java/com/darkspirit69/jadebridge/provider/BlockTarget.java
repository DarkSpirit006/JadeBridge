package com.darkspirit69.jadebridge.provider;

import java.util.Objects;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;

/**
 * An already resolved, loaded, owned block target. Block state and data are read
 * lazily at most once so all pure providers in one request share the snapshot.
 */
public final class BlockTarget {
    private final Block block;
    private BlockState state;
    private boolean stateRead;
    private BlockData blockData;
    private boolean blockDataRead;

    public BlockTarget(Block block) {
        this.block = Objects.requireNonNull(block, "block");
    }

    public Block block() {
        return block;
    }

    public synchronized BlockState state() {
        if (!stateRead) {
            state = Objects.requireNonNull(block.getState(), "block state");
            stateRead = true;
        }
        return state;
    }

    public <T extends BlockState> Optional<T> state(Class<T> expectedType) {
        Objects.requireNonNull(expectedType, "expectedType");
        return Optional.of(state()).filter(expectedType::isInstance).map(expectedType::cast);
    }

    public synchronized BlockData blockData() {
        if (!blockDataRead) {
            blockData = Objects.requireNonNull(block.getBlockData(), "block data");
            blockDataRead = true;
        }
        return blockData;
    }

    public <T extends BlockData> Optional<T> blockData(Class<T> expectedType) {
        Objects.requireNonNull(expectedType, "expectedType");
        return Optional.of(blockData()).filter(expectedType::isInstance).map(expectedType::cast);
    }
}
