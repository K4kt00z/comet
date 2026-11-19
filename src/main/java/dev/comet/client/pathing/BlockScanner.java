package dev.comet.client.pathing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.*;
import java.util.function.Predicate;

/** Finds blocks of given types in the loaded chunks, nearest first. */
public final class BlockScanner {
    private BlockScanner() {}

    /**
     * Returns up to {@code limit} positions of {@code blocks} within {@code chunkRadius}
     * chunks of {@code center}, sorted by distance. Sections whose palette can't contain
     * any of the blocks are skipped without reading their contents, so this is cheap
     * enough to run every few seconds.
     */
    public static List<BlockPos> find(Level level, Set<Block> blocks, BlockPos center, int chunkRadius, int limit) {
        Predicate<BlockState> match = s -> blocks.contains(s.getBlock());
        List<BlockPos> found = new ArrayList<>();
        int ccx = center.getX() >> 4, ccz = center.getZ() >> 4;
        for (int cx = ccx - chunkRadius; cx <= ccx + chunkRadius; cx++) {
            for (int cz = ccz - chunkRadius; cz <= ccz + chunkRadius; cz++) {
                if (!(level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection section = sections[i];
                    if (section.hasOnlyAir() || !section.maybeHas(match)) continue;
                    int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (match.test(section.getBlockState(x, y, z))) {
                                    found.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
                                }
                            }
                        }
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(center)));
        return found.size() > limit ? new ArrayList<>(found.subList(0, limit)) : found;
    }
}
