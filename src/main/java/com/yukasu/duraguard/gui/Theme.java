package com.yukasu.duraguard.gui;

import com.yukasu.duraguard.Col;
import com.yukasu.duraguard.Config;
import com.yukasu.duraguard.Guard;

/** Alet malzemelerinden gelen vurgu renkleri. Durum renkleri (yeşil, sarı, kırmızı) temadan bağımsızdır. */
public record Theme(String name, int a, int b) {
    public static final Theme[] ALL = {
            new Theme("Elmas", 0x63F0E4, 0x2C8FE8),
            new Theme("Bakır", 0xFF9C6E, 0x48BFA0),
            new Theme("Altın", 0xFFDD66, 0xF08A2C),
            new Theme("Zümrüt", 0x5DF094, 0x149E78),
            new Theme("Netherit", 0xCDB4C4, 0x7A5A74),
    };

    static final int GOOD = 0x54E08A, WARN = 0xFFC145, BAD = 0xFF5A5F;
    static final int PANEL_TOP = 0xF5141820, PANEL_BOTTOM = 0xF50B0D12;
    static final int SIDE = 0x59000000;
    static final int CARD = 0x0DFFFFFF, CARD_HOVER = 0x1CFFFFFF;
    static final int TEXT = 0xFFECEFF4, MUTED = 0xFF949DAC, FAINT = 0xFF646D7C, INK = 0xFF081114;

    static Theme current() {
        return ALL[Config.get().theme];
    }

    int at(float t) {
        return Col.mix(a, b, t);
    }

    static int state(Guard.State s) {
        return switch (s) {
            case LOCKED -> BAD;
            case EARLY -> WARN;
            case OK -> GOOD;
            case NONE -> 0x7D8796;
        };
    }
}
