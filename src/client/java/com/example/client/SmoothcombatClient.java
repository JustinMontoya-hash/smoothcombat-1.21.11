package com.example.smoothcombat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public class SmoothCombatClient implements ClientModInitializer {
    private static final double MAX_REACH = 4.2;
    private static final double MAX_HEIGHT_ABOVE = 2.5;
    private static final float MAX_YAW_STEP = 6.5f;
    private static final float MAX_PITCH_STEP = 4.5f;
    private static final float DEAD_ZONE = 1.5f;

    private static KeyBinding toggleKey;
    private static boolean enabled = false;
    private static LivingEntity target = null;
    private static final Random random = new Random();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.smoothcombat.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "category.smoothcombat"
        ));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && entity instanceof LivingEntity living && living.isAlive()) {
                target = living;
            }
            return ActionResult.PASS;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            enabled = false;
            target = null;
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return;
        }

        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            if (!enabled) {
                target = null;
            }
            client.player.sendMessage(
                    Text.literal("SmoothCombat: " + (enabled ? "ON" : "OFF")),
                    true
            );
        }

        if (!enabled || target == null) {
            return;
        }

        if (!isValidTarget(client, target)) {
            target = null;
            return;
        }

        smoothAimAtTarget(client, target);
    }

    private boolean isValidTarget(MinecraftClient client, LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved()) {
            return false;
        }
        double dist = client.player.distanceTo(entity);
        if (dist > MAX_REACH) {
            return false;
        }
        double heightDelta = entity.getY() - client.player.getY();
        if (heightDelta > MAX_HEIGHT_ABOVE) {
            return false;
        }
        return client.player.canSee(entity);
    }

    private void smoothAimAtTarget(MinecraftClient client, LivingEntity entity) {
        Vec3d eyePos = client.player.getEyePos();
        Vec3d aimPoint = entity.getBoundingBox().getCenter();
        double dx = aimPoint.x - eyePos.x;
        double dy = aimPoint.y - eyePos.y;
        double dz = aimPoint.z - eyePos.z;
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (MathHelper.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float desiredPitch = (float) (-(MathHelper.atan2(dy, horizontalDist) * (180.0 / Math.PI)));

        float yawDiff = MathHelper.wrapDegrees(desiredYaw - client.player.getYaw());
        float pitchDiff = desiredPitch - client.player.getPitch();

        if (Math.abs(yawDiff) > DEAD_ZONE) {
            float jitterYaw = (random.nextFloat() - 0.5f) * 0.6f;
            float stepYaw = MathHelper.clamp(yawDiff * 0.35f + jitterYaw, -MAX_YAW_STEP, MAX_YAW_STEP);
            client.player.setYaw(client.player.getYaw() + stepYaw);
        }

        if (Math.abs(pitchDiff) > DEAD_ZONE) {
            float jitterPitch = (random.nextFloat() - 0.5f) * 0.4f;
            float stepPitch = MathHelper.clamp(pitchDiff * 0.35f + jitterPitch, -MAX_PITCH_STEP, MAX_PITCH_STEP);
            client.player.setPitch(MathHelper.clamp(client.player.getPitch() + stepPitch, -90.0f, 90.0f));
        }
    }
}
