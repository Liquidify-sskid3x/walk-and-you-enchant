package com.example.liquidify.walkenchant.mixin;

import com.example.liquidify.walkenchant.SpinAttackAccess;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySpinInvoker implements SpinAttackAccess {

    @Shadow private int autoSpinAttackTicks;
    @Shadow private float autoSpinAttackDmg;
    @Shadow private ItemStack autoSpinAttackItemStack;
    @Shadow protected abstract void setLivingEntityFlag(int flag, boolean value);

    @Override
    public void walkEnchant$startSpinAttack(int ticks, float dmg, ItemStack stack) {
        this.autoSpinAttackTicks = ticks;
        this.autoSpinAttackDmg = dmg;
        this.autoSpinAttackItemStack = stack;
        this.setLivingEntityFlag(4, true);
    }
}