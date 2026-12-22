package com.listmore.compat.litematica.schematic.preview.model;

import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBitArray;
import fi.dy.masa.litematica.selection.Box;
//#if MC >= 26.2
//$$ import fi.dy.masa.malilib.util.data.tag.CompoundData;
//$$ import fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt;
//#endif
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

// Index compressed region containers. Decode block states only when a section is built or queried.
public final class SchematicPreviewScanner {
    private SchematicPreviewScanner() {
    }

    // 把原理图区域映射到 Section，供后续按需解码
    public static SchematicPreviewModel index(LitematicaSchematic schematic, long fileBytes, long thumbnailBytes) {
        var regions = new ArrayList<RegionSource>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Map.Entry<String, Box> entry : schematic.getAreas().entrySet()) {
            checkCancelled();
            var container = schematic.getSubRegionContainer(entry.getKey());
            BlockPos first = entry.getValue().getPos1();
            BlockPos second = entry.getValue().getPos2();
            if (container == null || first == null || second == null) {
                continue;
            }
            Vec3i size = container.getSize();
            int x = Math.min(first.getX(), second.getX());
            int y = Math.min(first.getY(), second.getY());
            int z = Math.min(first.getZ(), second.getZ());
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x + size.getX());
            maxY = Math.max(maxY, y + size.getY());
            maxZ = Math.max(maxZ, z + size.getZ());
            var palette = container.getPalette();
            BlockState[] states = new BlockState[palette.getPaletteSize()];
            boolean nonempty = false;
            for (int id = 0; id < states.length; id++) {
                BlockState state = palette.getBlockState(id);
                if (state != null && !state.isAir()) {
                    states[id] = state;
                    nonempty = true;
                }
            }
            Map<?, ?> entities = schematic.getBlockEntityMapForRegion(entry.getKey());
            regions.add(new RegionSource(x, y, z, size, nonempty ? container.getArray() : null,
                    states, entities == null ? Map.of() : entities));
        }
        var sections = new Long2ObjectOpenHashMap<SchematicPreviewModel.Section>();
        var entities = new LinkedHashMap<BlockPos, Supplier<CompoundTag>>();
        long estimatedBytes = fileBytes + thumbnailBytes;
        for (RegionSource original : regions) {
            checkCancelled();
            // Only the compressed storage and palette are retained by the indexed sections.
            RegionSource region = new RegionSource(original.x - minX, original.y - minY, original.z - minZ,
                    original.size, original.storage, original.palette, Map.of());
            collectBlockEntities(region, original.entities, entities);
            if (region.storage != null) {
                indexSections(region, sections);
                estimatedBytes += (long) region.storage.getBackingLongArray().length * Long.BYTES
                        + (long) region.palette.length * Long.BYTES;
            }
        }
        Vec3i size = regions.isEmpty() ? BlockPos.ZERO : new Vec3i(maxX - minX, maxY - minY, maxZ - minZ);
        List<SchematicPreviewModel.Section> ordered = prioritize(sections, size);
        return new SchematicPreviewModel(size, sections, ordered, entities,
                estimatedBytes + (long) sections.size() * 128 + (long) entities.size() * 256);
    }

    private static void indexSections(RegionSource region, Long2ObjectOpenHashMap<SchematicPreviewModel.Section> sections) {
        if (indexSparseSections(region, sections)) {
            return;
        }
        int endX = (region.x + region.size.getX() - 1) >> 4;
        int endY = (region.y + region.size.getY() - 1) >> 4;
        int endZ = (region.z + region.size.getZ() - 1) >> 4;
        for (int y = region.y >> 4; y <= endY; y++) {
            for (int z = region.z >> 4; z <= endZ; z++) {
                checkCancelled();
                for (int x = region.x >> 4; x <= endX; x++) {
                    addSection(region, sections, x, y, z);
                }
            }
        }
    }

    // 跳过稀疏区域中全为空气的数据段，缩小候选 Section 范围
    private static boolean indexSparseSections(RegionSource region,
                                               Long2ObjectOpenHashMap<SchematicPreviewModel.Section> sections) {
        long volume = (long) region.size.getX() * region.size.getY() * region.size.getZ();
        long[] packed = region.storage.getBackingLongArray();
        if (volume < 4096 || region.palette[0] != null || packed.length == 0
                || (region.x + region.size.getX() - 1) >> 4 > 0x1FFFFF
                || (region.y + region.size.getY() - 1) >> 4 > 0x1FFFFF
                || (region.z + region.size.getZ() - 1) >> 4 > 0x1FFFFF) {
            return false;
        }
        // Litematica packs all entries contiguously, padding the final long by less than 64 bits.
        int bits = (int) ((long) packed.length * Long.SIZE / volume);
        if (bits < 1 || bits > Integer.SIZE || (volume * bits + Long.SIZE - 1) / Long.SIZE != packed.length) {
            return false;
        }
        int nonzero = 0;
        for (int sample = 0; sample < 64; sample++) {
            if (packed[(int) ((long) sample * packed.length / 64)] != 0 && ++nonzero > 4) {
                return false;
            }
        }
        var visited = new LongOpenHashSet();
        int width = region.size.getX();
        int depth = region.size.getZ();
        int wordLimit = Math.max(64, packed.length / 8);
        int nonzeroWords = 0;
        for (int i = 0; i < packed.length; i++) {
            if ((i & 4095) == 0) {
                checkCancelled();
            }
            if (packed[i] == 0) {
                continue;
            }
            if (++nonzeroWords > wordLimit) {
                return false;
            }
            long first = (long) i * Long.SIZE / bits;
            long last = Math.min(volume - 1, ((long) i * Long.SIZE + Long.SIZE - 1) / bits);
            // Mark every section touched by the word, including an entry split across words.
            for (long entry = first; entry <= last;) {
                int localX = (int) (entry % width);
                long row = entry / width;
                int x = region.x + localX;
                int y = region.y + (int) (row / depth);
                int z = region.z + (int) (row % depth);
                visited.add(SchematicPreviewModel.packPosition(x >> 4, y >> 4, z >> 4));
                entry += Math.min(width - localX, 16 - (x & 15));
            }
        }
        var positions = visited.iterator();
        while (positions.hasNext()) {
            long key = positions.nextLong();
            int x = (int) (key >>> 42);
            int y = (int) ((key >>> 21) & 0x1FFFFF);
            int z = (int) (key & 0x1FFFFF);
            addSection(region, sections, x, y, z);
        }
        return true;
    }

    private static void addSection(RegionSource region, Long2ObjectOpenHashMap<SchematicPreviewModel.Section> sections,
                                   int x, int y, int z) {
        long key = SchematicPreviewModel.packPosition(x, y, z);
        var section = sections.get(key);
        if (section == null) {
            sections.put(key, new SchematicPreviewModel.Section(x, y, z, region));
        } else {
            section.addRegion(region);
        }
    }

    // 首批网格覆盖模型各个方向，其余按到默认相机的距离排序
    private static List<SchematicPreviewModel.Section> prioritize(
            Long2ObjectOpenHashMap<SchematicPreviewModel.Section> sections, Vec3i size) {
        // Default camera looks at the model from the negative X, positive Y and positive Z side.
        double distance = Math.hypot(Math.hypot(size.getX(), size.getY()), size.getZ());
        double cameraX = size.getX() * 0.5 - distance * 0.64;
        double cameraY = size.getY() * 0.5 + distance * 0.42;
        double cameraZ = size.getZ() * 0.5 + distance * 0.64;
        var ordered = new ArrayList<>(sections.values());
        Comparator<SchematicPreviewModel.Section> nearest = Comparator.comparingDouble(section -> {
            double x = section.minX() + 8 - cameraX;
            double y = section.minY() + 8 - cameraY;
            double z = section.minZ() + 8 - cameraZ;
            return x * x + y * y + z * z;
        });
        ordered.sort(nearest.thenComparingInt(SchematicPreviewModel.Section::minX)
                .thenComparingInt(SchematicPreviewModel.Section::minY)
                .thenComparingInt(SchematicPreviewModel.Section::minZ));
        checkCancelled();
        var first = new LinkedHashSet<SchematicPreviewModel.Section>();
        int covered = 0;
        for (var section : ordered) {
            int octant = (section.minX() + 8 >= size.getX() * 0.5 ? 1 : 0)
                    | (section.minY() + 8 >= size.getY() * 0.5 ? 2 : 0)
                    | (section.minZ() + 8 >= size.getZ() * 0.5 ? 4 : 0);
            int bit = 1 << octant;
            if ((covered & bit) == 0) {
                first.add(section);
                covered |= bit;
            }
            if (covered == 255) {
                break;
            }
        }
        ordered.removeAll(first);
        ordered.addAll(0, first);
        return ordered;
    }

    private static void collectBlockEntities(RegionSource region, Map<?, ?> source,
                                             Map<BlockPos, Supplier<CompoundTag>> output) {
        int count = 0;
        for (var entry : source.entrySet()) {
            if ((count++ & 255) == 0) {
                checkCancelled();
            }
            if (!(entry.getKey() instanceof BlockPos pos) || !region.containsLocal(pos.getX(), pos.getY(), pos.getZ())) {
                continue;
            }
            //#if MC >= 26.2
            //$$ if (entry.getValue() instanceof CompoundData data) {
            //$$     output.putIfAbsent(pos.offset(region.x, region.y, region.z),
            //$$             () -> DataConverterNbt.toVanillaCompound(data));
            //$$ }
            //#else
            if (entry.getValue() instanceof CompoundTag tag) {
                output.putIfAbsent(pos.offset(region.x, region.y, region.z), tag::copy);
            }
            //#endif
        }
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Schematic preview load cancelled");
        }
    }

    record RegionSource(int x, int y, int z, Vec3i size, LitematicaBitArray storage,
                        BlockState[] palette, Map<?, ?> entities) {
        private boolean containsLocal(int x, int y, int z) {
            return x >= 0 && y >= 0 && z >= 0 && x < this.size.getX() && y < this.size.getY() && z < this.size.getZ();
        }

        BlockState stateAt(int x, int y, int z) {
            int localX = x - this.x;
            int localY = y - this.y;
            int localZ = z - this.z;
            if (!this.containsLocal(localX, localY, localZ)) {
                return null;
            }
            return this.read(((long) localY * this.size.getZ() + localZ) * this.size.getX() + localX);
        }

        boolean decode(int sectionX, int sectionY, int sectionZ, BlockState[] states, boolean overlapping) {
            int startX = Math.max(sectionX, this.x);
            int startY = Math.max(sectionY, this.y);
            int startZ = Math.max(sectionZ, this.z);
            int endX = Math.min(sectionX + 16, this.x + this.size.getX());
            int endY = Math.min(sectionY + 16, this.y + this.size.getY());
            int endZ = Math.min(sectionZ + 16, this.z + this.size.getZ());
            boolean nonempty = false;
            for (int y = startY; y < endY; y++) {
                checkCancelled();
                for (int z = startZ; z < endZ; z++) {
                    int index = (y - sectionY) * 256 + (z - sectionZ) * 16 + startX - sectionX;
                    long packedIndex = ((long) (y - this.y) * this.size.getZ() + z - this.z) * this.size.getX()
                            + startX - this.x;
                    for (int x = startX; x < endX; x++, index++, packedIndex++) {
                        if (!overlapping || states[index] == null) {
                            BlockState state = this.read(packedIndex);
                            states[index] = state;
                            nonempty |= state != null;
                        }
                    }
                }
            }
            return nonempty;
        }

        private BlockState read(long index) {
            int id = this.storage.getAt(index);
            return id >= 0 && id < this.palette.length ? this.palette[id] : null;
        }
    }
}
