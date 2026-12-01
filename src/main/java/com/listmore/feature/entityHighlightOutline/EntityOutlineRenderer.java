package com.listmore.feature.entityHighlightOutline;

import com.listmore.config.ListEntryToggleConfig;
import com.listmore.config.ListMoreConfigs;
import com.listmore.feature.soundSourceHighlight.SoundSourceHighlightManager;
import com.listmore.utils.EntityIdUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class EntityOutlineRenderer {
    private EntityOutlineRenderer() {
    }

    public static boolean shouldRender(Entity entity) {
        if (entity == null || entity.isRemoved()) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || entity == client.player) {
            return false;
        }

        if (SoundSourceHighlightManager.getInstance().isEntityHighlighted(entity)) {
            return true;
        }
        if (!ListMoreConfigs.Generic.ENTITY_HIGHLIGHT_OUTLINE_ENABLED.getBooleanValue()) {
            return false;
        }

        return ListEntryToggleConfig.isEnabledNormalized(
                ListMoreConfigs.Generic.ENTITY_HIGHLIGHT_OUTLINE_LIST,
                EntityIdUtils.normalizedId(entity.getType()));
    }

    public static int getOutlineColorRgb() {
        return ListMoreConfigs.Generic.ENTITY_HIGHLIGHT_OUTLINE_COLOR.getIntegerValue() & 0x00FFFFFF;
    }
}
