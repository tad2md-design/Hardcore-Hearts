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
import net.minecraft.text.Text;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class HardcoreHearts implements ModInitializer {
    private static final double HEART_POINTS = 2.0;
    private static final double MIN_MAX_HEALTH = 2.0;
    private static final double DEFAULT_MAX_HEALTH = 20.0;
    private static final int APPLE_TIMEOUT_TICKS = 100;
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

            // Cancel vanilla death so inventory, armor, XP, Ender Chest and effects remain untouched.
            double nextMaxHealth = Math.max(MIN_MAX_HEALTH, maxHealth.getBaseValue() - HEART_POINTS);
            maxHealth.setBaseValue(nextMaxHealth);

            ServerWorld destination = server.getOverworld();
            BlockPos destinationPos = destination.getSpawnPos();
            float yaw = player.getYaw();

            // Use the player's saved respawn point (bed/anchor) when present.
            BlockPos respawnPos = player.getSpawnPointPosition();
            if (respawnPos != null && player.getSpawnPointDimension() != null) {
                ServerWorld respawnWorld = server.getWorld(player.getSpawnPointDimension());
                if (respawnWorld != null) {
                    destination = respawnWorld;
                    destinationPos = respawnPos;
                    yaw = player.getSpawnAngle();
                }
            }

            player.teleport(destination,
                    destinationPos.getX() + 0.5,
                    destinationPos.getY() + 1.0,
                    destinationPos.getZ() + 0.5,
                    yaw,
                    0.0F);
            player.setVelocity(0.0, 0.0, 0.0);
            player.setHealth((float) nextMaxHealth);
            player.sendMessage(Text.literal(
                    "Hardcore Hearts: ztratil jsi 1 srdicko. Zbyva "
                            + (int) (nextMaxHealth / 2.0) + "."), false);
            return false;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer
                    && serverPlayer.getServer() != null
                    && serverPlayer.getServer().isHardcore()
                    && stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
                PENDING_APPLES.add(new PendingApple(serverPlayer, stack, stack.getCount()));
            }
            return TypedActionResult.pass(stack);
        });

        // Eating takes several ticks. Keep the pending record until the stack is actually consumed.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Iterator<PendingApple> iterator = PENDING_APPLES.iterator();
            while (iterator.hasNext()) {
                PendingApple pending = iterator.next();
                ServerPlayerEntity player = pending.player;

                if (player.isRemoved() || player.getServer() != server) {
                    iterator.remove();
                    continue;
                }

                if (pending.stack.getCount() < pending.countBefore) {
                    EntityAttributeInstance maxHealth =
                            player.getAttributeInstance(EntityAttributes.MAX_HEALTH);
                    if (maxHealth != null) {
                        double restoredMax = Math.min(DEFAULT_MAX_HEALTH,
                                maxHealth.getBaseValue() + HEART_POINTS);
                        maxHealth.setBaseValue(restoredMax);
                        player.setHealth((float) Math.min(restoredMax,
                                player.getHealth() + HEART_POINTS));
                        player.sendMessage(Text.literal(
                                "Hardcore Hearts: enchanted golden apple ti vratilo 1 srdicko."), true);
                    }
                    iterator.remove();
                } else if (--pending.ticksRemaining <= 0) {
                    // The player stopped eating or switched away; do not grant a heart.
                    iterator.remove();
                }
            }
        });
    }

    private static final class PendingApple {
        private final ServerPlayerEntity player;
        private final ItemStack stack;
        private final int countBefore;
        private int ticksRemaining = APPLE_TIMEOUT_TICKS;

        private PendingApple(ServerPlayerEntity player, ItemStack stack, int countBefore) {
            this.player = player;
            this.stack = stack;
            this.countBefore = countBefore;
        }
    }
}
