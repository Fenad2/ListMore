package com.listmore.compat.litematica.schematic.preview;

import com.listmore.ListMore;
import com.listmore.compat.litematica.schematic.preview.model.SchematicPreviewModel;
import com.listmore.compat.litematica.schematic.preview.model.SchematicPreviewScanner;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.SchematicMetadata;
import fi.dy.masa.litematica.schematic.SchematicSchema;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagType;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;

//#if MC >= 26.3
//$$ import fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt;
//#endif

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class SchematicPreviewLoader {
    private static final long CACHE_BYTES = 64L * 1024 * 1024;
    private static final int MAX_CACHE_ENTRIES = 24;
    private static final ExecutorService ATTRIBUTE_EXECUTOR = Executors.newSingleThreadExecutor(
            threadFactory("ListMore preview attributes"));
    private static final ThreadPoolExecutor METADATA_EXECUTOR = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<>(), threadFactory("ListMore preview metadata"));
    private static final ThreadPoolExecutor FILE_EXECUTOR = new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<>(), threadFactory("ListMore preview file"));
    private static final LinkedHashMap<Path, CacheEntry> CACHE = new LinkedHashMap<>(16, 0.75F, true);

    private SchematicPreviewLoader() {
    }

    // 在后台检查文件属性，发现变化就发起加载
    static CompletableFuture<FileCheck> checkFile(Path file, FileStamp previous) {
        var result = new CompletableFuture<FileCheck>();
        ATTRIBUTE_EXECUTOR.execute(() -> {
            if (result.isCancelled()) {
                return;
            }
            try {
                BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
                if (result.isCancelled()) {
                    return;
                }
                var stamp = new FileStamp(attributes.lastModifiedTime(), attributes.size(), attributes.fileKey());
                var check = new FileCheck(stamp, stamp.equals(previous) ? null : load(file, stamp));
                if (!result.complete(check)) {
                    check.discard();
                }
            } catch (IOException | RuntimeException exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    // 同一文件版本共用加载任务和缓存结果
    private static LoadRequest load(Path file, FileStamp stamp) {
        synchronized (CACHE) {
            CacheEntry cached = CACHE.get(file);
            if (cached != null && cached.stamp.equals(stamp) && !cached.model.isCompletedExceptionally()) {
                cached.subscribers++;
                return new LoadRequest(file, cached);
            }
            CacheEntry entry = new CacheEntry(stamp);
            entry.subscribers = 1;
            CACHE.put(file, entry);
            entry.metadataWorker = new FutureTask<>(() -> readMetadata(file, entry), null);
            entry.worker = new FutureTask<>(() -> readAndIndex(file, entry), null);
            METADATA_EXECUTOR.execute(entry.metadataWorker);
            return new LoadRequest(file, entry);
        }
    }

    // 先发布基础信息
    private static void readMetadata(Path file, CacheEntry entry) {
        try {
            entry.info.complete(readMetadata(file));
        } catch (Throwable throwable) {
            ListMore.LOGGER.debug("Schematic preview metadata read failed for {}", file.getFileName(), throwable);
        }
        synchronized (CACHE) {
            if (!entry.model.isCancelled()) {
                FILE_EXECUTOR.execute(entry.worker);
            }
        }
    }

    // 后台继续解析完整模型
    private static void readAndIndex(Path file, CacheEntry entry) {
        long started = System.nanoTime();
        try {
            LitematicaSchematic schematic = LitematicaSchematic.createFromFile(
                    file.getParent(), file.getFileName().toString());
            if (schematic == null) {
                throw new IllegalStateException("Litematica returned no schematic");
            }
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Schematic preview load cancelled");
            }
            long parsed = System.nanoTime();
            entry.schema = schematic.getMetadata().getSchematicSchema();
            SchematicInfo info = entry.info.getNow(null);
            if (info == null) {
                info = SchematicInfo.from(schematic.getMetadata());
                entry.info.complete(info);
            }
            long thumbnailBytes = info.thumbnail() == null ? 0 : (long) info.thumbnail().length * Integer.BYTES;
            SchematicPreviewModel model = SchematicPreviewScanner.index(schematic, entry.stamp.size(), thumbnailBytes);
            synchronized (CACHE) {
                entry.model.complete(model);
                entry.bytes = model.estimatedBytes();
                trimCache();
            }
            ListMore.LOGGER.debug("Schematic preview {}: parse {} ms, index {} ms ({} sections)",
                    file.getFileName(), (parsed - started) / 1_000_000.0,
                    (System.nanoTime() - parsed) / 1_000_000.0, model.sections().size());
        } catch (Throwable throwable) {
            entry.info.completeExceptionally(throwable);
            entry.model.completeExceptionally(throwable);
            synchronized (CACHE) {
                CACHE.remove(file, entry);
            }
        }
    }

    static SchematicInfo readMetadata(Path file) throws IOException {
        var collector = new MetadataCollector();
        NbtIo.parseCompressed(file, collector, NbtAccounter.unlimitedHeap());
        if (!(collector.getResult() instanceof CompoundTag root) || !root.contains("Metadata")) {
            throw new IOException("Missing schematic metadata");
        }
        SchematicMetadata metadata = new SchematicMetadata();
        //#if MC >= 26.3
        //$$ metadata.readData(DataConverterNbt.fromVanillaCompound(root.getCompoundOrEmpty("Metadata")));
        //#else
        metadata.readFromNBT(root.getCompoundOrEmpty("Metadata"));
        //#endif
        return SchematicInfo.from(metadata);
    }

    // 超出容量时优先淘汰最久未访问的已完成条目
    private static void trimCache() {
        long bytes = 0;
        for (CacheEntry entry : CACHE.values()) {
            bytes += entry.bytes;
        }
        Iterator<CacheEntry> oldest = CACHE.values().iterator();
        while (oldest.hasNext() && (bytes > CACHE_BYTES || CACHE.size() > MAX_CACHE_ENTRIES)) {
            CacheEntry entry = oldest.next();
            if (entry.model.isDone()) {
                bytes -= entry.bytes;
                oldest.remove();
            }
        }
    }

    private static ThreadFactory threadFactory(String prefix) {
        AtomicInteger nextId = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + "-" + nextId.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
            return thread;
        };
    }

    static final class LoadRequest {
        private final Path file;
        private final CacheEntry entry;
        private boolean released;

        private LoadRequest(Path file, CacheEntry entry) {
            this.file = file;
            this.entry = entry;
        }

        CompletableFuture<SchematicInfo> infoFuture() {
            return this.entry.info;
        }

        CompletableFuture<SchematicPreviewModel> modelFuture() {
            return this.entry.model;
        }

        SchematicSchema schema() {
            return this.entry.schema;
        }

        void release() {
            synchronized (CACHE) {
                if (this.released) {
                    return;
                }
                this.released = true;
                if (--this.entry.subscribers == 0 && !this.entry.model.isDone()) {
                    CACHE.remove(this.file, this.entry);
                    this.entry.worker.cancel(true);
                    this.entry.metadataWorker.cancel(true);
                    FILE_EXECUTOR.remove(this.entry.worker);
                    METADATA_EXECUTOR.remove(this.entry.metadataWorker);
                    this.entry.info.cancel(false);
                    this.entry.model.cancel(false);
                }
            }
        }

    }

    public record SchematicInfo(String name, String author, long timeCreated, long timeModified,
                                boolean modified, int regionCount, int totalVolume, int totalBlocks,
                                int sizeX, int sizeY, int sizeZ, int[] thumbnail) {
        private static SchematicInfo from(SchematicMetadata metadata) {
            var size = metadata.getEnclosingSize();
            int[] pixels = metadata.getPreviewImagePixelData();
            int side = pixels == null ? 0 : (int) Math.sqrt(pixels.length);
            int[] thumbnail = side > 0 && side <= 512 && side * side == pixels.length ? pixels : null;
            return new SchematicInfo(metadata.getName(), metadata.getAuthor(), metadata.getTimeCreated(),
                    metadata.getTimeModified(), metadata.hasBeenModified(), metadata.getRegionCount(),
                    metadata.getTotalVolume(), metadata.getTotalBlocks(), size.getX(), size.getY(), size.getZ(), thumbnail);
        }
    }

    record FileCheck(FileStamp stamp, LoadRequest request) {
        void discard() {
            if (this.request != null) {
                this.request.release();
            }
        }
    }

    record FileStamp(FileTime modifiedTime, long size, Object fileKey) {
    }

    // 收到基础信息后结束读取，跳过后续字段
    private static final class MetadataCollector extends CollectFields {
        private MetadataCollector() {
            super(new FieldSelector(CompoundTag.TYPE, "Metadata"));
        }

        @Override
        public EntryResult visitEntry(TagType<?> type) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Schematic metadata load cancelled");
            }
            return super.visitEntry(type);
        }

        @Override
        public ValueResult visitContainerEnd() {
            ValueResult result = super.visitContainerEnd();
            if (this.depth() == 1) {
                super.visitContainerEnd();
                return ValueResult.HALT;
            }
            return result;
        }
    }

    private static final class CacheEntry {
        private final FileStamp stamp;
        private final CompletableFuture<SchematicInfo> info = new CompletableFuture<>();
        private final CompletableFuture<SchematicPreviewModel> model = new CompletableFuture<>();
        private FutureTask<Void> worker;
        private FutureTask<Void> metadataWorker;
        private SchematicSchema schema;
        private int subscribers;
        private long bytes;

        private CacheEntry(FileStamp stamp) {
            this.stamp = stamp;
        }
    }
}
