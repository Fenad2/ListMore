package com.listmore.compat.litematica.schematic.preview.model;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class SchematicPreviewModel {
    private final Vec3i size;
    private final Long2ObjectMap<Section> byPosition;
    private final List<Section> sections;
    private final Map<BlockPos, Supplier<CompoundTag>> blockEntities;
    private final long estimatedBytes;

    SchematicPreviewModel(Vec3i size, Long2ObjectMap<Section> byPosition, List<Section> sections,
                          Map<BlockPos, Supplier<CompoundTag>> blockEntities, long estimatedBytes) {
        this.size = size;
        this.byPosition = byPosition;
        this.sections = List.copyOf(sections);
        this.blockEntities = Collections.unmodifiableMap(new LinkedHashMap<>(blockEntities));
        this.estimatedBytes = estimatedBytes;
    }

    public Vec3i size() {
        return this.size;
    }

    public List<Section> sections() {
        return this.sections;
    }

    public long estimatedBytes() {
        return this.estimatedBytes;
    }

    public Map<BlockPos, Supplier<CompoundTag>> blockEntityData() {
        return this.blockEntities;
    }

    public BlockState blockStateAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= this.size.getX() || y >= this.size.getY() || z >= this.size.getZ()) {
            return Blocks.AIR.defaultBlockState();
        }
        Section section = this.byPosition.get(packPosition(x >> 4, y >> 4, z >> 4));
        BlockState state = section == null ? null : section.stateAt(x, y, z);
        return state == null ? Blocks.AIR.defaultBlockState() : state;
    }

    static long packPosition(int x, int y, int z) {
        return ((long) x << 42) | ((long) y << 21) | z;
    }

    public static final class Section {
        private final int x;
        private final int y;
        private final int z;
        private final SchematicPreviewScanner.RegionSource firstRegion;
        private List<SchematicPreviewScanner.RegionSource> otherRegions;

        Section(int x, int y, int z, SchematicPreviewScanner.RegionSource region) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.firstRegion = region;
        }

        void addRegion(SchematicPreviewScanner.RegionSource region) {
            if (this.otherRegions == null) {
                this.otherRegions = new ArrayList<>();
            }
            this.otherRegions.add(region);
        }

        public int sectionX() {
            return this.x;
        }

        public int sectionZ() {
            return this.z;
        }

        public int minX() {
            return this.x << 4;
        }

        public int minY() {
            return this.y << 4;
        }

        public int minZ() {
            return this.z << 4;
        }

        private BlockState stateAt(int x, int y, int z) {
            BlockState state = this.firstRegion.stateAt(x, y, z);
            if (state == null && this.otherRegions != null) {
                for (var region : this.otherRegions) {
                    state = region.stateAt(x, y, z);
                    if (state != null) {
                        break;
                    }
                }
            }
            return state;
        }

        // 按区域顺序解码，重叠位置保留第一个非空气方块
        public boolean decode(BlockState[] states) {
            boolean nonempty = this.firstRegion.decode(this.minX(), this.minY(), this.minZ(), states, false);
            if (this.otherRegions != null) {
                for (var region : this.otherRegions) {
                    nonempty |= region.decode(this.minX(), this.minY(), this.minZ(), states, true);
                }
            }
            return nonempty;
        }
    }
}
