package com.blackflash.ui;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.PatchStyle;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.Objects;

public class BlackFlashNotificationHud extends CustomUIHud {
    private static final String DEFAULT_UI_PATH = "black_flash_notification.ui";

    private final String message;
    private final String uiPath;
    private final String iconTexturePath;

    public BlackFlashNotificationHud(PlayerRef playerRef, String message, String uiPath, String iconTexturePath) {
        super(playerRef);
        this.message = Objects.requireNonNullElse(message, "");
        this.uiPath = Objects.requireNonNullElse(uiPath, DEFAULT_UI_PATH);
        this.iconTexturePath = Objects.requireNonNullElse(iconTexturePath, "");
    }

    @Override
    protected void build(UICommandBuilder commands) {
        commands.append(uiPath);

        if (!iconTexturePath.isBlank()) {
            PatchStyle style = new PatchStyle();
            style.setTexturePath(Value.of(iconTexturePath));
            commands.setObject("#BlackFlashIcon.Background", style);
        }

        commands.set("#BlackFlashText.Text", message);
        commands.set("#BlackFlashTextOutlineLeft.Text", message);
        commands.set("#BlackFlashTextOutlineRight.Text", message);
        commands.set("#BlackFlashTextOutlineUp.Text", message);
        commands.set("#BlackFlashTextOutlineDown.Text", message);
    }
}
