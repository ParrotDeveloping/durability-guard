package com.yukasu.duraguard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

/** Dayanıklılığı olan tüm eşyalar (başka modların ekledikleri dahil). */
public final class Catalog {
    public enum Group { TOOL, WEAPON, ARMOR, OTHER }

    public static final class Entry {
        public final String id, name, search;
        public final ItemStack icon;
        public final int max;
        public final Group group;

        Entry(Item item, ItemStack icon) {
            this.icon = icon;
            id = BuiltInRegistries.ITEM.getKey(item).toString();
            name = icon.getHoverName().getString();
            search = normalize(name) + " " + id;
            max = icon.getMaxDamage();
            if (icon.is(ItemTags.PICKAXES) || icon.is(ItemTags.AXES) || icon.is(ItemTags.SHOVELS) || icon.is(ItemTags.HOES)) group = Group.TOOL;
            else if (icon.has(DataComponents.WEAPON) || icon.has(DataComponents.PIERCING_WEAPON) || item instanceof ProjectileWeaponItem) group = Group.WEAPON;
            else if (icon.has(DataComponents.EQUIPPABLE)) group = Group.ARMOR;
            else group = icon.has(DataComponents.TOOL) ? Group.TOOL : Group.OTHER;
        }
    }

    private static List<Entry> entries;
    private static Map<String, Entry> byId;
    /** Adların alındığı dil; oyun dili yeniden yükleyince nesne değişir. */
    private static Language language;

    private Catalog() {}

    public static List<Entry> entries() {
        ensure();
        return entries;
    }

    public static Entry get(String id) {
        ensure();
        return byId.get(id);
    }

    private static void ensure() {
        Language lang = Language.getInstance();
        if (entries != null && !entries.isEmpty() && lang == language) return;
        language = lang;
        List<Entry> list = new ArrayList<>();
        Map<String, Entry> ids = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack s = new ItemStack(item);
            if (s.isEmpty() || !s.isDamageableItem()) continue;
            Entry e = new Entry(item, s);
            list.add(e);
            ids.put(e.id, e);
        }
        list.sort(java.util.Comparator.comparing(e -> e.group)); // grup içinde oyunun kendi sırası korunur
        entries = List.copyOf(list);
        byId = ids;
    }

    /** Aramada "elmas kazma" ile "Elmas Kazma"nın, "ı" ile "i"nin eşleşmesi için sadeleştirir. */
    public static String normalize(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            switch (c) {
                case 'ı' -> sb.append('i');
                case 'ş' -> sb.append('s');
                case 'ğ' -> sb.append('g');
                case 'ç' -> sb.append('c');
                case 'ö' -> sb.append('o');
                case 'ü' -> sb.append('u');
                case '\u0307' -> { }
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
