package com.listmore.compat.litematica.schematic.preview.render;

import com.listmore.ListMore;
import com.listmore.compat.litematica.schematic.preview.model.SchematicPreviewModel;
import com.listmore.compat.litematica.schematic.preview.SchematicPreviewTransform;
import com.listmore.compat.litematica.schematic.preview.gui.SchematicPreviewLayout;
//#if MC < 1.21.11
import com.listmore.mixin.accessor.GuiGraphicsAccessor;
import com.listmore.mixin.accessor.GuiGraphicsScissorStackAccessor;
//#endif

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.DynamicGpuData;
//$$ import com.mojang.renderpearl.api.GpuFormat;
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.pipeline.IndexType;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import com.mojang.renderpearl.api.textures.AddressMode;
//$$ import com.mojang.renderpearl.api.textures.FilterMode;
//$$ import com.mojang.renderpearl.api.textures.GpuSampler;
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//#elseif MC >= 26.2
//$$ import com.mojang.blaze3d.IndexType;
//$$ import com.mojang.blaze3d.PrimitiveTopology;
//$$ import com.mojang.blaze3d.GpuFormat;
//$$ import com.mojang.blaze3d.buffers.GpuBuffer;
//$$ import com.mojang.blaze3d.buffers.GpuBufferSlice;
//$$ import com.mojang.blaze3d.systems.RenderPass;
//$$ import com.mojang.blaze3d.textures.AddressMode;
//$$ import com.mojang.blaze3d.textures.FilterMode;
//$$ import com.mojang.blaze3d.textures.GpuSampler;
//$$ import com.mojang.blaze3d.textures.GpuTextureView;
//#else
import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
//#endif
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
//#if MC >= 26.4
//$$ import net.minecraft.client.renderer.RenderPassLayouts;
//$$ import fi.dy.masa.litematica.render.schematic.buffers.BufferBuilderSchematic;
//$$ import fi.dy.masa.litematica.render.schematic.block.FluidModelRendererSchematic;
//$$ import fi.dy.masa.litematica.render.LitematicaPipelines;
//$$ import fi.dy.masa.litematica.render.uniform.LegacyTerrainFixUniform;
//$$ import com.mojang.blaze3d.pipeline.RenderPipeline;
//#endif
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
//#if MC >= 1.21.11 && MC < 26.2
//$$ import com.mojang.blaze3d.textures.GpuSampler;
//#endif
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
//#if MC < 26.2
import com.mojang.blaze3d.vertex.VertexFormat;
//#endif
//#if MC >= 26.4
//$$ import fi.dy.masa.litematica.render.schematic.block.BlockModelRendererSchematic;
//$$ import fi.dy.masa.litematica.render.schematic.block.IBlockOutputSchematic;
//#elseif MC >= 26.1
//$$ import fi.dy.masa.litematica.render.schematic.BlockModelRendererSchematic;
//$$ import fi.dy.masa.litematica.render.schematic.IBlockOutputSchematic;
//#else
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.util.RandomSource;
//#endif
//#if MC >= 1.21.11
//$$ import fi.dy.masa.malilib.render.GuiContext;
//#else
import net.minecraft.client.gui.GuiGraphics;
//#endif
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.render.TextureSetup;
//#if MC >= 26.3
//#else
import net.minecraft.client.renderer.DynamicUniforms;
//#endif
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
//#if MC >= 1.21.10
//$$ import net.minecraft.client.renderer.SubmitNodeStorage;
//$$ import net.minecraft.client.renderer.RenderBuffers;
//$$ import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
//$$ import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.state.GameRenderState;
//#endif
//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//#else
//$$ import net.minecraft.client.renderer.state.CameraRenderState;
//#endif
//#else
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.Projection;
//#endif
//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.block.FluidRenderer;
//$$ import net.minecraft.client.renderer.ProjectionMatrixBuffer;
//#else
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
//#endif
//#if MC < 26.4
import net.minecraft.client.renderer.RenderPipelines;
//#else
//$$ import net.minecraft.client.gui.GuiPipeline;
//#endif
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
//#if MC >= 26.1
//$$ import net.minecraft.client.renderer.state.gui.BlitRenderState;
//#else
import net.minecraft.client.gui.render.state.BlitRenderState;
//#endif
import net.minecraft.client.renderer.texture.TextureAtlas;
//#if MC < 26.4
import net.minecraft.client.renderer.texture.DynamicTexture;
//#else
//$$ import net.minecraft.client.renderer.texture.TextureResources;
//#endif
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
//#if MC < 26.1
import net.minecraft.core.registries.BuiltInRegistries;
//#endif
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

public final class SchematicPreviewRenderer implements AutoCloseable {
    private static final long BUILD_BUDGET_NANOS = 3_000_000L;
    private static final long GPU_CACHE_BYTES = 64L * 1024 * 1024;
    private static final long UPLOAD_BYTES_PER_FRAME = 4L * 1024 * 1024;
    private static final long MAX_WORKER_LAYER_BYTES = 1024 * 1024;
    private static final int BUILD_WORKERS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 2));
    private static final ThreadPoolExecutor BUILD_EXECUTOR = new ThreadPoolExecutor(BUILD_WORKERS, BUILD_WORKERS,
            0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), task -> {
                Thread thread = new Thread(task, "ListMore preview geometry");
                thread.setDaemon(true);
                return thread;
            });
    // 每个模型 Section 对应一个独立 GPU 网格
    private final List<ChunkMesh> meshes = new ArrayList<>();
    private final LinkedHashMap<SchematicPreviewModel, CachedMeshes> cachedMeshes = new LinkedHashMap<>();
    private final ArrayDeque<BuildTask> pending = new ArrayDeque<>();
    private int nextToSchedule;
    private int completedSections;
    private long meshBytes;
    private final List<ChunkMesh> sortedMeshes = new ArrayList<>();
    private final Vector3f sortCamera = new Vector3f();
    private boolean meshOrderDirty = true;
    private int maxSequentialIndices;
    private GpuTextureView atlasView;
    private ClientLevel meshLevel;
    private SchematicPreviewModel currentModel;
    private boolean failed;
    private long meshBuildStartedNanos;
    private boolean meshBuildCompleteLogged;
    private SchematicPreviewWorld world;
    private SchematicPreviewWorld workerWorld;
    private RenderThreadBuild renderThreadBuild;
    private TextureTarget target;
    //#if MC < 26.4
    private DynamicTexture thumbnail;
    //#else
    //$$ private TextureResources thumbnail;
    //#endif
    private final Map<ChunkSectionLayer, ByteBufferBuilder> sectionAllocators =
            new EnumMap<>(ChunkSectionLayer.class);
    //#if MC >= 1.21.11
    //$$ private GpuSampler sampler;
    //#endif
    //#if MC >= 26.1
    //$$ private ProjectionMatrixBuffer projection;
    //#else
    private PerspectiveProjectionMatrixBuffer projection;
    //#endif
//#if MC >= 26.1
    //$$ private final Projection previewProjection = new Projection();
//#endif
    private GpuBuffer globalUniform;

    //#if MC >= 1.21.10
    //$$ private SubmitNodeStorage blockEntitySubmitNodes;
    //$$ private RenderBuffers blockEntityRenderBuffers;
    //$$ private FeatureRenderDispatcher blockEntityFeatureDispatcher;
    //#if MC >= 26.1
    //$$ private GameRenderState blockEntityGameRenderState;
    //#endif
    //#endif
    //#if MC >= 26.4
    //$$ private FluidModelRendererSchematic fluidRenderer;
    //$$ private LegacyTerrainFixUniform legacyTerrainUniform;
    //#elseif MC >= 26.1
    //$$ private FluidRenderer fluidRenderer;
    //#endif
    //#if MC >= 26.1
    //$$ private BlockModelRendererSchematic blockModelRenderer;
    //#endif
    // 将原理图模型渲染到离屏帧缓冲，再将结果贴图绘制到 GUI 面板
    // 流程：初始化模型 -> 确保帧缓冲尺寸 -> 增量重建网格 -> 3D 渲染 -> 贴图到 GUI
    public boolean render(
            //#if MC >= 1.21.11
            //$$ GuiContext context,
            //#else
            GuiGraphics context,
            //#endif
            SchematicPreviewLayout layout, SchematicPreviewTransform transform, SchematicPreviewModel model) {
        if (layout.contentWidth() <= 0 || layout.contentHeight() <= 0
                || Minecraft.getInstance().level == null) {
            return false;
        }
        try {
            this.checkRenderContext();
            if (this.failed) {
                return false;
            }
            if (this.currentModel != model) {
                this.beginRebuild(model);
            }
            return this.renderPreview(context, layout, transform, model);
        } catch (RuntimeException exception) {
            this.failed = true;
            this.releaseMeshes(false);
            ListMore.LOGGER.error("Failed to render schematic preview", exception);
            return false;
        }
    }

    private boolean renderPreview(
            //#if MC >= 1.21.11
            //$$ GuiContext context,
            //#else
            GuiGraphics context,
            //#endif
            SchematicPreviewLayout layout, SchematicPreviewTransform transform, SchematicPreviewModel model) {
        this.buildPendingSections(model);
        this.world.prepareBlockEntities();
        if (!this.meshBuildCompleteLogged && this.isReady()) {
            this.meshBuildCompleteLogged = true;
            ListMore.LOGGER.debug("Schematic preview meshes ready in {} ms ({} sections)",
                    (System.nanoTime() - this.meshBuildStartedNanos) / 1_000_000.0,
                    model.sections().size());
        }
        if (this.meshes.isEmpty() && this.world.blockEntities().isEmpty()) {
            return false;
        }
        this.ensureTarget(layout.contentWidth(), layout.contentHeight());
        this.ensureSampler();

        // 清空帧缓冲的颜色和深度，背景色为0xFF1B2028
        //#if MC >= 26.2
        //$$ RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
        //$$ 		this.target.getColorTexture(), new org.joml.Vector4f(0.105F, 0.125F, 0.157F, 1.0F),
        //$$ 		this.target.getDepthTexture(), 0.0D);
        //#else
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                this.target.getColorTexture(), 0xFF1B2028, this.target.getDepthTexture(), 1.0D);
        //#endif
        this.renderTarget(model, transform);
        this.blit(context, this.target.getColorTextureView(), layout.contentX(), layout.contentY(),
                layout.contentWidth(), layout.contentHeight(), 1.0F, 0.0F);
        return true;
    }

    public boolean renderThumbnail(
            //#if MC >= 1.21.11
            //$$ GuiContext context,
            //#else
            GuiGraphics context,
            //#endif
            SchematicPreviewLayout layout, int[] pixels) {
        int size = Math.min(layout.contentWidth(), layout.contentHeight());
        if (pixels == null || size <= 0) {
            return false;
        }
        if (this.thumbnail == null) {
            int side = (int) Math.sqrt(pixels.length);
            NativeImage image = new NativeImage(side, side, false);
            try {
                for (int y = 0, i = 0; y < side; y++) {
                    for (int x = 0; x < side; x++) {
                        image.setPixel(x, y, pixels[i++]);
                    }
                }
                //#if MC < 26.4
                this.thumbnail = new DynamicTexture(() -> "ListMore schematic thumbnail", image);
                //#else
                //$$ this.thumbnail = TextureResources.from2dImage(() -> "ListMore schematic thumbnail", image);
                //$$ image.close();
                //#endif
            } catch (RuntimeException failure) {
                image.close();
                ListMore.LOGGER.debug("Could not upload schematic thumbnail", failure);
                return false;
            }
        }
        this.ensureSampler();
        int x = layout.contentX() + (layout.contentWidth() - size) / 2;
        int y = layout.contentY() + (layout.contentHeight() - size) / 2;
        this.blit(context, this.thumbnail
                //#if MC < 26.4
                .getTextureView()
                //#else
                //$$ .textureView()
                //#endif
                , x, y, size, size, 0.0F, 1.0F);
        return true;
    }

    private void blit(
            //#if MC >= 1.21.11
            //$$ GuiContext context,
            //#else
            GuiGraphics context,
            //#endif
            GpuTextureView texture, int x, int y, int width, int height, float v0, float v1) {
        // 将离屏帧缓冲的纹理贴图到 GUI 面板的指定区域
        //#if MC < 1.21.11
        GuiGraphicsAccessor graphics = (GuiGraphicsAccessor) context;
        //#endif
        BlitRenderState blit = new BlitRenderState(
                //#if MC < 26.4
                RenderPipelines.GUI_TEXTURED,
                //#else
                //$$ GuiPipeline.TEXTURED,
                //#endif
                //#if MC >= 1.21.11
                //$$ TextureSetup.singleTexture(texture, this.sampler),
                //#else
                TextureSetup.singleTexture(texture),
                //#endif
                new Matrix3x2f(context.pose()),
                x, y, x + width, y + height, 0.0F, 1.0F, v0, v1, 0xFFFFFFFF,
                //#if MC >= 1.21.11
                //$$ context.peekLastScissor());
                //#else
                ((GuiGraphicsScissorStackAccessor) graphics.listmore$getScissorStack()).listmore$peek());
        //#endif
        //#if MC >= 1.21.11
        //$$ context.addSimpleElement(blit);
        //#else
        graphics.listmore$getGuiRenderState().submitBlitToCurrentLayer(blit);
        //#endif
    }

    private void ensureTarget(int width, int height) {
        int scaledWidth = Math.max(1, Math.round(width * Minecraft.getInstance().getWindow().getGuiScale()));
        int scaledHeight = Math.max(1, Math.round(height * Minecraft.getInstance().getWindow().getGuiScale()));
        if (this.target == null) {
            //#if MC >= 26.3
            //$$ this.target = new TextureTarget("ListMore schematic preview", scaledWidth, scaledHeight,
            //$$ 		GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            //#elseif MC >= 26.2
            //$$ this.target = new TextureTarget("ListMore schematic preview", scaledWidth, scaledHeight, true, GpuFormat.RGBA8_UNORM);
            //#else
            this.target = new TextureTarget("ListMore schematic preview", scaledWidth, scaledHeight, true);
            //#endif
        } else if (this.target.width != scaledWidth || this.target.height != scaledHeight) {
            this.target.resize(scaledWidth, scaledHeight);
        }
    }

    private void ensureSampler() {
        //#if MC >= 1.21.11
        //$$ if (this.sampler == null) {
        //$$ 	this.sampler = RenderSystem.getDevice().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
        //$$ 			FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
        //$$ }
        //#endif
    }

    // 客户端世界或方块图集变更时清空网格缓存
    private void checkRenderContext() {
        Minecraft minecraft = Minecraft.getInstance();
        var atlas = minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS)
                //#if MC >= 26.4
                //$$ .textureView();
                //#else
                .getTextureView();
                //#endif
        if (this.atlasView != atlas || this.meshLevel != minecraft.level) {
            this.releaseMeshes(false);
            this.clearCache();
            this.failed = false;
            this.atlasView = atlas;
            this.meshLevel = minecraft.level;
            //#if MC >= 26.1
            //#if MC >= 26.4
            //$$ this.fluidRenderer = new FluidModelRendererSchematic(minecraft.getModelManager().getFluidStateModelSet());
            //#else
            //$$ this.fluidRenderer = new FluidRenderer(minecraft.getModelManager().getFluidStateModelSet());
            //#endif
            //$$ this.blockModelRenderer = null;
            //#endif
        }
    }

    // 切回原理图时，复用已上传的网格并接着构建
    private void beginRebuild(SchematicPreviewModel model) {
        this.releaseMeshes(true);
        this.meshBuildStartedNanos = System.nanoTime();
        this.meshBuildCompleteLogged = false;
        this.currentModel = model;
        this.workerWorld = new SchematicPreviewWorld(this.meshLevel, model, true);
        var cached = this.cachedMeshes.remove(model);
        if (cached != null) {
            this.meshes.addAll(cached.meshes());
            this.meshBytes = cached.bytes();
            this.maxSequentialIndices = cached.maxSequentialIndices();
            this.world = cached.world();
            this.nextToSchedule = cached.completedSections();
            this.completedSections = this.nextToSchedule;
            return;
        }
        this.world = new SchematicPreviewWorld(this.meshLevel, model, false);
    }

    // 按每帧预算推进网格构建和上传
    private void buildPendingSections(SchematicPreviewModel model) {
        long deadline = System.nanoTime() + BUILD_BUDGET_NANOS;
        long uploaded = 0;
        this.scheduleSections(model);
        while (uploaded < UPLOAD_BYTES_PER_FRAME && System.nanoTime() < deadline) {
            if (this.renderThreadBuild != null) {
                RenderThreadBuild build = this.renderThreadBuild;
                int end = Math.min(build.nextIndex + 256, build.states.length);
                this.world.useDecodedSection(build.section, build.states);
                try {
                    this.buildSection(build.section, build.states, this.world, build.geometry, build.nextIndex, end);
                } finally {
                    this.world.clearDecodedSection();
                }
                build.nextIndex = end;
                if (end == build.states.length) {
                    ChunkMesh mesh = build.geometry.upload(build.section);
                    uploaded += this.addMesh(mesh);
                    this.renderThreadBuild = null;
                    this.completedSections++;
                }
                continue;
            }
            BuildTask task = this.pending.peekFirst();
            if (task == null || !task.result.isDone()) {
                break;
            }
            this.pending.removeFirst();
            try (PreparedSection section = task.result.join()) {
                if (section != null && section.geometry() == null) {
                    this.renderThreadBuild = new RenderThreadBuild(task.section, section.states(),
                            new ChunkMeshBuilder(this.sectionAllocators, false));
                } else {
                    uploaded += section == null ? 0 : this.addMesh(section.geometry().upload(task.section));
                    this.completedSections++;
                }
            }
            this.scheduleSections(model);
        }
    }

    private long addMesh(ChunkMesh mesh) {
        if (mesh == null) {
            return 0;
        }
        this.meshes.add(mesh);
        this.meshOrderDirty = true;
        for (SectionBuffers layer : mesh.buffers().values()) {
            if (layer.indexBuffer() == null) {
                this.maxSequentialIndices = Math.max(this.maxSequentialIndices, layer.indexCount());
            }
        }
        this.meshBytes += mesh.bytes();
        return mesh.bytes();
    }

    // 按首屏优先顺序派发任务，并限制待处理数量
    private void scheduleSections(SchematicPreviewModel model) {
        while (this.pending.size() < BUILD_WORKERS * 2 && this.nextToSchedule < model.sections().size()) {
            var task = new BuildTask(model.sections().get(this.nextToSchedule++), this.workerWorld);
            this.pending.addLast(task);
        }
    }

    public boolean isReady() {
        return this.currentModel != null && this.completedSections == this.currentModel.sections().size()
                && this.world.blockEntitiesReady();
    }

    private void buildSection(SchematicPreviewModel.Section section, BlockState[] states,
                              SchematicPreviewWorld view, ChunkMeshBuilder chunk, int start, int end) {
        //#if MC >= 26.1
        //$$ BlockModelRendererSchematic renderer = this.blockModelRenderer;
        //$$ if (renderer == null) {
        //$$     renderer = new BlockModelRendererSchematic();
        //$$     this.blockModelRenderer = renderer;
        //$$ }
        //$$ renderer.enableCache();
        //$$ ModelManager modelManager = Minecraft.getInstance().getModelManager();
        //#endif
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        //#if MC < 26.1
        PoseStack pose = new PoseStack();
        RandomSource random = RandomSource.create();
        //#endif
        //#if MC >= 26.4
        //$$ this.fluidRenderer.setYOffset(section.minY());
        //$$ IBlockOutputSchematic blockOutput = (x, y, z, quad, instance) ->
        //$$         ((BufferBuilderSchematic) chunk.builder(quad.materialInfo().layer())).putBlockBakedQuad(x, y, z, quad, instance);
        //#elseif MC >= 26.1
        //$$ FluidRenderer.Output fluidOutput = layer -> offsetVertexConsumer(chunk.builder(layer), section.minY());
        //$$ IBlockOutputSchematic blockOutput = (x, y, z, quad, instance) -> chunk.builder(quad.materialInfo().layer())
        //$$ 		.putBlockBakedQuad(x, y, z, quad, instance);
        //#endif
        int sectionMinX = section.minX();
        int sectionMinY = section.minY();
        int sectionMinZ = section.minZ();
        try {
            for (int index = start; index < end; index++) {
                BlockState state = states[index];
                if (state == null) {
                    continue;
                }
                int localX = index & 15;
                int localZ = (index >> 4) & 15;
                int localY = index >> 8;
                int blockX = sectionMinX + localX;
                int blockY = sectionMinY + localY;
                int blockZ = sectionMinZ + localZ;
                position.set(blockX, blockY, blockZ);
                // 先渲染流体（水、岩浆等），再渲染固体方块模型
                //#if MC >= 26.1
                //$$ FluidState fluidState = state.getFluidState();
                //$$ if (!fluidState.isEmpty()) {
                //#if MC >= 26.4
                //$$ 	this.fluidRenderer.tesselateSchematic(view, position, layer -> (BufferBuilderSchematic) chunk.builder(layer), state, fluidState);
                //#else
                //$$ 	this.fluidRenderer.tesselate(view, position, fluidOutput, state, fluidState);
                //#endif
                //$$ }
                //#else
                FluidState fluidState = state.getFluidState();
                if (!fluidState.isEmpty()) {
                    Minecraft.getInstance().getBlockRenderer().renderLiquid(position, view,
                            offsetVertexConsumer(chunk.builder(ItemBlockRenderTypes.getRenderLayer(fluidState)), section.minY()),
                            state, fluidState);
                }
                //#endif
                if (state.getRenderShape() != RenderShape.MODEL) {
                    continue;
                }
                //#if MC >= 26.1
                //$$ renderer.tessellateBlock(view, state, position, new Vec3(localX, blockY, localZ),
                //$$ 		modelManager.getBlockStateModelSet().get(state), state.getSeed(position), blockOutput);
                //#else
                // & 15 取区块内局部坐标（0-15），模型顶点需要相对区块原点的偏移
                pose.setIdentity();
                pose.translate(localX, blockY, localZ);
                random.setSeed(state.getSeed(position));
                Minecraft.getInstance().getBlockRenderer().renderBatched(state, position, view, pose,
                        chunk.builder(ItemBlockRenderTypes.getChunkRenderType(state)), true,
                        Minecraft.getInstance().getBlockRenderer().getBlockModel(state)
                                .collectParts(random));
                //#endif
            }
        } catch (RuntimeException | Error failure) {
            chunk.discard();
            throw failure;
        } finally {
            //#if MC >= 26.1
            //$$ renderer.disableCache();
            //#endif
        }
    }

    // 设置相机、投影矩阵和全局 Uniform，然后将所有网格渲染到离屏帧缓冲
    // 相机位置根据偏航角/俯仰角/缩放计算，围绕模型包围盒的中心旋转
    private void renderTarget(SchematicPreviewModel model, SchematicPreviewTransform transform) {
        // 计算相机在模型包围球上的位置
        // 球坐标 -> 空间坐标：x = centerX - sin(yaw)*cos(pitch)*dist, y = centerY - sin(pitch)*dist, z = centerZ + cos(yaw)*cos(pitch)*dist
        float distance = transform.distance(model.size().getX(), model.size().getY(), model.size().getZ());
        float yaw = transform.yaw() * Mth.DEG_TO_RAD;
        float pitch = transform.pitch() * Mth.DEG_TO_RAD;
        float horizontal = Mth.cos(pitch);
        float sinYaw = Mth.sin(yaw);
        float cosYaw = Mth.cos(yaw);
        Vector3f camera = new Vector3f(
                model.size().getX() * 0.5F - sinYaw * horizontal * distance,
                model.size().getY() * 0.5F - Mth.sin(pitch) * distance,
                model.size().getZ() * 0.5F + cosYaw * horizontal * distance);
        float panScale = 2.0F * distance * (float) Math.tan(35.0F * Mth.DEG_TO_RAD);
        Vector3f screenRight = new Vector3f(cosYaw, 0.0F, sinYaw);
        Vector3f screenUp = new Vector3f(-sinYaw * Mth.sin(pitch), horizontal,
                cosYaw * Mth.sin(pitch));
        camera.add(screenRight.mul(-transform.panX() * panScale))
                .add(screenUp.mul(transform.panY() * panScale));
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        boolean projectionBackedUp = false;
        boolean globalUniformCaptured = false;
        GpuBuffer previousGlobalUniform = null;
        try {
            Quaternionf rotation = new Quaternionf().rotationYXZ(-yaw, pitch, 0.0F).conjugate();
            modelView.set(new Matrix4f().rotation(rotation));
            // 构建透视投影矩阵，近平面 0.05，远平面 4096，FOV 70°
            //#if MC >= 26.1
            //$$ this.previewProjection.setupPerspective(0.05F, 4096.0F, 70.0F,
            //$$ 		this.target.width, this.target.height);
            //$$ Matrix4f projectionMatrix = this.previewProjection.getMatrix(new Matrix4f());
            //#else
            Matrix4f projectionMatrix = new Matrix4f().perspective(70.0F * Mth.DEG_TO_RAD,
                    (float) this.target.width / this.target.height, 0.05F, 4096.0F);
            //#endif
            // 备份原版投影矩阵和全局 Uniform，渲染完成后恢复
            RenderSystem.backupProjectionMatrix();
            projectionBackedUp = true;
            if (this.projection == null) {
                //#if MC >= 26.1
                //$$ this.projection = new ProjectionMatrixBuffer("ListMore schematic preview");
                //#else
                this.projection = new PerspectiveProjectionMatrixBuffer("ListMore schematic preview");
                //#endif
            }
            RenderSystem.setProjectionMatrix(this.projection.getBuffer(projectionMatrix), ProjectionType.PERSPECTIVE);
            previousGlobalUniform = RenderSystem.getGlobalSettingsUniform();
            globalUniformCaptured = true;
            this.writeGlobalUniform(camera);
            //#if MC >= 26.2
            //$$ Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
            //#else
            Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
            //#endif
            this.renderMeshes(camera);
            this.renderBlockEntities(camera, transform.yaw(), transform.pitch());
        } finally {
            if (globalUniformCaptured) {
                RenderSystem.setGlobalSettingsUniform(previousGlobalUniform);
            }
            if (projectionBackedUp) {
                RenderSystem.restoreProjectionMatrix();
            }
            modelView.popMatrix();
        }
    }

    // 向 GPU 写入全局 Uniform 缓冲区，包含相机位置和窗口尺寸
    // 使用 Std140 布局，与着色器中的 GlobalSettings 结构体对齐
    private void writeGlobalUniform(Vector3f camera) {
        if (this.globalUniform == null) {
            this.globalUniform = RenderSystem.getDevice().createBuffer(() -> "ListMore preview global settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, GlobalSettingsUniform.UBO_SIZE);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            //#if MC >= 26.3
            //$$ int floorX = Mth.floor(camera.x);
            //$$ int floorY = Mth.floor(camera.y);
            //$$ int floorZ = Mth.floor(camera.z);
            //$$ RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.globalUniform.slice(),
            //$$ 		Std140Builder.onStack(stack, GlobalSettingsUniform.UBO_SIZE)
            //$$ 				.putIVec3(floorX, floorY, floorZ)
            //$$ 				.putFloat(1.0F)
            //$$ 				.putVec3(floorX - camera.x, floorY - camera.y, floorZ - camera.z)
            //$$ 				.putFloat(0.0F)
            //$$ 				.putVec2(Minecraft.getInstance().getWindow().getWidth(), Minecraft.getInstance().getWindow().getHeight())
            //$$ 				.putInt(0).putInt(0)
            //$$ 				.get());
            //#elseif MC >= 1.21.11
            //$$ int floorX = Mth.floor(camera.x);
            //$$ int floorY = Mth.floor(camera.y);
            //$$ int floorZ = Mth.floor(camera.z);
            //$$ RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.globalUniform.slice(),
            //$$ 		Std140Builder.onStack(stack, GlobalSettingsUniform.UBO_SIZE)
            //$$ 				.putIVec3(floorX, floorY, floorZ)
            //$$ 				.putVec3(floorX - camera.x, floorY - camera.y, floorZ - camera.z)
            //$$ 				.putVec2(Minecraft.getInstance().getWindow().getWidth(), Minecraft.getInstance().getWindow().getHeight())
            //$$ 				.putFloat(1.0F).putFloat(0.0F).putInt(0).putInt(0)
            //$$ 				.get());
            //#else
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.globalUniform.slice(),
                    Std140Builder.onStack(stack, GlobalSettingsUniform.UBO_SIZE)
                            .putVec2(Minecraft.getInstance().getWindow().getWidth(), Minecraft.getInstance().getWindow().getHeight())
                            .putFloat(1.0F).putFloat(0.0F).putInt(0)
                            .get());
            //#endif
        }
        RenderSystem.setGlobalSettingsUniform(this.globalUniform);
    }

    // 按距离排序所有网格，为每个网格构建 Transform/SectionInfo Uniform，然后分不透明/半透明两层渲染
    private void renderMeshes(Vector3f camera) {
        var atlas = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS)
                //#if MC >= 26.4
                //$$ .textureView();
                //#else
                .getTextureView();
                //#endif
        List<ChunkMesh> orderedMeshes = this.sortedMeshes;
        if (this.meshOrderDirty || !this.sortCamera.equals(camera)) {
            orderedMeshes.clear();
            orderedMeshes.addAll(this.meshes);
            orderedMeshes.sort(Comparator.comparingDouble(mesh -> -mesh.distanceTo(camera)));
            this.sortCamera.set(camera);
            this.meshOrderDirty = false;
        }
        //#if MC >= 26.4
        //$$ DynamicGpuData.Transform[] transforms = new DynamicGpuData.Transform[orderedMeshes.size()];
        //$$ for (int i = 0; i < orderedMeshes.size(); i++) {
        //$$     ChunkMesh mesh = orderedMeshes.get(i);
        //$$     transforms[i] = new DynamicGpuData.Transform(RenderSystem.getModelViewMatrixCopy(),
        //$$             new Vector4f(1.0F), new Vector3f(mesh.chunk().getMinBlockX() - camera.x, -camera.y,
        //$$             mesh.chunk().getMinBlockZ() - camera.z), new Matrix4f());
        //$$ }
        //$$ GpuBufferSlice[] sectionUniforms = RenderSystem.getDynamicUniforms().writeTransforms(transforms);
        //#elseif MC >= 26.3
        //$$ DynamicGpuData.ChunkSectionInfo[] sections = new DynamicGpuData.ChunkSectionInfo[orderedMeshes.size()];
        //$$ for (int i = 0; i < orderedMeshes.size(); i++) {
        //$$ 	ChunkMesh mesh = orderedMeshes.get(i);
        //$$ 	sections[i] = new DynamicGpuData.ChunkSectionInfo(mesh.chunk().getMinBlockX(), 0,
        //$$ 			mesh.chunk().getMinBlockZ(), 1.0F);
        //$$ }
        //$$ GpuBufferSlice[] sectionUniforms = RenderSystem.getDynamicUniforms().writeChunkSections(sections);
        //#elseif MC >= 1.21.11
        //$$ DynamicUniforms.ChunkSectionInfo[] infos = new DynamicUniforms.ChunkSectionInfo[orderedMeshes.size()];
        //$$ for (int i = 0; i < orderedMeshes.size(); i++) {
        //$$ 	ChunkMesh mesh = orderedMeshes.get(i);
        //$$ 	infos[i] = new DynamicUniforms.ChunkSectionInfo(
        //#if MC >= 26.2
        //$$ 			RenderSystem.getModelViewMatrixCopy(),
        //#else
        //$$ 			new Matrix4f(RenderSystem.getModelViewMatrix()),
        //#endif
        //$$ 			mesh.chunk().getMinBlockX(), 0,
        //$$ 			mesh.chunk().getMinBlockZ(), 1.0F, atlas.getWidth(0), atlas.getHeight(0));
        //$$ }
        //$$ GpuBufferSlice[] sectionUniforms = RenderSystem.getDynamicUniforms().writeChunkSections(infos);
        //#else
        DynamicUniforms.Transform[] transforms = new DynamicUniforms.Transform[orderedMeshes.size()];
        for (int i = 0; i < orderedMeshes.size(); i++) {
            ChunkMesh mesh = orderedMeshes.get(i);
            //#if MC < 1.21.11
            transforms[i] = new DynamicUniforms.Transform(new Matrix4f(RenderSystem.getModelViewMatrix()),
                    new Vector4f(1.0F), new Vector3f(mesh.chunk().getMinBlockX() - camera.x, -camera.y,
                    mesh.chunk().getMinBlockZ() - camera.z), new Matrix4f(), 1.0F);
            //#else
            //$$ transforms[i] = new DynamicUniforms.Transform(new Matrix4f(RenderSystem.getModelViewMatrix()),
            //$$ 		new Vector4f(1.0F), new Vector3f(mesh.chunk().getMinBlockX() - camera.x, -camera.y,
            //$$ 		mesh.chunk().getMinBlockZ() - camera.z), new Matrix4f());
            //#endif
        }
        GpuBufferSlice[] transformUniforms = RenderSystem.getDynamicUniforms().writeTransforms(transforms);
        //#endif
        // 获取顺序索引缓冲区，供没有独立索引缓冲的网格共享使用
        RenderSystem.AutoStorageIndexBuffer sequential = RenderSystem.getSequentialBuffer(
                //#if MC >= 26.2
                //$$ PrimitiveTopology.QUADS
                //#else
                VertexFormat.Mode.QUADS
                //#endif
        );
        // 找出所有网格中最大的顺序索引需求，确保共享缓冲区足够大
        GpuBuffer sharedIndex = this.maxSequentialIndices == 0 ? null : sequential.getBuffer(this.maxSequentialIndices);
        IndexType sharedIndexType = this.maxSequentialIndices == 0 ? null : sequential.type();
        // 先画不透明层，再按远到近绘制半透明层
        //#if MC >= 26.3
        //$$ this.renderLayerGroup(orderedMeshes, sectionUniforms, atlas, sharedIndex, sharedIndexType,
        //$$ 		ChunkSectionLayerGroup.OPAQUE);
        //$$ this.renderLayerGroup(orderedMeshes, sectionUniforms, atlas, sharedIndex, sharedIndexType,
        //$$ 		ChunkSectionLayerGroup.TRANSLUCENT);
        //#elseif MC >= 1.21.11
        //$$ this.renderLayerGroup(orderedMeshes, sectionUniforms, atlas, sharedIndex, sharedIndexType,
        //$$ 		ChunkSectionLayerGroup.OPAQUE);
        //$$ this.renderLayerGroup(orderedMeshes, sectionUniforms, atlas, sharedIndex, sharedIndexType,
        //$$ 		ChunkSectionLayerGroup.TRANSLUCENT);
        //#else
        this.renderLayerGroup(orderedMeshes, transformUniforms, atlas, sharedIndex, sharedIndexType,
                ChunkSectionLayerGroup.OPAQUE);
        this.renderLayerGroup(orderedMeshes, transformUniforms, atlas, sharedIndex, sharedIndexType,
                ChunkSectionLayerGroup.TRANSLUCENT);
        //#endif
    }

    // 为指定的渲染层组（不透明或半透明）创建 RenderPass 并绘制所有网格
    // 每个 ChunkSectionLayer 对应一种渲染管线（如 solid、cutout、translucent）
    private void renderLayerGroup(List<ChunkMesh> orderedMeshes, GpuBufferSlice[] meshUniforms,
                                  GpuTextureView atlas, GpuBuffer sharedIndex, IndexType sharedIndexType,
                                  ChunkSectionLayerGroup group) {
        //#if MC >= 26.4
        //$$ if (this.legacyTerrainUniform == null) {
        //$$     this.legacyTerrainUniform = new LegacyTerrainFixUniform();
        //$$ }
        //$$ this.legacyTerrainUniform.updateBuffer(atlas.getWidth(0), atlas.getHeight(0), 1.0F);
        //$$ try (RenderPass pass = this.openPreviewPass(() -> "ListMore schematic preview " + group.label())) {
        //$$     RenderSystem.bindDefaultUniforms(pass);
        //$$     for (ChunkSectionLayer layer : group.layers()) {
        //$$         pass.setPipeline(RenderSystem.getCompiledPipeline(previewPipeline(layer), pass.activeSubpass()));
        //$$         this.legacyTerrainUniform.drawPass(pass);
        //$$         pass.setUniform("Sampler0", atlas, this.sampler);
        //$$         pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), this.sampler);
        //$$         for (int i = 0; i < orderedMeshes.size(); i++) {
        //$$             SectionBuffers mesh = orderedMeshes.get(i).buffers().get(layer);
        //$$             if (mesh == null || mesh.indexCount() <= 0 || mesh.vertexBuffer().isClosed()) {
        //$$                 continue;
        //$$             }
        //$$             pass.setUniform("DynamicTransforms", meshUniforms[i]);
        //$$             pass.setVertexBuffer(0, mesh.vertexBuffer().slice());
        //$$             pass.setIndexBuffer(mesh.indexBuffer() == null ? sharedIndex : mesh.indexBuffer(),
        //$$                     mesh.indexBuffer() == null ? sharedIndexType : mesh.indexType());
        //$$             pass.drawIndexed(mesh.indexCount(), 1, 0, 0, 0);
        //$$         }
        //$$     }
        //$$ } finally {
        //$$     this.legacyTerrainUniform.endFrame();
        //$$ }
        //#else
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "ListMore schematic preview " + group.label(), this.target.getColorTextureView(),
                //#if MC >= 26.2
                //$$ Optional.empty(),
                //#else
                OptionalInt.empty(),
                //#endif
                this.target.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            // 绑定光照纹理（Sampler2），所有渲染管线都需要
            //#if MC >= 26.3
            //$$ pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), this.sampler);
            //#elseif MC >= 26.1
            //$$ pass.bindTexture("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), this.sampler);
            //#elseif MC >= 1.21.11
            //$$ pass.bindTexture("Sampler2", Minecraft.getInstance().gameRenderer.lightTexture().getTextureView(), this.sampler);
            //#else
            pass.bindSampler("Sampler2", Minecraft.getInstance().gameRenderer.lightTexture().getTextureView());
            //#endif
            //#if MC >= 26.3
            //$$ pass.setUniform("TerrainUniform", RenderSystem.getDynamicUniforms().writeTerrainTransform(
            //$$ 		RenderSystem.getModelViewMatrixCopy(), atlas.getWidth(0), atlas.getHeight(0)));
            //#endif
            for (ChunkSectionLayer layer : group.layers()) {
                //#if MC >= 26.3
                //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(layer.pipeline(false)));
                //#else
                pass.setPipeline(layer.pipeline());
                //#endif
                // 绑定方块纹理图集（Sampler0）
                //#if MC >= 26.3
                //$$ pass.setUniform("Sampler0", atlas, this.sampler);
                //#elseif MC >= 26.1
                //$$ pass.bindTexture("Sampler0", atlas, this.sampler);
                //#elseif MC >= 1.21.11
                //$$ pass.bindTexture("Sampler0", atlas, this.sampler);
                //#else
                pass.bindSampler("Sampler0", atlas);
                //#endif
                List<RenderPass.Draw<GpuBufferSlice[]>> draws = new ArrayList<>();
                for (int i = 0; i < orderedMeshes.size(); i++) {
                    SectionBuffers mesh = orderedMeshes.get(i).buffers().get(layer);
                    if (mesh == null || mesh.indexCount() <= 0 || mesh.vertexBuffer().isClosed()) continue;
                    // 捕获 i 到局部变量，lambda 内不能直接引用循环变量
                    int uniformIndex = i;
                    //#if MC >= 26.3
                    //$$ draws.add(new RenderPass.Draw<>(0, mesh.vertexBuffer(), mesh.indexBuffer(),
                    //$$ 		mesh.indexBuffer() == null ? null : mesh.indexType(), 0, mesh.indexCount(), 0,
                    //$$ 		(slices, uploader) -> uploader.setUniform("ChunkSection", slices[uniformIndex])));
                    //#elseif MC >= 26.2
                    //$$ draws.add(new RenderPass.Draw<>(0, mesh.vertexBuffer(), mesh.indexBuffer(),
                    //$$ 		mesh.indexBuffer() == null ? null : mesh.indexType(), 0, mesh.indexCount(), 0,
                    //$$ 		(slices, uploader) -> uploader.upload("ChunkSection", slices[uniformIndex])));
                    //#elseif MC >= 26.1
                    //$$ draws.add(new RenderPass.Draw<>(0, mesh.vertexBuffer(), mesh.indexBuffer(),
                    //$$ 		mesh.indexBuffer() == null ? null : mesh.indexType(), 0, mesh.indexCount(), 0,
                    //$$ 		(slices, uploader) -> uploader.upload("ChunkSection", slices[uniformIndex])));
                    //#elseif MC >= 1.21.11
                    //$$ draws.add(new RenderPass.Draw<>(0, mesh.vertexBuffer(), mesh.indexBuffer(),
                    //$$ 		mesh.indexBuffer() == null ? null : mesh.indexType(), 0, mesh.indexCount(),
                    //$$ 		(slices, uploader) -> uploader.upload("ChunkSection", slices[uniformIndex])));
                    //#else
                    draws.add(new RenderPass.Draw<>(0, mesh.vertexBuffer(), mesh.indexBuffer(),
                            mesh.indexBuffer() == null ? null : mesh.indexType(), 0, mesh.indexCount(),
                            (slices, uploader) -> uploader.upload("DynamicTransforms", slices[uniformIndex])));
                    //#endif
                }
                if (!draws.isEmpty()) {
                    //#if MC >= 26.3
                    //$$ pass.drawMultipleIndexed(draws, sharedIndex, sharedIndexType, List.of("ChunkSection"), meshUniforms);
                    //#elseif MC >= 1.21.11
                    //$$ pass.drawMultipleIndexed(draws, sharedIndex, sharedIndexType, List.of("ChunkSection"), meshUniforms);
                    //#else
                    pass.drawMultipleIndexed(draws, sharedIndex, sharedIndexType, List.of("DynamicTransforms"), meshUniforms);
                    //#endif
                }
            }
        }
        //#endif
    }

    //#if MC >= 26.4
    //$$ private RenderPass openPreviewPass(java.util.function.Supplier<String> label) {
    //$$     return RenderSystem.getDevice().createCommandEncoder().createRenderPass(label,
    //$$             RenderPassLayouts.COLOR_DEPTH, this.target.getColorTextureView(), this.target.getDepthTextureView());
    //$$ }
    //$$
    //$$ private static RenderPipeline previewPipeline(ChunkSectionLayer layer) {
    //$$     return switch (layer) {
    //$$         case SOLID -> LitematicaPipelines.LEGACY_SOLID_TERRAIN;
    //$$         case CUTOUT -> LitematicaPipelines.LEGACY_CUTOUT_TERRAIN;
    //$$         case TRANSLUCENT -> LitematicaPipelines.LEGACY_TRANSLUCENT;
    //$$     };
    //$$ }
    //#endif

    // 取消未完成的构建，按需缓存已上传的网格和进度
    private void releaseMeshes(boolean cache) {
        this.pending.forEach(BuildTask::cancel);
        this.pending.clear();
        if (this.renderThreadBuild != null) {
            this.renderThreadBuild.geometry.discard();
            this.renderThreadBuild = null;
        }
        if (cache && !this.failed && !this.meshes.isEmpty() && this.meshBytes <= GPU_CACHE_BYTES) {
            this.cachedMeshes.put(this.currentModel, new CachedMeshes(List.copyOf(this.meshes), this.world,
                    this.meshBytes, this.completedSections, this.maxSequentialIndices));
            long retained = this.cachedMeshes.values().stream().mapToLong(CachedMeshes::bytes).sum();
            var oldest = this.cachedMeshes.values().iterator();
            while (retained > GPU_CACHE_BYTES || this.cachedMeshes.size() > 8) {
                CachedMeshes evicted = oldest.next();
                retained -= evicted.bytes();
                evicted.meshes().forEach(ChunkMesh::close);
                oldest.remove();
            }
        } else {
            this.meshes.forEach(ChunkMesh::close);
        }
        this.meshes.clear();
        this.sortedMeshes.clear();
        this.meshOrderDirty = true;
        this.maxSequentialIndices = 0;
        this.meshBytes = 0;
        this.nextToSchedule = 0;
        this.completedSections = 0;
        this.currentModel = null;
        this.world = null;
        this.workerWorld = null;
    }

    private void clearCache() {
        this.cachedMeshes.values().forEach(entry -> entry.meshes().forEach(ChunkMesh::close));
        this.cachedMeshes.clear();
    }

    // Block entities must remain outside the section meshes: their renderers are dynamic.
    private void renderBlockEntities(Vector3f cameraPosition, float cameraYaw, float cameraPitch) {
        if (this.world == null || !this.world.hasBlockEntityData()) {
            return;
        }
        //#if MC < 26.3
        GpuTextureView previousColor = RenderSystem.outputColorTextureOverride;
        GpuTextureView previousDepth = RenderSystem.outputDepthTextureOverride;
        RenderSystem.outputColorTextureOverride = this.target.getColorTextureView();
        RenderSystem.outputDepthTextureOverride = this.target.getDepthTextureView();
        //#endif
        try {
            Minecraft minecraft = Minecraft.getInstance();
            BlockEntityRenderDispatcher dispatcher = minecraft.getBlockEntityRenderDispatcher();
            PoseStack pose = new PoseStack();
            //#if MC < 1.21.10
            PreviewCamera camera = new PreviewCamera();
            camera.setPreviewPose(cameraPosition, cameraYaw, cameraPitch);
            dispatcher.prepare(minecraft.level, camera, minecraft.hitResult);
            MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
            for (BlockEntity blockEntity : this.world.blockEntities()) {
                BlockPos position = blockEntity.getBlockPos();
                pose.pushPose();
                pose.translate(position.getX() - cameraPosition.x, position.getY() - cameraPosition.y,
                        position.getZ() - cameraPosition.z);
                dispatcher.render(blockEntity, 0.0F, pose, buffers);
                pose.popPose();
            }
            buffers.endBatch();
            //#elseif MC < 26.1
            //$$ this.ensureBlockEntityRendererResources(minecraft);
            //$$ PreviewCamera camera = new PreviewCamera();
            //$$ camera.setPreviewPose(cameraPosition, cameraYaw, cameraPitch);
            //$$ dispatcher.prepare(camera);
            //$$ for (BlockEntity blockEntity : this.world.blockEntities()) {
            //$$ 	BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, 0.0F, null);
            //$$ 	if (state == null) {
            //$$ 		continue;
            //$$ 	}
            //$$ 	BlockPos position = blockEntity.getBlockPos();
            //$$ 	pose.pushPose();
            //$$ 	pose.translate(position.getX() - cameraPosition.x, position.getY() - cameraPosition.y,
            //$$ 			position.getZ() - cameraPosition.z);
            //$$ 	CameraRenderState cameraState = new CameraRenderState();
            //$$ 	cameraState.initialized = true;
            //$$ 	cameraState.pos = new Vec3(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            //$$ 	cameraState.blockPos = BlockPos.containing(cameraState.pos);
            //$$ 	cameraState.orientation = new Quaternionf().rotationYXZ(-cameraYaw * Mth.DEG_TO_RAD,
            //$$ 			cameraPitch * Mth.DEG_TO_RAD, 0.0F);
            //$$ 	cameraState.entityPos = cameraState.pos;
            //$$ 	dispatcher.submit(state, pose, this.blockEntitySubmitNodes, cameraState);
            //$$ 	pose.popPose();
            //$$ }
            //$$ this.blockEntityFeatureDispatcher.renderAllFeatures();
            //#elseif MC >= 26.3
            //$$ this.ensureBlockEntityRendererResources(minecraft);
            //$$ CameraRenderState cameraState = new CameraRenderState();
            //$$ cameraState.initialized = true;
            //$$ cameraState.pos = new Vec3(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            //$$ cameraState.blockPos = BlockPos.containing(cameraState.pos);
            //$$ cameraState.orientation = new Quaternionf().rotationYXZ(-cameraYaw * Mth.DEG_TO_RAD,
            //$$ 		cameraPitch * Mth.DEG_TO_RAD, 0.0F);
            //$$ dispatcher.prepare(cameraState.pos);
            //$$ for (BlockEntity blockEntity : this.world.blockEntities()) {
            //$$ 	BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, 0.0F, null, false);
            //$$ 	if (state == null) {
            //$$ 		continue;
            //$$ 	}
            //$$ 	BlockPos position = blockEntity.getBlockPos();
            //$$ 	pose.pushPose();
            //$$ 	pose.translate(position.getX() - cameraPosition.x, position.getY() - cameraPosition.y,
            //$$ 			position.getZ() - cameraPosition.z);
            //$$ 	dispatcher.submit(state, pose, this.blockEntitySubmitNodes, cameraState);
            //$$ 	pose.popPose();
            //$$ }
            //$$ try (FeatureRenderDispatcher.PreparedFrame frame = this.blockEntityFeatureDispatcher.prepareFrame(this.blockEntitySubmitNodes);
            //#if MC >= 26.4
            //$$         RenderPass pass = this.openPreviewPass(() -> "ListMore schematic preview block entities")) {
            //#else
            //$$ 		RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            //$$ 				() -> "ListMore schematic preview block entities", this.target.getColorTextureView(),
            //$$ 				Optional.empty(), this.target.getDepthTextureView(), OptionalDouble.empty())) {
            //#endif
            //$$ 	RenderSystem.bindDefaultUniforms(pass);
            //$$ 	FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            //$$ }
            //#elseif MC >= 26.2
            //$$ this.ensureBlockEntityRendererResources(minecraft);
            //$$ CameraRenderState cameraState = new CameraRenderState();
            //$$ cameraState.initialized = true;
            //$$ cameraState.pos = new Vec3(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            //$$ cameraState.blockPos = BlockPos.containing(cameraState.pos);
            //$$ cameraState.orientation = new Quaternionf().rotationYXZ(-cameraYaw * Mth.DEG_TO_RAD,
            //$$ 		cameraPitch * Mth.DEG_TO_RAD, 0.0F);
            //$$ dispatcher.prepare(cameraState.pos);
            //$$ for (BlockEntity blockEntity : this.world.blockEntities()) {
            //$$ 	BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, 0.0F, null, false);
            //$$ 	if (state == null) {
            //$$ 		continue;
            //$$ 	}
            //$$ 	BlockPos position = blockEntity.getBlockPos();
            //$$ 	pose.pushPose();
            //$$ 	pose.translate(position.getX() - cameraPosition.x, position.getY() - cameraPosition.y,
            //$$ 			position.getZ() - cameraPosition.z);
            //$$ 	dispatcher.submit(state, pose, this.blockEntitySubmitNodes, cameraState);
            //$$ 	pose.popPose();
            //$$ }
            //$$ try (FeatureRenderDispatcher.PreparedFrame frame = this.blockEntityFeatureDispatcher.prepareFrame(this.blockEntitySubmitNodes)) {
            //$$ 	frame.executeSolid();
            //$$ 	frame.executeTranslucent();
            //$$ 	frame.executeOutline();
            //$$ 	frame.executeTranslucentAfterTerrain();
            //$$ 	frame.executeAlwaysOnTop();
            //$$ }
            //#else
            //$$ this.ensureBlockEntityRendererResources(minecraft);
            //$$ CameraRenderState cameraState = new CameraRenderState();
            //$$ cameraState.initialized = true;
            //$$ cameraState.pos = new Vec3(cameraPosition.x, cameraPosition.y, cameraPosition.z);
            //$$ cameraState.blockPos = BlockPos.containing(cameraState.pos);
            //$$ cameraState.orientation = new Quaternionf().rotationYXZ(-cameraYaw * Mth.DEG_TO_RAD,
            //$$ 		cameraPitch * Mth.DEG_TO_RAD, 0.0F);
            //$$ dispatcher.prepare(cameraState.pos);
            //$$ for (BlockEntity blockEntity : this.world.blockEntities()) {
            //$$ 	BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, 0.0F, null);
            //$$ 	if (state == null) {
            //$$ 		continue;
            //$$ 	}
            //$$ 	BlockPos position = blockEntity.getBlockPos();
            //$$ 	pose.pushPose();
            //$$ 	pose.translate(position.getX() - cameraPosition.x, position.getY() - cameraPosition.y,
            //$$ 			position.getZ() - cameraPosition.z);
            //$$ 	dispatcher.submit(state, pose, this.blockEntitySubmitNodes, cameraState);
            //$$ 	pose.popPose();
            //$$ }
            //$$ this.blockEntityFeatureDispatcher.renderAllFeatures();
            //#endif
        } finally {
            //#if MC >= 1.21.10 && MC < 26.2
            //$$ if (this.blockEntityFeatureDispatcher != null) {
            //$$ 	this.blockEntityFeatureDispatcher.endFrame();
            //$$ }
            //#elseif MC >= 26.2
            //$$ if (this.blockEntityRenderBuffers != null) {
            //$$ 	this.blockEntityRenderBuffers.endFrame();
            //$$ }
            //#endif
            //#if MC < 26.3
            RenderSystem.outputColorTextureOverride = previousColor;
            RenderSystem.outputDepthTextureOverride = previousDepth;
            //#endif
        }
    }

    //#if MC >= 26.2
    // Keep block-entity submits and their buffers independent from Minecraft's world renderer.
    //$$ private void ensureBlockEntityRendererResources(Minecraft minecraft) {
    //$$ 	if (this.blockEntityFeatureDispatcher != null) {
    //$$ 		return;
    //$$ 	}
    //$$ 	this.blockEntitySubmitNodes = new SubmitNodeStorage();
    //$$ 	this.blockEntityRenderBuffers = new RenderBuffers(1);
    //$$ 	this.blockEntityGameRenderState = new GameRenderState();
    //$$ 	this.blockEntityFeatureDispatcher = new FeatureRenderDispatcher(this.blockEntityRenderBuffers,
    //$$ 			minecraft.getModelManager(), minecraft.getAtlasManager(), minecraft.font, this.blockEntityGameRenderState);
    //$$ }
    //#elseif MC >= 26.1
    // Keep block-entity submits and their buffers independent from Minecraft's world renderer.
    //$$ private void ensureBlockEntityRendererResources(Minecraft minecraft) {
    //$$ 	if (this.blockEntityFeatureDispatcher != null) {
    //$$ 		return;
    //$$ 	}
    //$$ 	this.blockEntitySubmitNodes = new SubmitNodeStorage();
    //$$ 	this.blockEntityRenderBuffers = new RenderBuffers(1);
    //$$ 	this.blockEntityGameRenderState = new GameRenderState();
    //$$ 	this.blockEntityFeatureDispatcher = new FeatureRenderDispatcher(this.blockEntitySubmitNodes,
    //$$ 			minecraft.getModelManager(), this.blockEntityRenderBuffers.bufferSource(), minecraft.getAtlasManager(),
    //$$ 			this.blockEntityRenderBuffers.outlineBufferSource(), this.blockEntityRenderBuffers.crumblingBufferSource(),
    //$$ 			minecraft.font, this.blockEntityGameRenderState);
    //$$ }
    //#elseif MC >= 1.21.10
    // Keep block-entity submits and their buffers independent from Minecraft's world renderer.
    //$$ private void ensureBlockEntityRendererResources(Minecraft minecraft) {
    //$$ 	if (this.blockEntityFeatureDispatcher != null) {
    //$$ 		return;
    //$$ 	}
    //$$ 	this.blockEntitySubmitNodes = new SubmitNodeStorage();
    //$$ 	this.blockEntityRenderBuffers = new RenderBuffers(1);
    //$$ 	this.blockEntityFeatureDispatcher = new FeatureRenderDispatcher(this.blockEntitySubmitNodes,
    //$$ 			minecraft.getBlockRenderer(), this.blockEntityRenderBuffers.bufferSource(), minecraft.getAtlasManager(),
    //$$ 			this.blockEntityRenderBuffers.outlineBufferSource(), this.blockEntityRenderBuffers.crumblingBufferSource(),
    //$$ 			minecraft.font);
    //$$ }
    //#endif
    private static VertexConsumer offsetVertexConsumer(VertexConsumer delegate, float yOffset) {
        return new YOffsetVertexConsumer(delegate, yOffset);
    }

    // 流体顶点以当前 Section 的局部 Y 写入，需要在写入网格时恢复模型坐标。
    private static final class YOffsetVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float yOffset;

        private YOffsetVertexConsumer(VertexConsumer delegate, float yOffset) {
            this.delegate = delegate;
            this.yOffset = yOffset;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.delegate.addVertex(x, y + this.yOffset, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            this.delegate.setColor(red, green, blue, alpha);
            return this;
        }

        //#if MC >= 1.21.11
        //$$ @Override
        //$$ public VertexConsumer setColor(int color) {
        //$$ 	this.delegate.setColor(color);
        //$$ 	return this;
        //$$ }
        //#endif

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            this.delegate.setUv2(u, v);
            return this;
        }

        //#if MC >= 26.3
        //$$ @Override
        //$$ public VertexConsumer setUv3(float u, float v) {
        //$$ 	this.delegate.setUv3(u, v);
        //$$ 	return this;
        //$$ }
        //#endif

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.delegate.setNormal(x, y, z);
            return this;
        }

        //#if MC >= 1.21.11
        //$$ @Override
        //$$ public VertexConsumer setLineWidth(float width) {
        //$$ 	this.delegate.setLineWidth(width);
        //$$ 	return this;
        //$$ }
        //#endif
    }

    public void clearModel() {
        this.releaseMeshes(true);
        this.closeThumbnail();
        this.failed = false;
    }

    private void closeThumbnail() {
        if (this.thumbnail != null) {
            this.thumbnail.close();
            this.thumbnail = null;
        }
    }

    public boolean hasFailure() {
        return this.failed;
    }

    private record CachedMeshes(List<ChunkMesh> meshes, SchematicPreviewWorld world, long bytes,
                                int completedSections, int maxSequentialIndices) {
    }

    private static final class RenderThreadBuild {
        private final SchematicPreviewModel.Section section;
        private final BlockState[] states;
        private final ChunkMeshBuilder geometry;
        private int nextIndex;

        private RenderThreadBuild(SchematicPreviewModel.Section section, BlockState[] states, ChunkMeshBuilder geometry) {
            this.section = section;
            this.states = states;
            this.geometry = geometry;
        }
    }

    private final class BuildTask {
        private final SchematicPreviewModel.Section section;
        private final CompletableFuture<PreparedSection> result = new CompletableFuture<>();
        private final FutureTask<Void> worker;

        private BuildTask(SchematicPreviewModel.Section section, SchematicPreviewWorld view) {
            this.section = section;
            this.worker = new FutureTask<>(() -> {
                try {
                    this.result.complete(SchematicPreviewRenderer.this.prepareSection(section, view));
                } catch (Throwable failure) {
                    this.result.completeExceptionally(failure);
                    if (failure instanceof Error error) {
                        throw error;
                    }
                }
            }, null);
            BUILD_EXECUTOR.execute(this.worker);
        }

        private void cancel() {
            this.worker.cancel(true);
            BUILD_EXECUTOR.remove(this.worker);
            this.result.thenAccept(section -> {
                if (section != null) {
                    section.close();
                }
            });
        }
    }

    // 在后台解码 Section，并尝试为兼容的方块生成网格
    private PreparedSection prepareSection(SchematicPreviewModel.Section section, SchematicPreviewWorld view) {
        BlockState[] states = new BlockState[4096];
        if (!section.decode(states)) {
            return null;
        }
        //#if MC < 26.1
        // Vanilla block geometry uses the same dispatcher as the chunk compiler. Fluid hooks and
        // mod block renderers may need live client state, so leave those sections to the render thread.
        for (BlockState state : states) {
            if (state != null && (!state.getFluidState().isEmpty()
                    || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft"))) {
                return new PreparedSection(states, null);
            }
        }
        var geometry = new ChunkMeshBuilder(new EnumMap<>(ChunkSectionLayer.class), true);
        view.useDecodedSection(section, states);
        try {
            for (int i = 0; i < states.length; i += 256) {
                if (Thread.currentThread().isInterrupted()) {
                    geometry.close();
                    return null;
                }
                this.buildSection(section, states, view, geometry, i, i + 256);
            }
            return new PreparedSection(null, geometry);
        } catch (RuntimeException failure) {
            geometry.close();
            return new PreparedSection(states, null);
        } catch (Error failure) {
            geometry.close();
            throw failure;
        } finally {
            view.clearDecodedSection();
        }
        //#else
        //$$ return new PreparedSection(states, null);
        //#endif
    }

    private record PreparedSection(BlockState[] states, ChunkMeshBuilder geometry) implements AutoCloseable {
        @Override
        public void close() {
            if (this.geometry != null) {
                this.geometry.close();
            }
        }
    }

    private record SectionBuffers(GpuBuffer vertexBuffer, GpuBuffer indexBuffer, int indexCount,
                                  IndexType indexType) implements AutoCloseable {
        @Override
        public void close() {
            this.vertexBuffer.close();
            if (this.indexBuffer != null) {
                this.indexBuffer.close();
            }
        }
    }

    // 每个区块的网格构建器，按 ChunkSectionLayer 分组管理 BufferBuilder
    private static final class ChunkMeshBuilder implements AutoCloseable {
        private final Map<ChunkSectionLayer, ByteBufferBuilder> allocators;
        private final Map<ChunkSectionLayer, BufferBuilder> builders = new EnumMap<>(ChunkSectionLayer.class);
        private final boolean worker;

        private ChunkMeshBuilder(Map<ChunkSectionLayer, ByteBufferBuilder> allocators, boolean worker) {
            this.allocators = allocators;
            this.worker = worker;
        }

        private BufferBuilder builder(ChunkSectionLayer layer) {
            return this.builders.computeIfAbsent(layer, ignored ->
                    //#if MC >= 26.4
                    //$$ new BufferBuilderSchematic(
                    //#else
                    new BufferBuilder(
                    //#endif
                    this.allocators.computeIfAbsent(layer, unused -> this.worker
                            ? new ByteBufferBuilder(4096, MAX_WORKER_LAYER_BYTES) : new ByteBufferBuilder(4096)),
                    //#if MC >= 26.4
                    //$$ previewPipeline(layer).getPrimitiveTopology(), previewPipeline(layer).getVertexFormatBinding(0)
                    //#elseif MC >= 26.3
                    //$$ layer.pipeline(false).getPrimitiveTopology(), layer.vertexFormat()
                    //#elseif MC >= 26.2
                    //$$ layer.pipeline().getPrimitiveTopology(), layer.vertexFormat()
                    //#else
                    layer.pipeline().getVertexFormatMode(), layer.pipeline().getVertexFormat()
                    //#endif
            ));
        }

        // 将 BufferBuilder 中的网格数据上传到 GPU，创建顶点和索引缓冲区
        // 返回包含各渲染层 GPU 缓冲区的 ChunkMesh
        private ChunkMesh upload(SchematicPreviewModel.Section section) {
            Map<ChunkSectionLayer, SectionBuffers> buffers = new EnumMap<>(ChunkSectionLayer.class);
            long bytes = 0;
            try {
                for (Map.Entry<ChunkSectionLayer, BufferBuilder> entry : this.builders.entrySet()) {
                    // MeshData 上传完成后立即关闭
                    // CPU 侧缓冲不跨帧持有
                    try (MeshData mesh = entry.getValue().build()) {
                        if (mesh == null) {
                            continue;
                        }
                        bytes += mesh.vertexBuffer().remaining();
                        if (mesh.indexBuffer() != null) {
                            bytes += mesh.indexBuffer().remaining();
                        }
                        GpuBuffer vertex = RenderSystem.getDevice().createBuffer(
                                () -> "ListMore preview vertex buffer",
                                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, mesh.vertexBuffer());
                        GpuBuffer index = null;
                        try {
                            index = mesh.indexBuffer() == null ? null : RenderSystem.getDevice().createBuffer(
                                    () -> "ListMore preview index buffer",
                                    GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, mesh.indexBuffer());
                            buffers.put(entry.getKey(), new SectionBuffers(vertex, index,
                                    mesh.drawState().indexCount(), mesh.drawState().indexType()));
                        } catch (RuntimeException | Error failure) {
                            vertex.close();
                            if (index != null) {
                                index.close();
                            }
                            throw failure;
                        }
                    }
                }
                return buffers.isEmpty() ? null : new ChunkMesh(new ChunkPos(section.sectionX(), section.sectionZ()),
                        section.minY() + 8.0F, buffers, bytes);
            } catch (RuntimeException | Error failure) {
                buffers.values().forEach(SectionBuffers::close);
                throw failure;
            } finally {
                this.discard();
            }
        }

        private void discard() {
            try {
                this.allocators.values().forEach(ByteBufferBuilder::discard);
            } finally {
                this.builders.clear();
            }
        }

        @Override
        public void close() {
            this.builders.clear();
            this.allocators.values().forEach(ByteBufferBuilder::close);
            this.allocators.clear();
        }

    }

    // 一个 Section 的 GPU 网格数据
    private record ChunkMesh(ChunkPos chunk, float centerY,
                             Map<ChunkSectionLayer, SectionBuffers> buffers, long bytes) implements AutoCloseable {
        // 计算 Section 中心到相机的三维距离平方，用于远到近的排序
        private double distanceTo(Vector3f camera) {
            float x = this.chunk.getMinBlockX() + 8.0F;
            float z = this.chunk.getMinBlockZ() + 8.0F;
            return Mth.square(x - camera.x) + Mth.square(this.centerY - camera.y) + Mth.square(z - camera.z);
        }

        @Override
        public void close() {
            this.buffers.values().forEach(SectionBuffers::close);
        }
    }

    //#if MC >= 1.21.10 && MC < 26.1
    //$$ private static final class PreviewCamera extends Camera {
    //$$ 	private void setPreviewPose(Vector3f position, float yaw, float pitch) {
    //$$ 		this.setPosition(position.x, position.y, position.z);
    //$$ 		this.setRotation(yaw, pitch);
    //$$ 	}
    //$$ }
    //#elseif MC < 1.21.10
    private static final class PreviewCamera extends Camera {
        private void setPreviewPose(Vector3f position, float yaw, float pitch) {
            this.setPosition(position.x, position.y, position.z);
            this.setRotation(yaw, pitch);
        }
    }
    //#endif

    @Override
    public void close() {
        //#if MC >= 26.4
        //$$ if (this.legacyTerrainUniform != null) {
        //$$     try {
        //$$         this.legacyTerrainUniform.close();
        //$$     } catch (Exception exception) {
        //$$         ListMore.LOGGER.warn("Could not close schematic preview terrain uniform", exception);
        //$$     }
        //$$     this.legacyTerrainUniform = null;
        //$$ }
        //#endif
        this.releaseMeshes(false);
        this.clearCache();
        this.closeThumbnail();
        this.atlasView = null;
        this.meshLevel = null;
        //#if MC >= 1.21.10
        //$$ if (this.blockEntityFeatureDispatcher != null) {
        //$$ 	this.blockEntityFeatureDispatcher.close();
        //$$ 	this.blockEntityFeatureDispatcher = null;
        //$$ }
        //$$ this.blockEntitySubmitNodes = null;
        //#if MC >= 26.2
        //$$ if (this.blockEntityRenderBuffers != null) {
        //$$ 	this.blockEntityRenderBuffers.close();
        //$$ 	this.blockEntityRenderBuffers = null;
        //$$ }
        //#else
        //$$ this.blockEntityRenderBuffers = null;
        //#endif
        //#if MC >= 26.1
        //$$ this.blockEntityGameRenderState = null;
        //#endif
        //#endif
        if (this.target != null) {
            this.target.destroyBuffers();
            this.target = null;
        }
        //#if MC >= 1.21.11
        //$$ if (this.sampler != null) { this.sampler.close(); this.sampler = null; }
        //#endif
        if (this.projection != null) {
            this.projection.close();
            this.projection = null;
        }
        if (this.globalUniform != null) {
            this.globalUniform.close();
            this.globalUniform = null;
        }
        this.sectionAllocators.values().forEach(ByteBufferBuilder::close);
        this.sectionAllocators.clear();
    }
}
