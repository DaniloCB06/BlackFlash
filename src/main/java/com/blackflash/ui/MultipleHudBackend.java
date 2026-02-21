package com.blackflash.ui;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.lang.reflect.Method;

public class MultipleHudBackend implements HudBackend {
    private final Object mhudInstance;
    private final Method setCustomHudMethod;
    private final Method hideCustomHudMethod;

    public MultipleHudBackend() throws Exception {
        Class<?> clazz = Class.forName("com.buuz135.mhud.MultipleHUD");
        Method getInstance = clazz.getMethod("getInstance");
        this.mhudInstance = getInstance.invoke(null);
        this.setCustomHudMethod = clazz.getMethod(
                "setCustomHud",
                Player.class,
                PlayerRef.class,
                String.class,
                CustomUIHud.class
        );
        this.hideCustomHudMethod = clazz.getMethod(
                "hideCustomHud",
                Player.class,
                PlayerRef.class,
                String.class
        );
    }

    @Override
    public void show(Player player, PlayerRef playerRef, String key, CustomUIHud hud) {
        try {
            setCustomHudMethod.invoke(mhudInstance, player, playerRef, key, hud);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void hide(Player player, PlayerRef playerRef, String key) {
        try {
            hideCustomHudMethod.invoke(mhudInstance, player, playerRef, key);
        } catch (Exception ignored) {
        }
    }
}
