package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import java.util.Random;

public class SwordPvPerAssistClient implements ClientModInitializer {
    private static final double MAX_REACH = 4.2;
    private static final double MAX_HEIGHT_ABOVE = 2.5;
    private static final float MAX_YAW_STEP = 6.5f;
    private static final float MAX_PITCH_STEP = 4.5f;
    private static final float DEAD_ZONE = 1.5f;
    private static KeyMapping toggleKey;
    private static boolean enabled = false;
    private static LivingEntity target = null;
    private static int holdTicks = 0;
    private static final Random random = new Random();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.swordpvper_assist.toggle",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                KeyMapping.Category.MISC
        ));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (enabled && world.isClientSide() && entity instanceof LivingEntity living && living.isAlive()) {
                target = living;
            }
            return InteractionResult.PASS;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            enabled = false;
            target = null;
            holdTicks = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) return;

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            if (!enabled) {
                target = null;
                holdTicks = 0;
            }
            client.player.displayClientMessage(
                    Component.literal("SwordPvPer Assist Mod: " + (enabled ? "ON" : "OFF")),
                    true
            );
        }
        if (!enabled) return;

        if (client.options.keyAttack.isDown() && client.screen == null) {
            holdTicks++;
            if (holdTicks >= 100 && target == null) {
                target = findNearestTarget(client);
            }
        } else {
            holdTicks = 0;
        }

        if (target == null || !isValidTarget(client, target)) {
            target = null;
            return;
        }
        smoothAimAtTarget(client, target);
    }

    private LivingEntity findNearestTarget(Minecraft client) {
        LivingEntity best = null;
        double bestDist = MAX_REACH;
        for (var entity : client.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living && living != client.player && isValidTarget(client, living)) {
                double d = client.player.distanceTo(living);
                if (d < bestDist) {
                    bestDist = d;
                    best = living;
                }
            }
        }
        return best;
    }

    private boolean isValidTarget(Minecraft client, LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved()) return false;
        if (client.player.distanceTo(entity) > MAX_REACH) return false;
        if (entity.getY() - client.player.getY() > MAX_HEIGHT_ABOVE) return false;
        return client.player.hasLineOfSight(entity);
    }

    private void smoothAimAtTarget(Minecraft client, LivingEntity entity) {
        Vec3 eyePos = client.player.getEyePosition();
        Vec3 aimPoint = entity.getBoundingBox().getCenter();
        double dx = aimPoint.x - eyePos.x;
        double dy = aimPoint.y - eyePos.y;
        double dz = aimPoint.z - eyePos.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float desiredPitch = (float) (-(Math.atan2(dy, dist) * (180.0 / Math.PI)));

        float yawDiff = Mth.wrapDegrees(desiredYaw - client.player.getYRot());
        float pitchDiff = desiredPitch - client.player.getXRot();

        if (Math.abs(yawDiff) > DEAD_ZONE) {
            float jitter = (random.nextFloat() - 0.5f) * 0.6f;
            float step = Mth.clamp(yawDiff * 0.35f + jitter, -MAX_YAW_STEP, MAX_YAW_STEP);
            client.player.setYRot(client.player.getYRot() + step);
        }
        if (Math.abs(pitchDiff) > DEAD_ZONE) {
            float jitter = (random.nextFloat() - 0.5f) * 0.4f;
            float step = Mth.clamp(pitchDiff * 0.35f + jitter, -MAX_PITCH_STEP, MAX_PITCH_STEP);
            client.player.setXRot(Mth.clamp(client.player.getXRot() + step, -90.0f, 90.0f));
        }
    }
}
