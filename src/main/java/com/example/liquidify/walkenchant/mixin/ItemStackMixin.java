package com.example.liquidify.walkenchant.mixin;

import com.example.liquidify.walkenchant.WalkEnchant;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    private static final float BASE_TOOL_SPEED = 7.0F;

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void walkEnchant$destroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        ItemStack self = (ItemStack)(Object)this;
        if (!WalkEnchant.isWalkEnchanted(self)) return;

        boolean pick = state.is(BlockTags.MINEABLE_WITH_PICKAXE);
        boolean axe = state.is(BlockTags.MINEABLE_WITH_AXE);
        boolean shovel = state.is(BlockTags.MINEABLE_WITH_SHOVEL);
        if (!pick && !axe && !shovel) return;

        cir.setReturnValue(BASE_TOOL_SPEED);
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void walkEnchant$isCorrectTool(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack)(Object)this;
        if (!WalkEnchant.isWalkEnchanted(self)) return;

        boolean pick = state.is(BlockTags.MINEABLE_WITH_PICKAXE);
        boolean axe = state.is(BlockTags.MINEABLE_WITH_AXE);
        boolean shovel = state.is(BlockTags.MINEABLE_WITH_SHOVEL);
        if (pick || axe || shovel) cir.setReturnValue(true);
    }
}