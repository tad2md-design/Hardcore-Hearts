package cz.tad7js.hardcorehearts;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class HardcoreHearts implements ModInitializer {
    private static final double HEART_POINTS = 2.0;
    private static final double MIN_MAX_HEALTH = 2.0;
    private static final List<PendingApple> PENDING_APPLES = new ArrayList<>();

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) {
                return true;
            }

            MinecraftServer server = player.getServer();
            if (server == null || !server.isHardcore()) {
                return true;
            }

            EntityAttributeInstance maxHealth = player.getAttributeInstance(EntityAttributes.MAX_HEALTH);
            if (maxHealth == null) {
                return true;
            }

            // Cancel vanilla death before it can drop or clear anything.
            double nextMaxHealth = Math.max(MIN_MAX_HEALTH, maxHealth.getBaseValue() - HEART_POINTS);
            maxHealth.setBaseValue(nextMaxHealth);
            player.setHealth((float) nextMaxHealth);
            player.clearStatusEffects();

            ServerWorld destination = server.getOverworld();
            BlockPos destinationPos = destination.getSpawnPos();
            float yaw = player.getYaw();

            BlockPos bedPos = player.getSpawnPointPosition();
            if (bedPos != null) {
                ServerWorld bedWorld = server.getWorld(player.getSpawnPointDimension());
                if (bedWorld != null) {
                    destination = bedWorld;
                    destinationPos = bedPos;
                    yaw = player.getSpawnAngle();
                }
            }

            player.teleport(destination,
                    destinationPos.getX() + 0.5,
                    destinationPos.getY() + 1.0,
                    destinationPos.getZ() + 0.5,
                    yaw,
                    0.0F);
            player.setHealth((float) nextMaxHealth);
            player.setVelocity(0.0, 0.0, 0.0);
            player.velocityModified = true;
            player.sendMessage(net.minecraft.text.Text.literal(
                    "Hardcore Hearts: ztratil jsi 1 srdicko. Zbyva " + (int) (nextMaxHealth / 2.0) + "."),
                    false);
            return false;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer
                    && stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
                PENDING_APPLES.add(new PendingApple(serverPlayer, hand, stack, stack.getCount()));
            }
            return TypedActionResult.pass(stack);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Iterator<PendingApple> iterator = PENDING_APPLES.iterator();
            while (iterator.hasNext()) {
                PendingApple pending = iterator.next();
                iterator.remove();

                ServerPlayerEntity player = pending.player();
                if (player.isRemoved() || player.getServer() != server) {
                    continue;
                }

                ItemStack current = player.getStackInHand(pending.hand());
                if (pending.originalStack().getCount() < pending.countBefore()
                        || current.getCount() < pending.countBefore()) {
                    EntityAttributeInstance maxHealth = player.getAttributeInstance(EntityAttributes.MAX_HEALTH);
                    if (maxHealth != null) {
                        double restored = Math.min(20.0, maxHealth.getBaseValue() + HEART_POINTS);
                        maxHealth.setBaseValue(restored);
                        player.setHealth((float) Math.min(restored, player.getHealth() + HEART_POINTS));
                        player.sendMessage(net.minecraft.text.Text.literal(
                                "Hardcore Hearts: enchanted golden apple ti vratilo 1 srdicko."),
                                true);
                    }
                }
            }
        });
    }

    private record PendingApple(ServerPlayerEntity player,
                                net.minecraft.util.Hand hand,
                                ItemStack originalStack,
                                int countBefore) { }
}
