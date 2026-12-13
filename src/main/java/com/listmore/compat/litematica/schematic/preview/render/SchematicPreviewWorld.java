package com.listmore.compat.litematica.schematic.preview.render;

import com.listmore.compat.litematica.schematic.preview.model.SchematicPreviewModel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import fi.dy.masa.litematica.world.FakeLightingProvider;

//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.block.BlockAndTintGetter;
//#else
import net.minecraft.world.level.BlockAndTintGetter;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.multiplayer.ClientLevel;
//#if MC >= 26.1
//$$ import net.minecraft.world.level.CardinalLighting;
//#else
import net.minecraft.core.Direction;
//#endif
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

// 构建预览方块网格时使用的只读世界视图
final class SchematicPreviewWorld implements BlockAndTintGetter {
    private final ClientLevel level;
    private final LevelLightEngine lightEngine;
    private final Map<BlockPos, BlockEntity> blockEntities = new LinkedHashMap<>();
    private final Set<BlockPos> failedEntities = new HashSet<>();
    private final List<BlockEntity> renderableEntities = new ArrayList<>();
    private final SchematicPreviewModel model;
    private final ThreadLocal<DecodedSection> decoded = new ThreadLocal<>();
    private final Iterator<Map.Entry<BlockPos, Supplier<CompoundTag>>> pendingEntities;
    private final boolean workerView;
    private int processedEntities;
    //#if MC < 26.1
    private final float[] shade = new float[Direction.values().length];
    private final float unshaded;
    //#endif

    SchematicPreviewWorld(ClientLevel level, SchematicPreviewModel model, boolean workerView) {
        this.level = level;
        this.model = model;
        this.workerView = workerView;
        this.lightEngine = new FakeLightingProvider(level.getChunkSource());
        this.pendingEntities = model.blockEntityData().entrySet().iterator();
        //#if MC < 26.1
        for (Direction direction : Direction.values()) {
            this.shade[direction.ordinal()] = level.getShade(direction, true);
        }
        this.unshaded = level.getShade(Direction.UP, false);
        //#endif
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        DecodedSection current = this.decoded.get();
        if (current != null) {
            int x = pos.getX() - current.x();
            int y = pos.getY() - current.y();
            int z = pos.getZ() - current.z();
            if (((x | y | z) & ~15) == 0) {
                BlockState state = current.states()[(y << 8) | (z << 4) | x];
                return state != null ? state : Blocks.AIR.defaultBlockState();
            }
        }
        // 跨 Section 查询直接读取索引，邻区网格尚未构建时判断遮挡
        return this.model.blockStateAt(pos.getX(), pos.getY(), pos.getZ());
    }

    void useDecodedSection(SchematicPreviewModel.Section section, BlockState[] states) {
        this.decoded.set(new DecodedSection(section.minX(), section.minY(), section.minZ(), states));
    }

    void clearDecodedSection() {
        this.decoded.remove();
    }

    private record DecodedSection(int x, int y, int z, BlockState[] states) {
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.getBlockState(pos).getFluidState();
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        var data = this.model.blockEntityData().get(pos);
        if (data == null) {
            return null;
        }
        if (this.workerView) {
            throw new IllegalStateException("Preview block entity requires the client thread");
        }
        BlockEntity entity = this.blockEntities.get(pos);
        if (entity != null || this.failedEntities.contains(pos)) {
            return entity;
        }
        BlockPos key = pos.immutable();
        entity = this.createBlockEntity(key, data);
        if (entity == null) {
            this.failedEntities.add(key);
        } else {
            this.blockEntities.put(key, entity);
            this.renderableEntities.add(entity);
        }
        return entity;
    }

    public List<BlockEntity> blockEntities() {
        return this.renderableEntities;
    }

    // 分帧创建方块实体，避免集中初始化拖慢预览
    public void prepareBlockEntities() {
        long deadline = System.nanoTime() + 1_000_000L;
        for (int i = 0; i < 16 && this.pendingEntities.hasNext(); i++) {
            this.getBlockEntity(this.pendingEntities.next().getKey());
            this.processedEntities++;
            if (System.nanoTime() >= deadline) {
                break;
            }
        }
    }

    public boolean blockEntitiesReady() {
        return this.processedEntities == this.model.blockEntityData().size();
    }

    public boolean hasBlockEntityData() {
        return !this.model.blockEntityData().isEmpty();
    }

    @Nullable
    private BlockEntity createBlockEntity(BlockPos position, Supplier<CompoundTag> data) {
        try {
            CompoundTag nbt = data.get();
            nbt.putInt("x", position.getX());
            nbt.putInt("y", position.getY());
            nbt.putInt("z", position.getZ());
            BlockEntity blockEntity = BlockEntity.loadStatic(position, this.getBlockState(position), nbt,
                    this.level.registryAccess());
            if (blockEntity != null) {
                // Renderers need a real client Level for registries, models and component lookups.
                blockEntity.setLevel(this.level);
                blockEntity.clearRemoved();
            }
            return blockEntity;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public int getHeight() {
        return Math.max(1, this.model.size().getY());
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.lightEngine;
    }

    //#if MC >= 26.1
    //$$ @Override
    //$$ public CardinalLighting cardinalLighting() {
    //$$ 	return CardinalLighting.DEFAULT;
    //$$ }
    //#else
    @Override
    public float getShade(Direction direction, boolean shaded) {
        return shaded ? this.shade[direction.ordinal()] : this.unshaded;
    }
    //#endif

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        if (this.workerView) {
            throw new IllegalStateException("Preview tint requires the client thread");
        }
        return resolver.getColor(this.level.getBiome(pos).value(), pos.getX(), pos.getZ());
    }
}
