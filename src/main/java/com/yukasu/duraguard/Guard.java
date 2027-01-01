package com.yukasu.duraguard;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.FoodOnAStickItem;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.WeatheringCopperGolemStatueBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Hangi eşyanın kilitli olduğuna ve bir hareketin durdurulup durdurulmayacağına karar verir.
 * Yalnızca dayanıklılık harcayacak hareketler durdurulur: kilitli kazmayla sandık açmak ya da çiçek koparmak serbesttir.
 */
public final class Guard {
    /** Bundan aşağısı güvenli değil: bazı eşyalar tek harekette birkaç puan harcar. */
    public static final int MIN_LIMIT = 5;

    public enum State { NONE, OK, EARLY, LOCKED }

    private Guard() {}

    // --- Eşyanın durumu ---

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    public static int remaining(ItemStack s) {
        return s.getMaxDamage() - s.getDamageValue();
    }

    /** Kalan dayanıklılık bu sayıya inince eşya kilitlenir. */
    public static int limit(ItemStack s) {
        Config.Rule r = Config.get().find(id(s));
        return limit(s.getMaxDamage(), r == null ? 0 : r.limit);
    }

    public static int limit(int max, int custom) {
        Config c = Config.get();
        int l;
        if (custom > 0) l = custom;
        else if (c.percent) l = (int) Math.ceil(max * c.pct / 100.0);
        // Ömrü zaten sınırdan kısa olan eşya (altın kazma: 32) baştan kilitli olmasın
        else l = c.points < max ? c.points : (int) Math.ceil(max * 0.2);
        return Math.min(Math.max(l, MIN_LIMIT), Math.max(1, max - 1));
    }

    public static boolean protects(ItemStack s) {
        if (s.isEmpty() || !s.isDamageableItem()) return false;
        Config c = Config.get();
        Config.Rule r = c.find(id(s));
        return c.all ? r == null || r.on : r != null && r.on;
    }

    /** Ana anahtardan bağımsız durum. */
    public static State state(ItemStack s) {
        if (!protects(s)) return State.NONE;
        int left = remaining(s), limit = limit(s), early = Config.get().early;
        if (left <= limit) return State.LOCKED;
        if (early > 0 && left <= limit + Math.min(early, Math.max(1, s.getMaxDamage() * 15 / 100))) return State.EARLY;
        return State.OK;
    }

    public static boolean locked(ItemStack s) {
        return Config.get().enabled && state(s) == State.LOCKED;
    }

    private static boolean active(LocalPlayer p) {
        return p != null && Config.get().enabled && !p.hasInfiniteMaterials() && !p.isSpectator() && !DuraGuardClient.BYPASS.isDown();
    }

    // --- Hareket kontrolleri; true: durdur ---

    /** Sol tık tuşu işlenmeden önce: kolun sallanmasını da engeller. */
    static boolean stopAttackKey(Minecraft mc, LocalPlayer p) {
        HitResult hit = mc.hitResult;
        if (hit == null || mc.level == null || mc.gameMode == null) return false;
        boolean stop = false;
        if (p.getMainHandItem().has(DataComponents.PIERCING_WEAPON)) stop = stopPierce(p);
        else if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) stop = stopMine(p, b.getBlockPos());
        else if (hit instanceof EntityHitResult e) stop = stopAttack(p, e.getEntity());
        if (stop) mc.gameMode.stopDestroyBlock();
        return stop;
    }

    public static boolean stopMine(LocalPlayer p, BlockPos pos) {
        if (!active(p) || !Config.get().mine) return false;
        ItemStack s = p.getMainHandItem();
        if (!locked(s)) return false;
        BlockState state = p.level().getBlockState(pos);
        if (state.isAir() || !miningCosts(s, state, p.level(), pos)) return false;
        blocked(p, s, state);
        return true;
    }

    private static boolean miningCosts(ItemStack s, BlockState state, Level level, BlockPos pos) {
        Tool tool = s.get(DataComponents.TOOL);
        if (tool == null || tool.damagePerBlock() <= 0) return false;
        if (s.getItem() instanceof ShearsItem) return !state.is(BlockTags.FIRE);
        return state.getDestroySpeed(level, pos) != 0f;
    }

    public static boolean stopAttack(LocalPlayer p, Entity target) {
        if (!active(p) || !Config.get().attack) return false;
        if (!(target instanceof LivingEntity) && !(target instanceof EnderDragonPart)) return false;
        ItemStack s = p.getMainHandItem();
        Weapon w = s.get(DataComponents.WEAPON);
        if (w == null || w.itemDamagePerAttack() <= 0 || !locked(s)) return false;
        blocked(p, s, null);
        return true;
    }

    public static boolean stopPierce(LocalPlayer p) {
        if (!active(p) || !Config.get().attack) return false;
        ItemStack s = p.getMainHandItem();
        if (!locked(s)) return false;
        blocked(p, s, null);
        return true;
    }

    public static boolean stopUseOn(LocalPlayer p, InteractionHand hand, BlockHitResult hit) {
        if (!active(p) || !Config.get().use) return false;
        ItemStack s = p.getItemInHand(hand);
        if (!locked(s) || !useOnCosts(p, s, hand, hit)) return false;
        blocked(p, s, null);
        return true;
    }

    /** Oyunun sırasıyla aynı: önce bloğun kendi etkileşimi, sonra eşyanınki. */
    private static boolean useOnCosts(LocalPlayer p, ItemStack s, InteractionHand hand, BlockHitResult hit) {
        Level level = p.level();
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        Item item = s.getItem();
        if (!p.isSecondaryUseActive()) {
            if (block instanceof TntBlock && item instanceof FlintAndSteelItem) return true;
            if (block instanceof BeehiveBlock && item instanceof ShearsItem) return state.getValue(BeehiveBlock.HONEY_LEVEL) >= 5;
            if (block instanceof PumpkinBlock && item instanceof ShearsItem) return true;
            if (block instanceof CampfireBlock && s.is(ItemTags.DOUSES_CAMPFIRES) && state.getValue(CampfireBlock.LIT)) return true;
            if (block instanceof WeatheringCopperGolemStatueBlock && s.is(ItemTags.AXES)) return true;
            if (opensByHand(block)) return false;
        }
        if (item instanceof FlintAndSteelItem) return true;
        if (item instanceof ShearsItem && block instanceof GrowingPlantHeadBlock plant) return !plant.isMaxAge(state);
        if (item instanceof BrushItem) return block instanceof BrushableBlock;
        return transforms(p, s, hand, hit, level, pos);
    }

    /** Kütük soyma, toprak sürme, yol açma, pas kazıma: oyun gerçekten bir şeye çevirecek mi? */
    private static boolean transforms(LocalPlayer p, ItemStack s, InteractionHand hand, BlockHitResult hit, Level level, BlockPos pos) {
        Holder<BlockTransformer> t = s.get(DataComponents.BLOCK_TRANSFORMER);
        if (t == null) return false;
        if (hand == InteractionHand.MAIN_HAND && p.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) && !p.isSecondaryUseActive()) return false;
        for (BlockTransformer.BlockTransformData d : t.value().transforms()) {
            if (d.itemDamagePerUse() > 0 && !d.disallowedFaces().contains(hit.getDirection())
                    && d.blockStateProvider().value().getOptionalState(level, level.getRandom(), pos) != null) return true;
        }
        return false;
    }

    private static final Map<Class<?>, Boolean> HAND_BLOCKS = new HashMap<>();

    /** Sandık, kapı, tezgâh... Boş elle sağ tıkı karşılayan bloklar. */
    private static boolean opensByHand(Block b) {
        if (b instanceof FenceBlock) return false; // yalnızca kurşun bağlar
        return HAND_BLOCKS.computeIfAbsent(b.getClass(), k -> {
            for (Class<?> c = k; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) if (m.getName().equals("useWithoutItem")) return true;
            }
            return false;
        });
    }

    public static boolean stopUse(LocalPlayer p, InteractionHand hand) {
        if (!active(p) || !Config.get().use) return false;
        ItemStack s = p.getItemInHand(hand);
        if (!locked(s) || p.getCooldowns().isOnCooldown(s)) return false;
        Item i = s.getItem();
        boolean costs = i instanceof ProjectileWeaponItem || i instanceof FishingRodItem || i instanceof TridentItem || i instanceof FoodOnAStickItem
                || i instanceof InstrumentItem || s.has(DataComponents.BLOCKS_ATTACKS) || s.has(DataComponents.KINETIC_WEAPON);
        // Atılmış oltayı geri çekmek serbest; yoksa misina ortada kalır
        if (!costs || i instanceof FishingRodItem && p.fishing != null) return false;
        blocked(p, s, null);
        return true;
    }

    public static boolean stopInteract(LocalPlayer p, Entity e, InteractionHand hand) {
        if (!active(p) || !Config.get().use) return false;
        ItemStack s = p.getItemInHand(hand);
        Item i = s.getItem();
        boolean costs = i instanceof ShearsItem && !(e instanceof AbstractVillager) || i instanceof FlintAndSteelItem && e instanceof Creeper
                || i instanceof BrushItem && e instanceof Armadillo;
        if (!costs || !locked(s)) return false;
        blocked(p, s, null);
        return true;
    }

    // --- Araya girme ---

    private static long lastTry, lastAlert;
    private static Item lastItem;

    /** Tuş basılı tutulurken her tik çağrılır; uyarı yalnızca yeni denemede ya da birkaç saniyede bir çıkar. */
    private static void blocked(LocalPlayer p, ItemStack s, BlockState mining) {
        long now = System.nanoTime();
        boolean fresh = now - lastTry > 400_000_000L || lastItem != s.getItem();
        boolean again = now - lastAlert > 3_000_000_000L;
        lastTry = now;
        if (!fresh && !again) return;
        lastItem = s.getItem();
        lastAlert = now;
        Config c = Config.get();
        if (fresh) c.saves++;
        ItemStack locked = s.copy();
        if (c.swap) {
            int slot = spare(p, s, mining);
            if (slot >= 0) {
                p.getInventory().setSelectedSlot(slot);
                Alerts.swapped(locked, p.getInventory().getItem(slot));
                return;
            }
        }
        Alerts.blocked(locked);
    }

    /** Hotbar'da aynı işi görecek, sınırına inmemiş bir yedek arar. */
    private static int spare(LocalPlayer p, ItemStack old, BlockState mining) {
        Inventory inv = p.getInventory();
        for (int pass = 0; pass < 2; pass++) { // önce birebir aynısı
            for (int i = 0; i < Inventory.getSelectionSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (i == inv.getSelectedSlot() || !s.isDamageableItem() || state(s) == State.LOCKED) continue;
                if (pass == 0 ? s.getItem() != old.getItem() : !sameKind(s, old)) continue;
                if (mining != null && old.isCorrectToolForDrops(mining) && !s.isCorrectToolForDrops(mining)) continue;
                return i;
            }
        }
        return -1;
    }

    private static boolean sameKind(ItemStack a, ItemStack b) {
        for (TagKey<Item> t : java.util.List.of(ItemTags.PICKAXES, ItemTags.AXES, ItemTags.SHOVELS, ItemTags.HOES, ItemTags.SWORDS, ItemTags.SPEARS)) {
            if (a.is(t) && b.is(t)) return true;
        }
        return false;
    }

    // --- Dayanıklılık düşüşünü izleme ---

    private static final EquipmentSlot[] WATCHED = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final ItemStack[] LAST = new ItemStack[WATCHED.length];
    private static final State[] LAST_STATE = new State[WATCHED.length];
    private static LocalPlayer watchedPlayer;
    private static int savedCount = -1, saveDelay;

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p != watchedPlayer) {
            watchedPlayer = p;
            java.util.Arrays.fill(LAST, null);
        }
        Config c = Config.get();
        // Sayaç değişince dosyayı her seferinde değil, durulunca yaz
        if (savedCount < 0) savedCount = c.saves;
        if (c.saves != savedCount) {
            savedCount = c.saves;
            saveDelay = 100;
        } else if (saveDelay > 0 && --saveDelay == 0) c.save();
        if (p == null) return;

        // Havadaki kalkan ve fırça tuş basılı kaldıkça harcanır; sınırda indir
        ItemStack using = p.getUseItem();
        if (p.isUsingItem() && c.use && active(p) && locked(using) && (using.has(DataComponents.BLOCKS_ATTACKS) || using.getItem() instanceof BrushItem)) {
            mc.gameMode.releaseUsingItem(p);
            blocked(p, using, null);
        }

        for (int i = 0; i < WATCHED.length; i++) {
            ItemStack now = p.getItemBySlot(WATCHED[i]), old = LAST[i];
            State state = state(now), before = LAST_STATE[i];
            // Yalnızca aynı eşya yıpranırsa haber ver; elini değiştirmek uyarı sebebi değil
            boolean worn = old != null && !now.isEmpty() && ItemStack.isSameItem(old, now) && now.getDamageValue() > old.getDamageValue()
                    && now.getDamageValue() - old.getDamageValue() <= 40;
            if (c.enabled && worn && before != null && state.ordinal() > before.ordinal() && before != State.NONE && !p.hasInfiniteMaterials()) {
                boolean isArmor = i >= 2;
                if (!isArmor || c.armor) Alerts.worn(now.copy(), state, isArmor);
            }
            if (old == null || old.getDamageValue() != now.getDamageValue() || !ItemStack.isSameItem(old, now)) LAST[i] = now.copy();
            LAST_STATE[i] = state;
        }
    }
}
