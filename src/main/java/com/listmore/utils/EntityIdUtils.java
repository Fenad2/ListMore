package com.listmore.utils;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;

// 实体 id 查询缓存
// 该工具供渲染热路径使用，避免每个实体每帧查询注册表并生成新的字符串
public final class EntityIdUtils {
    private static final Map<EntityType<?>, String> NORMALIZED_IDS = new ConcurrentHashMap<>();

    private EntityIdUtils() {
    }

    // 返回 trim + 小写后的实体 id，未知实体类型返回空串
    public static String normalizedId(EntityType<?> type) {
        String cached = NORMALIZED_IDS.get(type);
        if (cached != null) {
            return cached;
        }
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        String normalized = key == null ? "" : key.toString().toLowerCase(Locale.ROOT);
        NORMALIZED_IDS.put(type, normalized);
        return normalized;
    }
}
