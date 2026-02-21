package com.blackflash.ui;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.universe.PlayerRef;

public class NativeHudBackend implements HudBackend {
    @Override
    public void show(Player player, PlayerRef playerRef, String key, CustomUIHud hud) {
        if (player == null) {
            return;
        }
        player.getHudManager().setCustomHud(playerRef, hud);
    }

    @Override
    public void hide(Player player, PlayerRef playerRef, String key) {
        if (player == null) {
            return;
        }
        player.getHudManager().setCustomHud(playerRef, null);
    }
}
