package com.blackflash.ui;

import com.blackflash.config.BlackFlashConfig;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class BlackFlashHudManager {
    private static final String HUD_KEY = "BlackFlashToast";

    private final BlackFlashConfig config;
    private final HudBackend backend;
    private final ScheduledExecutorService scheduler;
    private final ConcurrentMap<UUID, ScheduledFuture<?>> hideTasks = new ConcurrentHashMap<>();

    public BlackFlashHudManager(BlackFlashConfig config) {
        this.config = Objects.requireNonNull(config);
        this.backend = detectBackend();
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
    }

    public boolean isAvailable() {
        return backend != null;
    }

    public void show(Player player, PlayerRef playerRef, String message) {
        if (backend == null || player == null || playerRef == null) {
            return;
        }

        BlackFlashNotificationHud hud = new BlackFlashNotificationHud(
                playerRef,
                message,
                config.hudUiPath,
                config.hudIconPath
        );

        runOnWorld(player, () -> backend.show(player, playerRef, HUD_KEY, hud));
        scheduleHide(player, playerRef);
    }

    public void shutdown() {
        scheduler.shutdownNow();
        hideTasks.clear();
    }

    private void scheduleHide(Player player, PlayerRef playerRef) {
        long delaySeconds = Math.max(1L, config.hudDurationSeconds);
        UUID playerId = playerRef.getUuid();

        if (playerId != null) {
            ScheduledFuture<?> previous = hideTasks.remove(playerId);
            if (previous != null) {
                previous.cancel(false);
            }
        }

        AtomicReference<ScheduledFuture<?>> ref = new AtomicReference<>();
        ScheduledFuture<?> future = scheduler.schedule(() -> {
            runOnWorld(player, () -> backend.hide(player, playerRef, HUD_KEY));
            if (playerId != null) {
                hideTasks.remove(playerId, ref.get());
            }
        }, delaySeconds, TimeUnit.SECONDS);
        ref.set(future);
        if (playerId != null) {
            hideTasks.put(playerId, future);
        }
    }

    private void runOnWorld(Player player, Runnable action) {
        if (player == null || action == null) {
            return;
        }
        World world = player.getWorld();
        if (world != null) {
            world.execute(action);
        } else {
            action.run();
        }
    }

    private static HudBackend detectBackend() {
        try {
            Class.forName("com.buuz135.mhud.MultipleHUD");
            return new MultipleHudBackend();
        } catch (Throwable ignored) {
            return new NativeHudBackend();
        }
    }
}
