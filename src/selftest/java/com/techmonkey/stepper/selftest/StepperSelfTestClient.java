package com.techmonkey.stepper.selftest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import com.techmonkey.stepper.Stepper;

/**
 * Dev-only: once in the world, moves the camera in front of the showcase, takes screenshots
 * (into run/screenshots) and closes the game.
 */
public final class StepperSelfTestClient implements ClientModInitializer {
    private int ticksInWorld;

    @Override
    public void onInitializeClient() {
        if (!StepperSelfTest.MODE.equals("client")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (client.player == null || client.level == null || client.getSingleplayerServer() == null) {
            return;
        }
        ticksInWorld++;
        var server = client.getSingleplayerServer();
        if (ticksInWorld == 20) {
            server.execute(() -> {
                var source = server.createCommandSourceStack();
                server.getCommands().performPrefixedCommand(source, "time set noon");
                server.getCommands().performPrefixedCommand(source, "weather clear");
                server.getCommands().performPrefixedCommand(source, "gamerule doDaylightCycle false");
                server.getCommands().performPrefixedCommand(source, "gamemode spectator @a");
                server.getCommands().performPrefixedCommand(source, "tp @a 0.5 202.2 -5.5 0 25");
            });
        }
        if (ticksInWorld == 200) {
            Screenshot.grab(client.gameDirectory, "stepper-front.png", client.gameRenderer.mainRenderTarget(), 1, message -> Stepper.LOGGER.info("SELFTEST screenshot: {}", message.getString()));
        }
        if (ticksInWorld == 220) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "tp @a 6.5 205 3.5 135 45"));
        }
        if (ticksInWorld == 320) {
            Screenshot.grab(client.gameDirectory, "stepper-angle.png", client.gameRenderer.mainRenderTarget(), 1, message -> Stepper.LOGGER.info("SELFTEST screenshot: {}", message.getString()));
        }
        if (ticksInWorld == 360) {
            Stepper.LOGGER.info("SELFTEST client done");
            client.stop();
        }
    }
}
