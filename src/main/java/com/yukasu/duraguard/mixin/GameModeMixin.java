package com.yukasu.duraguard.mixin;

import com.yukasu.duraguard.Guard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Son kapı: hareket hangi yoldan gelirse gelsin sunucuya paket gitmeden durdurulur. */
@Mixin(MultiPlayerGameMode.class)
public class GameModeMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = {"startDestroyBlock", "continueDestroyBlock"}, at = @At("HEAD"), cancellable = true)
    private void duraguard$mine(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (Guard.stopMine(minecraft.player, pos)) {
            ((MultiPlayerGameMode) (Object) this).stopDestroyBlock();
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void duraguard$attack(Player player, Entity entity, CallbackInfo ci) {
        if (Guard.stopAttack(minecraft.player, entity)) ci.cancel();
    }

    @Inject(method = "piercingAttack", at = @At("HEAD"), cancellable = true)
    private void duraguard$pierce(SwingAnimation swing, PiercingWeapon weapon, CallbackInfo ci) {
        if (Guard.stopPierce(minecraft.player)) ci.cancel();
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void duraguard$useOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (Guard.stopUseOn(player, hand, hit)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void duraguard$use(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (Guard.stopUse(minecraft.player, hand)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void duraguard$interact(Player player, Entity entity, EntityHitResult hit, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (Guard.stopInteract(minecraft.player, entity, hand)) cir.setReturnValue(InteractionResult.FAIL);
    }
}
