package cz.tad7js.hardcorehearts;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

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
        ServerLivingEntityEvents.ALLOW_DEATH.register((LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, float amount) -> {
            if (!(entity instanceof ServerPlayer player)) return true;

            MinecraftServer server = player.getServer();
            if (server == null || !server.isHardcore()) return true;

            AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
            if (maxHealth == null) return true;

            // Cancel vanilla death. This keeps the same player entity and all inventory/ender chest data.
            double nextMaxHealth = Math.max(MIN_MAX_HEALTH, maxHealth.getBaseValue() - HEART_POINTS);
            maxHealth.setBaseValue(nextMaxHealth);

            ServerLevel destination = server.overworld();
            BlockPos destinationPos = destination.getSharedSpawnPos();
            float yaw = player.getYRot();

            // Prefer the player's saved bed/respawn-anchor location.
            BlockPos respawnPos = player.getRespawnPosition();
            if (respawnPos != null && player.getRespawnDimension() != null) {
                ServerLevel respawnLevel = server.getLevel(player.getRespawnDimension());
                if (respawnLevel != null) {
                    destination = respawnLevel;
                    destinationPos = respawnPos;
                    yaw = player.getRespawnAngle();
                }
            }

            player.teleportTo(destination,
                    destinationPos.getX() + 0.5,
                    destinationPos.getY() + 1.0,
                    destinationPos.getZ() + 0.5);
            player.setYRot(yaw);
            player.setXRot(0.0F);
            player.setDeltaMovement(0.0, 0.0, 0.0);
            player.setHealth((float) nextMaxHealth);
            player.sendSystemMessage(Component.literal(
                    "Hardcore Hearts: ztratil jsi 1 srdicko. Zbyva "
                            + (int) (nextMaxHealth / 2.0) + "."));
            return false;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!world.isClientSide && player instanceof ServerPlayer serverPlayer
                    && serverPlayer.getServer() != null
                    && serverPlayer.getServer().isHardcore()
                    && stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
                PENDING_APPLES.add(new PendingApple(serverPlayer, stack, stack.getCount()));
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Iterator<PendingApple> iterator = PENDING_APPLES.iterator();
            while (iterator.hasNext()) {
                PendingApple pending = iterator.next();
                ServerPlayer player = pending.player;

                if (player.isRemoved() || player.getServer() != server) {
                    iterator.remove();
                    continue;
                }

                if (pending.stack.getCount() < pending.countBefore) {
                    AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
                    if (maxHealth != null) {
                        double restoredMax = Math.min(DEFAULT_MAX_HEALTH,
                                maxHealth.getBaseValue() + HEART_POINTS);
                        maxHealth.setBaseValue(restoredMax);
                        player.setHealth((float) Math.min(restoredMax,
                                player.getHealth() + HEART_POINTS));
                        player.sendSystemMessage(Component.literal(
                                "Hardcore Hearts: enchanted golden apple ti vratilo 1 srdicko."));
                    }
                    iterator.remove();
                } else if (--pending.ticksRemaining <= 0) {
                    iterator.remove();
                }
            }
        });
    }

    private static final class PendingApple {
        private final ServerPlayer player;
        private final ItemStack stack;
        private final int countBefore;
        private int ticksRemaining = APPLE_TIMEOUT_TICKS;

        private PendingApple(ServerPlayer player, ItemStack stack, int countBefore) {
            this.player = player;
            this.stack = stack;
            this.countBefore = countBefore;
        }
    }
}
