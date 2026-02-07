package com.example.liquidify.walkenchant;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;

import java.util.*;

public class WalkEnchant implements ModInitializer {

    public static final Component LORE_MARK =
            Component.literal("Walk Enchanted")
                    .withStyle(Style.EMPTY.withBold(true).withColor(0x0000FF));

    private final Map<UUID, BlockPos> lastPos = new HashMap<>();
    private final Map<UUID, Integer> lastEnchantTick = new HashMap<>();
    private final Map<BlockPos, ItemStack> stored = new HashMap<>();
    private final Map<UUID, Boolean> riptideCharging = new HashMap<>();
    private final Map<UUID, Integer> riptideChargeStart = new HashMap<>();
    private final Map<UUID, Integer> enchantCount = new HashMap<>();

    private static final int[] MILESTONES = {
            10, 25, 50, 100, 250, 500, 1000, 2000, 10000
    };

    private EquipmentSlot slotForEnchantment(Holder<Enchantment> ench) {
        if (ench.is(Enchantments.SOUL_SPEED)) return EquipmentSlot.FEET;
        if (ench.is(Enchantments.DEPTH_STRIDER)) return EquipmentSlot.FEET;
        if (ench.is(Enchantments.FROST_WALKER)) return EquipmentSlot.FEET;
        if (ench.is(Enchantments.SWIFT_SNEAK)) return EquipmentSlot.LEGS;
        if (ench.is(Enchantments.RESPIRATION)) return EquipmentSlot.HEAD;
        if (ench.is(Enchantments.AQUA_AFFINITY)) return EquipmentSlot.HEAD;
        if (ench.is(Enchantments.PROTECTION)) return EquipmentSlot.CHEST;
        if (ench.is(Enchantments.FIRE_PROTECTION)) return EquipmentSlot.CHEST;
        if (ench.is(Enchantments.BLAST_PROTECTION)) return EquipmentSlot.CHEST;
        if (ench.is(Enchantments.PROJECTILE_PROTECTION)) return EquipmentSlot.CHEST;
        return null;
    }

    private boolean isBlacklisted(Holder<Enchantment> ench) {
        return ench.is(Enchantments.BINDING_CURSE) || ench.is(Enchantments.VANISHING_CURSE);
    }

    private Holder<Enchantment> firstValidEnchantment(ItemStack stack) {
        for (Holder<Enchantment> ench : stack.getEnchantments().keySet()) {
            if (!isBlacklisted(ench)) return ench;
        }
        return null;
    }

    private void checkMilestones(ServerPlayer player, int count) {
        for (int m : MILESTONES) {
            if (count == m) {
                player.sendSystemMessage(
                        Component.literal("You enchanted " + m + " times!")
                                .withStyle(Style.EMPTY.withBold(true).withColor(0xAA00FF))
                );
                playMilestoneEffects(player);
                if (m == 10000) {
                    ItemStack egg = new ItemStack(Items.DRAGON_EGG);
                    egg.set(DataComponents.CUSTOM_NAME,
                            Component.literal("The Egg of Enchanting")
                                    .withStyle(Style.EMPTY.withBold(true).withColor(0xAA00FF)));
                    player.getInventory().add(egg);
                }
                break;
            }
        }
    }

    private void playMilestoneEffects(ServerPlayer player) {
        ServerLevel world = (ServerLevel) player.level();
        double radius = 2.5;
        for (int i = 0; i < 40; i++) {
            double angle = (Math.PI * 2 * i) / 40.0;
            double x = player.getX() + Math.cos(angle) * radius;
            double z = player.getZ() + Math.sin(angle) * radius;
            double y = player.getY() + 0.1;

            world.sendParticles(
                    net.minecraft.core.particles.ParticleTypes.ENCHANT,
                    x, y, z,
                    5,
                    0.05, 0.05, 0.05,
                    0.1
            );
        }

        for (int i = 0; i < 3; i++) {
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            FireworkRocketEntity entity = new FireworkRocketEntity(
                    world,
                    player.getX(),
                    player.getY() + 1,
                    player.getZ(),
                    rocket
            );
            world.addFreshEntity(entity);
        }
    }
    @Override
    public void onInitialize() {

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {

                UUID id = player.getUUID();
                double x = player.getX();
                double z = player.getZ();

                int ix = Mth.floor(x);
                int iz = Mth.floor(z);

                BlockPos current = new BlockPos(ix, 0, iz);
                BlockPos last = lastPos.get(id);

                if (last == null) {
                    lastPos.put(id, current);
                } else {
                    if (!current.equals(last)) {
                        double dx = x - last.getX();
                        double dz = z - last.getZ();
                        double dist = Math.sqrt(dx * dx + dz * dz);

                        if (dist >= 1.0D) {
                            boolean fast = dist > 0.25D;
                            BlockPos ground = player.blockPosition().below();

                            if (fast || !player.level().getBlockState(ground).isAir()) {

                                int now = server.getTickCount();
                                int lastTick = lastEnchantTick.getOrDefault(id, 0);

                                if (now - lastTick >= 5) {
                                    lastEnchantTick.put(id, now);
                                    lastPos.put(id, current);
                                    apply(player);
                                }
                            }
                        }
                    }
                }

                boolean charging = riptideCharging.getOrDefault(id, false);
                if (charging) {
                    if (!player.isUsingItem()) {
                        int start = riptideChargeStart.getOrDefault(id, -1);
                        if (start != -1) {
                            int now = server.getTickCount();
                            int heldTicks = now - start;
                            int chargeTicks = 10;

                            if (heldTicks >= chargeTicks) {
                                triggerRiptide(player);
                            }
                        }
                        riptideCharging.remove(id);
                        riptideChargeStart.remove(id);
                    }
                }
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide()) return InteractionResult.PASS;

            ItemStack stack = player.getItemInHand(hand);
            if (!stack.isEmpty() && isWalkEnchanted(stack)) {
                BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
                stored.put(pos, stack.copyWithCount(1));
            }

            return InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (stored.containsKey(pos)) {
                ItemStack drop = stored.remove(pos);
                markWalkEnchanted(drop);

                ((ServerLevel) world).destroyBlock(pos, false);
                state.getBlock().popResource(world, pos, drop);

                return false;
            }
            return true;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide()) return InteractionResult.PASS;

            ItemStack stack = player.getItemInHand(hand);
            if (stack.isEmpty() || !isWalkEnchanted(stack)) return InteractionResult.PASS;

            if (!(world instanceof ServerLevel serverLevel)) return InteractionResult.PASS;

            Holder<Enchantment> first = firstValidEnchantment(stack);
            if (first != null) {
                EquipmentSlot slot = slotForEnchantment(first);
                if (slot != null) {
                    ItemStack equipped = player.getItemBySlot(slot);
                    if (equipped.isEmpty()) {
                        player.setItemSlot(slot, stack.copy());
                        stack.shrink(1);

                        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.ARMOR_EQUIP_NETHERITE, SoundSource.PLAYERS, 1.0f, 1.0f);

                        return InteractionResult.SUCCESS;
                    }
                }
            }

            int riptide = getRiptideLevel(serverLevel, stack);
            if (riptide > 0 && player.isInWaterOrRain()) {

                UUID id = player.getUUID();
                player.startUsingItem(hand);

                riptideCharging.put(id, true);
                riptideChargeStart.put(id, serverLevel.getServer().getTickCount());

                return InteractionResult.SUCCESS;
            }

            return InteractionResult.PASS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(
                    Commands.literal("enchant_times")
                            .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                    .executes(ctx -> {
                                        ServerPlayer player = ctx.getSource().getPlayer();
                                        int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                        enchantItemMultipleTimes(player, amount);
                                        return 1;
                                    })
                            )
            );
        });
    }

    private void triggerRiptide(ServerPlayer player) {
        ServerLevel world = (ServerLevel) player.level();
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty() || !isWalkEnchanted(stack)) return;

        int riptide = getRiptideLevel(world, stack);
        if (riptide <= 0 || !player.isInWaterOrRain()) return;

        ((SpinAttackAccess)player).walkEnchant$startSpinAttack(20, 1.0F + riptide, stack);

        Vec3 look = player.getLookAngle();
        float f = 3.0F + riptide;
        player.push(look.x * f, look.y * f, look.z * f);
        player.hurtMarked = true;

        world.playSound(
                null,
                player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_RIPTIDE_1,
                SoundSource.PLAYERS,
                1.0F,
                1.0F
        );
    }

    private void apply(ServerPlayer player) {
        var reg = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

        int size = player.getInventory().getContainerSize();

        UUID id = player.getUUID();
        int count = enchantCount.getOrDefault(id, 0);

        for (int i = 0; i < size; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty() || stack.getItem() == Items.AIR) continue;

            List<Holder.Reference<Enchantment>> pool = new ArrayList<>();
            for (Holder.Reference<Enchantment> ench : reg.listElements().toList()) {
                if (ench.is(Enchantments.BINDING_CURSE)) continue;
                if (ench.is(Enchantments.VANISHING_CURSE)) continue;
                pool.add(ench);
            }

            if (pool.isEmpty()) continue;

            Collections.shuffle(pool);

            Holder.Reference<Enchantment> ench = pool.get(0);
            int current = EnchantmentHelper.getItemEnchantmentLevel(ench, stack);
            int next = current + 1;

            stack.enchant(ench, next);
            markWalkEnchanted(stack);

            player.getInventory().setItem(i, stack);

            count++;
        }

        enchantCount.put(id, count);
        checkMilestones(player, count);
    }

    private void enchantItemMultipleTimes(ServerPlayer player, int amount) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) return;

        var reg = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

        UUID id = player.getUUID();
        int count = enchantCount.getOrDefault(id, 0);

        for (int i = 0; i < amount; i++) {
            List<Holder.Reference<Enchantment>> pool = new ArrayList<>();
            for (Holder.Reference<Enchantment> ench : reg.listElements().toList()) {
                if (ench.is(Enchantments.BINDING_CURSE)) continue;
                if (ench.is(Enchantments.VANISHING_CURSE)) continue;
                pool.add(ench);
            }

            if (pool.isEmpty()) break;

            Collections.shuffle(pool);

            Holder.Reference<Enchantment> ench = pool.get(0);
            int current = EnchantmentHelper.getItemEnchantmentLevel(ench, stack);
            int next = current + 1;

            stack.enchant(ench, next);
            markWalkEnchanted(stack);

            count++;
        }

        enchantCount.put(id, count);
        checkMilestones(player, count);
    }

    private void markWalkEnchanted(ItemStack stack) {
        ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        if (!lore.lines().contains(LORE_MARK)) {
            ItemLore newLore = lore.withLineAdded(LORE_MARK);
            stack.set(DataComponents.LORE, newLore);
        }
    }

    public static boolean isWalkEnchanted(ItemStack stack) {
        ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        return lore.lines().contains(LORE_MARK);
    }

    public static int getRiptideLevel(ServerLevel world, ItemStack stack) {
        var reg = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder.Reference<Enchantment> rip = reg.getOrThrow(Enchantments.RIPTIDE);
        return EnchantmentHelper.getItemEnchantmentLevel(rip, stack);
    }
}
