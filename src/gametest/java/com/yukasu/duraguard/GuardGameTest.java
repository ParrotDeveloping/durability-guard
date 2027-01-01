package com.yukasu.duraguard;

import com.mojang.blaze3d.platform.InputConstants;
import com.yukasu.duraguard.gui.GuardScreen;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/** Gerçek oyunda hayatta kalma modunda: kaz, vur, sağ tıkla; sınırda durduğunu ve gerisinin çalıştığını doğrula. */
public class GuardGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext sp;

    @Override
    public void runTest(ClientGameTestContext c) {
        ctx = c;
        try (TestSingleplayerContext s = c.worldBuilder().create()) {
            sp = s;
            cmd("time set 6000", "gamerule spawn_mobs false", "gamemode survival @a", "fill -12 199 -12 12 199 12 stone_bricks", "tp @a 0.5 200 0.5 180 0");
            ctx.waitTicks(60);
            mining();
            fragile();
            using();
            attacking();
            scopes();
            swapping();
            worn();
            menu();
        }
    }

    /** 102 kalan kazma tam 100'de durmalı. */
    private void mining() {
        hold("diamond_pickaxe", 1561 - 102);
        cmd("fill 0 201 -8 0 201 -1 stone");
        ctx.waitTicks(5);
        ctx.takeScreenshot("hud_01_erken");
        ctx.getInput().holdKey(o -> o.keyAttack);
        ctx.waitTicks(100);
        ctx.takeScreenshot("hud_02_kilitli");
        check("kazma sınırda durdu", mc -> left(mc) == 100);
        check("yalnızca iki taş kırıldı", mc -> air(mc, -1) && air(mc, -2) && !air(mc, -3));
        check("sunucuda da aynı", mc -> mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().getMainHandItem().getDamageValue() == 1461);

        // Zorlama tuşu basılıyken sürmeli
        ctx.getInput().holdKey(DuraGuardClient.BYPASS);
        ctx.waitTicks(40);
        check("zorlama tuşu kazdırdı", mc -> left(mc) < 100);
        ctx.getInput().releaseKey(DuraGuardClient.BYPASS);
        ctx.waitTicks(10);
        int stuck = ctx.computeOnClient(GuardGameTest::left);
        ctx.waitTicks(40);
        check("tuş bırakılınca yine durdu", mc -> left(mc) == stuck);
        ctx.getInput().releaseKey(o -> o.keyAttack);

        // Kapat/aç tuşu
        ctx.getInput().pressKey(DuraGuardClient.TOGGLE);
        ctx.waitTicks(8);
        ctx.takeScreenshot("hud_03_kapali");
        cmd("fill 0 201 -8 0 201 -1 stone");
        ctx.getInput().holdKeyFor(o -> o.keyAttack, 40);
        check("mod kapalıyken kazıldı", mc -> left(mc) < stuck);
        ctx.getInput().pressKey(DuraGuardClient.TOGGLE);
        ctx.waitTicks(3);
        check("mod yeniden açık", mc -> Config.get().enabled);

        // Dayanıklılık harcamayan kırma serbest
        cmd("fill 0 201 -8 0 201 -1 air", "setblock 0 200 -1 stone_bricks", "setblock 0 201 -1 torch");
        ctx.waitTicks(5);
        ctx.getInput().holdKeyFor(o -> o.keyAttack, 5);
        ctx.waitTicks(5);
        check("meşale kilitli kazmayla kırıldı", mc -> air(mc, -1));

        // Yüzde
        ctx.runOnClient(mc -> {
            Config.get().percent = true;
            Config.get().pct = 10;
        });
        check("yüzde 10 = 157", mc -> Guard.limit(mc.player.getMainHandItem()) == 157);
        ctx.runOnClient(mc -> Config.get().percent = false);
    }

    private void fragile() {
        hold("golden_pickaxe", 0);
        check("altın kazma baştan kilitli değil", mc -> Guard.limit(mc.player.getMainHandItem()) == 7 && !Guard.locked(mc.player.getMainHandItem()));
        cmd("fill 0 201 -8 0 201 -1 stone");
    }

    private void using() {
        // Kilitli baltayla sandık açılır ama kütük soyulmaz
        cmd("fill 0 200 -8 0 201 -1 air", "setblock 0 201 -2 chest");
        hold("diamond_axe", 1561 - 90);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitForScreen(ContainerScreen.class);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
        cmd("setblock 0 201 -2 oak_log");
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(10);
        check("kilitli balta kütüğü soymadı", mc -> mc.level.getBlockState(new BlockPos(0, 201, -2)).is(Blocks.OAK_LOG) && left(mc) == 90);
        // Balta bir şey yapmayacaksa öteki eldeki meşale konabilmeli
        cmd("setblock 0 201 -2 stone", "item replace entity @a weapon.offhand with torch 4");
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(10);
        check("öteki eldeki meşale kondu", mc -> !air(mc, -1));
        cmd("setblock 0 201 -1 air", "item replace entity @a weapon.offhand with air", "setblock 0 201 -2 air");
        hold("diamond_axe", 0);
        cmd("setblock 0 201 -2 oak_log");
        ctx.waitTicks(5);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(10);
        check("sağlam balta kütüğü soydu", mc -> mc.level.getBlockState(new BlockPos(0, 201, -2)).is(Blocks.STRIPPED_OAK_LOG));
        cmd("setblock 0 201 -2 air", "give @a arrow 8");
        hold("bow", 384 - 60);
        ctx.getInput().holdKeyFor(o -> o.keyUse, 25);
        ctx.waitTicks(5);
        check("kilitli yay atmadı", mc -> left(mc) == 60);
        hold("bow", 0);
        ctx.getInput().holdKeyFor(o -> o.keyUse, 25);
        ctx.waitTicks(5);
        check("sağlam yay attı", mc -> left(mc) == 383);
        hold("shield", 336 - 40);
        ctx.getInput().holdKey(o -> o.keyUse);
        ctx.waitTicks(5);
        check("kilitli kalkan kalkmadı", mc -> !mc.player.isUsingItem());
        ctx.getInput().releaseKey(o -> o.keyUse);
    }

    private void attacking() {
        cmd("summon pig 0.5 200 -1.2 {NoAI:1b,Tags:[\"t\"]}", "tp @a 0.5 200 0.5 180 30");
        hold("diamond_sword", 1561 - 80);
        ctx.waitTicks(20);
        ctx.getInput().pressKey(o -> o.keyAttack);
        ctx.waitTicks(10);
        check("kilitli kılıç vurmadı", mc -> left(mc) == 80);
        ctx.runOnClient(mc -> Config.get().attack = false);
        ctx.getInput().pressKey(o -> o.keyAttack);
        ctx.waitTicks(10);
        check("vurma serbestken vurdu", mc -> left(mc) == 79);
        ctx.runOnClient(mc -> Config.get().attack = true);
        cmd("kill @e[tag=t]", "tp @a 0.5 200 0.5 180 0");
    }

    private void scopes() {
        hold("iron_pickaxe", 250 - 50);
        check("tüm itemler: kilitli", mc -> Guard.locked(mc.player.getMainHandItem()));
        ctx.runOnClient(mc -> Config.get().all = false);
        check("seçili değil: serbest", mc -> !Guard.locked(mc.player.getMainHandItem()));
        ctx.runOnClient(mc -> Config.get().rules.add(new Config.Rule("minecraft:iron_pickaxe")));
        check("seçilince kilitli", mc -> Guard.locked(mc.player.getMainHandItem()));
        ctx.runOnClient(mc -> Config.get().rules.getFirst().limit = 30);
        check("özel sınır 30: serbest", mc -> !Guard.locked(mc.player.getMainHandItem()));
        ctx.runOnClient(mc -> {
            Config.get().all = true;
            Config.get().rules.getFirst().limit = 0;
            Config.get().rules.getFirst().on = false;
        });
        check("muaf: serbest", mc -> !Guard.locked(mc.player.getMainHandItem()));
        ctx.runOnClient(mc -> Config.get().rules.clear());
    }

    private void swapping() {
        cmd("clear @a", "fill 0 201 -8 0 201 -1 stone");
        hold("diamond_pickaxe", 1561 - 101);
        cmd("item replace entity @a hotbar.3 with iron_pickaxe", "item replace entity @a hotbar.5 with diamond_shovel");
        ctx.runOnClient(mc -> Config.get().swap = true);
        ctx.waitTicks(5);
        ctx.getInput().holdKeyFor(o -> o.keyAttack, 60);
        check("yedek kazmaya geçti ve sürdü", mc -> mc.player.getInventory().getSelectedSlot() == 3 && left(mc) < 250 && Guard.remaining(mc.player.getInventory().getItem(0)) == 100);
        ctx.takeScreenshot("hud_04_yedek");
        ctx.runOnClient(mc -> {
            Config.get().swap = false;
            mc.player.getInventory().setSelectedSlot(0);
        });
        cmd("fill 0 201 -8 0 201 -1 air");
    }

    /** Göğüslük darbe alınca uyarı kartı. */
    private void worn() {
        cmd("item replace entity @a armor.chest with diamond_chestplate[damage=427]", "item replace entity @a armor.head with iron_helmet[damage=20]");
        ctx.waitTicks(80);
        cmd("execute as @a run damage @s 4 minecraft:mob_attack");
        ctx.waitTicks(6);
        ctx.takeScreenshot("hud_05_zirh");
        check("göğüslük yıprandı ve sınıra indi", mc -> Guard.remaining(mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)) == 100);
        cmd("effect give @a instant_health 1 5");
    }

    private void menu() {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = "tr_tr";
            mc.getLanguageManager().setSelected("tr_tr");
            mc.reloadResourcePacks();
        });
        ctx.waitFor(mc -> mc.gui.overlay() == null && Blocks.DIAMOND_ORE.getName().getString().startsWith("Elmas"));
        cmd("item replace entity @a hotbar.1 with diamond_sword[damage=700]", "item replace entity @a hotbar.2 with bow[damage=250]", "item replace entity @a hotbar.4 with shears[damage=60]",
                "item replace entity @a hotbar.0 with netherite_pickaxe[damage=640]");
        ctx.waitTicks(70);
        ctx.takeScreenshot("hud_06_oyun");
        ctx.getInput().pressKey(DuraGuardClient.MENU);
        ctx.waitForScreen(GuardScreen.class);
        ctx.waitTicks(30);
        ctx.takeScreenshot("gui_1_durum");
        clickGui(50, 50.5 + 24);
        ctx.waitTicks(20);
        ctx.takeScreenshot("gui_2_esyalar");
        // Izgaradan üç eşya ekle, birini muaf yap, birine özel sınır ver
        for (int i = 0; i < 3; i++) clickGui(102 + 14 + 21 * (i + 1), 32 + 26 + 40 + 14);
        check("üç kural eklendi", mc -> Config.get().rules.size() == 3);
        ctx.runOnClient(mc -> Config.get().rules.get(1).on = false);
        clickGui(102 + 332 - 140 + 60, 32 + 26 + 20 + 3 + 28);
        check("sürgü özel sınır verdi", mc -> Config.get().rules.getFirst().limit > 0);
        ctx.waitTicks(15);
        ctx.takeScreenshot("gui_3_kurallar");
        ctx.getInput().typeChars("elmas");
        ctx.waitTicks(20);
        ctx.takeScreenshot("gui_4_arama");
        clickGui(50, 50.5 + 48);
        ctx.waitTicks(30);
        ctx.takeScreenshot("gui_5_koruma");
        ctx.waitTicks(28);
        ctx.takeScreenshot("gui_5b_koruma");
        clickGui(50, 50.5 + 72);
        ctx.waitTicks(20);
        ctx.takeScreenshot("gui_6_uyari");
        ctx.runOnClient(mc -> Alerts.demo());
        ctx.waitTicks(4);
        ctx.takeScreenshot("gui_7_deneme");
        clickGui(50, 50.5 + 96);
        ctx.waitTicks(70);
        ctx.takeScreenshot("gui_8_ayarlar");
        // Ana anahtar
        clickGui(46, -34);
        check("menüden kapandı", mc -> !Config.get().enabled);
        ctx.runOnClient(mc -> Config.get().theme = 1);
        ctx.waitTicks(15);
        ctx.takeScreenshot("gui_9_kapali_bakir");
        clickGui(46, -34);
        check("menüden açıldı", mc -> Config.get().enabled);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(1);
            Config.get().theme = 2;
        });
        ctx.waitTicks(60);
        ctx.takeScreenshot("gui_10_kucuk_olcek");
        // 1080p: arayüz ölçeği 4
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            Config.get().theme = 0;
            mc.getWindow().setWindowed(1920, 1080);
        });
        ctx.waitTicks(20);
        DuraGuardClient.LOGGER.info("TEST ölçek: {}", ctx.<String, RuntimeException>computeOnClient(mc -> mc.getWindow().getScreenWidth() + "x" + mc.getWindow().getScreenHeight() + " / " + mc.getWindow().getGuiScale()));
        for (int i = 0; i < 5; i++) {
            clickGui(50, 50.5 + 24 * i);
            ctx.waitTicks(30);
            ctx.takeScreenshot("hd_" + i);
        }
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        check("ayarlar kaydedildi", mc -> java.nio.file.Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("duraguard.json")));
    }

    // --- Yardımcılar ---

    private void cmd(String... cs) {
        for (String c : cs) sp.getServer().runCommand(c);
    }

    private void hold(String item, int damage) {
        cmd("item replace entity @a hotbar.0 with " + item + "[damage=" + damage + "]");
        ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
        ctx.waitTicks(15);
    }

    private static int left(Minecraft mc) {
        return Guard.remaining(mc.player.getMainHandItem());
    }

    private static boolean air(Minecraft mc, int z) {
        return mc.level.getBlockState(new BlockPos(0, 201, z)).isAir();
    }

    private void check(String what, Predicate<Minecraft> test) {
        String state = ctx.computeOnClient(mc -> test.test(mc) ? null : "elde " + mc.player.getMainHandItem() + " kalan " + left(mc));
        if (state != null) {
            ctx.takeScreenshot("hata");
            throw new AssertionError(what + " (" + state + ")");
        }
        DuraGuardClient.LOGGER.info("TEST TAMAM: {}", what);
    }

    /** Panelin sol üstüne göre GUI koordinatına tıklar; eksi y alttan ölçülür. */
    private void clickGui(double x, double y) {
        double[] p = ctx.computeOnClient(mc -> {
            int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
            double px = (w - Math.min(452, w - 12)) / 2.0 + x, ph = Math.min(264, h - 12), py = (h - ph) / 2.0 + (y < 0 ? ph + y : y);
            return new double[] {px * mc.getWindow().getScreenWidth() / w, py * mc.getWindow().getScreenHeight() / h};
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }
}
