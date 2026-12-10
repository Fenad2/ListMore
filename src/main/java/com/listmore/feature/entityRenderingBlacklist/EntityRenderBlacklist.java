package com.listmore.feature.entityRenderingBlacklist;

import com.listmore.config.ListEntryToggleConfig;
import com.listmore.config.ListMoreConfigs;
import com.listmore.utils.EntityIdUtils;
import com.listmore.utils.WorldRenderUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class EntityRenderBlacklist {
    private EntityRenderBlacklist() {
    }

    // 判断是否应被跳过渲染
    public static boolean shouldSkipRendering(Entity entity) {
        if (entity == null || !ListMoreConfigs.Generic.ENTITY_RENDERING_BLACKLIST.getBooleanValue()) {
            return false;
        }

        String entityId = EntityIdUtils.normalizedId(entity.getType());
        if (!ListEntryToggleConfig.isEnabledNormalized(ListMoreConfigs.Generic.ENTITY_RENDERING_BLACKLIST_LIST, entityId)) {
            return false;
        }

        int range = ListMoreConfigs.Generic.ENTITY_RENDERING_BLACKLIST_RANGE.getIntegerValue();
        if (range <= 0) {
            return true;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return true;
        }

        Vec3 cameraPosition = WorldRenderUtils.getCameraPosition();
        return cameraPosition.distanceToSqr(entity.position()) > (double) range * range;
    }
}
