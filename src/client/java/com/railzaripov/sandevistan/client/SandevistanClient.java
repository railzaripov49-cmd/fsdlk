package com.railzaripov.sandevistan.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

public class SandevistanClient implements ClientModInitializer {
    private static KeyBinding activateKey;
    private static double energy = 100.0;
    private static int activeTicks = 0;
    private static int visualTicks = 0;
    private static final int MAX_ACTIVE_TICKS = 300; // 15 seconds
    private static final double DRAIN_PER_TICK = 100.0 / MAX_ACTIVE_TICKS;
    private static final double REGEN_PER_TICK = 100.0 / 400.0;
    private static Vec3d lastPosition = Vec3d.ZERO;
    private static float lastYaw;
    private static final DustParticleEffect GHOST =
        new DustParticleEffect(new Vector3f(0.02f, 0.78f, 1.0f), 1.75f);
    private static final DustParticleEffect GHOST_BRIGHT =
        new DustParticleEffect(new Vector3f(0.38f, 0.94f, 1.0f), 1.15f);
    private static final DustParticleEffect BLUE =
        new DustParticleEffect(new Vector3f(0.08f, 0.25f, 1.0f), 1.25f);

    @Override
    public void onInitializeClient() {
        activateKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.sandevistan.activate", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V,
            "category.sandevistan"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) {
                activeTicks = 0;
                energy = 100.0;
                lastPosition = Vec3d.ZERO;
                return;
            }

            while (activateKey.wasPressed()) {
                if (activeTicks > 0) {
                    activeTicks = 0;
                    client.player.networkHandler.sendChatCommand("sandevistan");
                    client.player.sendMessage(Text.literal("§bSANDEVISTAN §7OFF"), true);
                } else if (energy >= 15.0) {
                    activeTicks = (int) Math.min(MAX_ACTIVE_TICKS,
                        Math.floor(energy / DRAIN_PER_TICK));
                    client.player.networkHandler.sendChatCommand("sandevistan");
                } else {
                    client.player.sendMessage(Text.literal("§bСандевистан: недостаточно заряда"), true);
                }
            }

            if (activeTicks > 0) {
                activeTicks--;
                energy = Math.max(0.0, energy - DRAIN_PER_TICK);
                if (energy <= 0.0) activeTicks = 0;
                else renderAnimeAfterimages(client);
            } else {
                energy = Math.min(100.0, energy + REGEN_PER_TICK);
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) ->
            renderHud(MinecraftClient.getInstance(), drawContext));
    }

    /*
     * Anime-style speed afterimages: each time the player moves, a short-lived
     * humanoid silhouette is stamped at the previous position. These are made
     * from dense cyan particle points rather than a flat line behind the player.
     */
    private static void renderAnimeAfterimages(MinecraftClient client) {
        ClientWorld world = client.world;
        Vec3d feet = client.player.getPos();
        float yaw = client.player.getYaw();
        Vec3d movement = feet.subtract(lastPosition);

        if (lastPosition != Vec3d.ZERO && movement.horizontalLengthSquared() > 0.0016
                && visualTicks % 2 == 0) {
            spawnHumanoidAfterimage(world, lastPosition, lastYaw);
        }

        // Stamp a faint silhouette even during slow movement, so it reads as a speed aura.
        if (visualTicks % 5 == 0 && movement.horizontalLengthSquared() > 0.0004) {
            spawnHumanoidAfterimage(world, feet, yaw);
        }

        double speed = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
        double angle = visualTicks * 0.28;
        for (int i = 0; i < 8; i++) {
            double a = angle + i * Math.PI / 4.0;
            double radius = 0.78 + Math.sin(angle + i) * 0.12;
            world.addParticle(ParticleTypes.ELECTRIC_SPARK,
                feet.x + Math.cos(a) * radius, feet.y + 0.75 + Math.sin(angle * 1.4 + i) * 0.35,
                feet.z + Math.sin(a) * radius,
                -Math.cos(a) * 0.035, 0.012, -Math.sin(a) * 0.035);
        }

        // Two curved cyan energy ribbons orbit the body.
        for (int side = 0; side < 2; side++) {
            double a = angle + side * Math.PI;
            double radius = 0.58;
            world.addParticle(GHOST_BRIGHT,
                feet.x + Math.cos(a) * radius, feet.y + 0.35 + (visualTicks % 12) * 0.10,
                feet.z + Math.sin(a) * radius,
                -Math.sin(a) * 0.025, 0.025, Math.cos(a) * 0.025);
        }

        if (visualTicks % 2 == 0 && speed > 0.025) {
            Vec3d back = new Vec3d(-movement.x, 0, -movement.z).normalize();
            for (int i = 0; i < 4; i++) {
                double offset = 0.5 + i * 0.32;
                world.addParticle(BLUE,
                    feet.x + back.x * offset + (Math.random() - 0.5) * 0.3,
                    feet.y + 0.25 + Math.random() * 1.25,
                    feet.z + back.z * offset + (Math.random() - 0.5) * 0.3,
                    back.x * 0.05, 0.01, back.z * 0.05);
            }
        }

        lastPosition = feet;
        lastYaw = yaw;
        visualTicks++;
    }

    private static void spawnHumanoidAfterimage(ClientWorld world, Vec3d feet, float yaw) {
        // Local right/forward axes rotated to match the player's facing direction.
        double radians = Math.toRadians(yaw);
        double rx = Math.cos(radians);
        double rz = Math.sin(radians);

        // Head, neck, shoulders, torso, arms, hips and separated legs.
        // Each point is duplicated with a tiny offset to create a filled ghost contour.
        double[][] points = {
            {0,1.66,0}, {0,1.78,0}, {0,1.52,0},
            {-0.20,1.43,0}, {0.20,1.43,0},
            {-0.14,1.22,0}, {0.14,1.22,0},
            {-0.12,1.02,0}, {0.12,1.02,0},
            {-0.29,1.30,0}, {-0.36,1.12,0}, {-0.42,0.94,0},
            {0.29,1.30,0}, {0.36,1.12,0}, {0.42,0.94,0},
            {-0.10,0.83,0}, {0.10,0.83,0},
            {-0.11,0.58,0}, {-0.13,0.34,0}, {-0.15,0.08,0},
            {0.11,0.58,0}, {0.13,0.34,0}, {0.15,0.08,0}
        };
        for (int i = 0; i < points.length; i++) {
            double lateral = points[i][0];
            double y = points[i][1];
            double x = feet.x + rx * lateral;
            double z = feet.z + rz * lateral;
            DustParticleEffect effect = (i % 3 == 0) ? GHOST_BRIGHT : GHOST;
            world.addParticle(effect, x, feet.y + y, z, 0.0, 0.006, 0.0);
            if (i < 3 || i == 4 || i == 8) {
                world.addParticle(ParticleTypes.END_ROD, x, feet.y + y, z, 0.0, 0.008, 0.0);
            }
        }
        // Thin aura around the silhouette, like an anime speed echo.
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2.0 / 10.0;
            world.addParticle(ParticleTypes.ELECTRIC_SPARK,
                feet.x + Math.cos(a) * 0.48, feet.y + 0.85 + Math.sin(a) * 0.75,
                feet.z + Math.sin(a) * 0.48,
                0.0, 0.012, 0.0);
        }
    }

    private static void renderHud(MinecraftClient client, DrawContext context) {
        if (client.player == null || client.options.hudHidden) return;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int x = width - 146;
        int y = height - 42;
        int fill = (int) Math.round(energy * 1.24);

        if (activeTicks > 0) {
            int pulse = (int) (Math.sin(visualTicks * 0.22) * 5.0 + 15.0);
            context.fill(0, 0, width, height, (pulse << 24) | 0x0000BFFF);
            for (int line = 0; line < height; line += 5)
                context.fill(0, line, width, line + 1, 0x1200DFFF);
            context.fill(0, 0, width, 2, 0xAA20E9FF);
            context.fill(0, height - 2, width, height, 0xAA20E9FF);
        }

        context.fill(x - 8, y - 8, width - 8, height - 8, 0xB9001018);
        context.drawTextWithShadow(client.textRenderer, "SANDEVISTAN", x, y - 3, 0xFF55E9FF);
        context.fill(x, y + 12, x + 124, y + 20, 0xFF263640);
        if (fill > 0) context.fill(x, y + 12, x + fill, y + 20,
            energy > 20 ? 0xFF35DDF5 : 0xFFFFB347);
        String status = activeTicks > 0 ? "ACTIVE" : "CHARGING";
        context.drawTextWithShadow(client.textRenderer,
            String.format(java.util.Locale.ROOT, "%s  %d%%", status, Math.round(energy)),
            x, y + 23, 0xFFE6F9FF);
    }
}
