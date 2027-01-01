package com.yukasu.duraguard;

import com.yukasu.duraguard.gui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Uyarı metinleri ve sesleri. */
public final class Alerts {
    public static final String[] SOUND_NAMES = {"Örs", "Çan", "Pling", "Kalkan"};

    private Alerts() {}

    static void blocked(ItemStack s) {
        Hud.card(Hud.Kind.LOCK, s, name(s) + " kilitli", left(s) + " kaldı, kırılmasın diye durdurdum");
        play(1f);
    }

    static void worn(ItemStack s, Guard.State state, boolean armor) {
        if (state == Guard.State.LOCKED) {
            Hud.card(Hud.Kind.LOCK, s, name(s) + (armor ? " sınıra indi" : " kilitlendi"), left(s) + (armor ? " kaldı, değiştir ya da onar" : " kaldı, sınıra ulaştı"));
            play(1f);
        } else {
            Hud.card(Hud.Kind.EARLY, s, name(s) + " azalıyor", armor ? left(s) + " kaldı" : "Kilide " + num(Guard.remaining(s) - Guard.limit(s)) + " kaldı");
            play(1.35f);
        }
    }

    static void swapped(ItemStack old, ItemStack now) {
        Hud.card(Hud.Kind.INFO, now, "Yedeğe geçtim", name(old) + " sınıra ulaştı");
        play(1.35f);
    }

    /** Menüdeki deneme düğmesi. */
    public static void demo() {
        ItemStack s = new ItemStack(Items.DIAMOND_PICKAXE);
        s.setDamageValue(s.getMaxDamage() - Guard.limit(s));
        blocked(s);
    }

    private static String name(ItemStack s) {
        return s.getHoverName().getString();
    }

    private static String left(ItemStack s) {
        return num(Guard.remaining(s)) + " / " + num(s.getMaxDamage());
    }

    /** 1561 -> 1.561 */
    public static String num(int v) {
        return String.format(java.util.Locale.ROOT, "%,d", v).replace(',', '.');
    }

    public static void play(float pitch) {
        Config c = Config.get();
        if (!c.sound || c.volume <= 0f) return;
        SoundEvent e = switch (c.soundKind) {
            case 1 -> SoundEvents.NOTE_BLOCK_BELL.value();
            case 2 -> SoundEvents.NOTE_BLOCK_PLING.value();
            case 3 -> SoundEvents.SHIELD_BLOCK.value();
            default -> SoundEvents.ANVIL_LAND;
        };
        // Örs sesi diğerlerinden çok daha yüksek kayıtlı
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, c.volume * (c.soundKind == 0 ? 0.35f : 0.8f)));
    }
}
