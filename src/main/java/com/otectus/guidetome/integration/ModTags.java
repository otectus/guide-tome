package com.otectus.guidetome.integration;

import com.otectus.guidetome.GuideTome;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * Item tag keys used by the absorption pipeline as override channels.
 */
public final class ModTags {

    private ModTags() {}

    public static final class Items {

        private Items() {}

        public static final TagKey<Item> GUIDE_BOOKS =
                ItemTags.create(GuideTome.id("guide_books"));

        public static final TagKey<Item> ABSORB_BLOCKLIST =
                ItemTags.create(GuideTome.id("absorb_blocklist"));
    }
}
