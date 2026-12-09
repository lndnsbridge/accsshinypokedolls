package dev.accs.shinypokedolls.mixin;

import dev.accs.shinypokedolls.ShinyPokedolls;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerInteractionManager.class)
public abstract class InteractionManagerMixin {
    // Not HEAD: Fabric's full UseBlockCallback chain must run before conversion.
    // This point also handles sneaking and precedes the doll's seating interaction.
    @Inject(method = "interactBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/network/ServerPlayerEntity;getMainHandStack()Lnet/minecraft/item/ItemStack;"),
        cancellable = true)
    private void accs$convert(ServerPlayerEntity player, World world, ItemStack stack, Hand hand,
                              BlockHitResult hit, CallbackInfoReturnable<ActionResult> cir) {
        var result = ShinyPokedolls.interact(player, world, stack, hit);
        if (result != ActionResult.PASS) cir.setReturnValue(result);
    }

    // The unmodified client can follow its block packet with a separate Item.use packet.
    // Returning FAIL here prevents the Pokemon selection menu without converting from this path.
    @Inject(method = "interactItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/item/ItemStack;use(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/TypedActionResult;"),
        cancellable = true)
    private void accs$suppressFallback(ServerPlayerEntity player, World world, ItemStack stack, Hand hand,
                                       CallbackInfoReturnable<ActionResult> cir) {
        if (ShinyPokedolls.blocksAirFallback(player, stack)) cir.setReturnValue(ActionResult.FAIL);
    }
}
