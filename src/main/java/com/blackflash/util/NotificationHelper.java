package com.blackflash.util;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.util.NotificationUtil;
import com.hypixel.hytale.protocol.ItemWithAllMetadata;
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle;

public final class NotificationHelper {
    private NotificationHelper() {
    }

    public static void sendNotification(PlayerRef playerRef, String message, NotificationStyle style, String iconItemId) {
        if (playerRef == null || message == null || style == null) {
            return;
        }

        PacketHandler handler = playerRef.getPacketHandler();
        if (handler == null) {
            return;
        }

        Message msg = Message.raw(message);

        if (iconItemId != null && !iconItemId.isBlank()) {
            ItemWithAllMetadata icon = new ItemStack(iconItemId, 1).toPacket();
            Message subtitle = Message.raw("");
            if (!sendNotificationWithIcon(handler, msg, subtitle, icon, style)) {
                NotificationUtil.sendNotification(handler, msg, style);
            }
            return;
        }

        NotificationUtil.sendNotification(handler, msg, style);
    }

    private static boolean sendNotificationWithIcon(
            PacketHandler handler,
            Message message,
            Message subtitle,
            ItemWithAllMetadata icon,
            NotificationStyle style
    ) {
        try {
            NotificationUtil.sendNotification(handler, message, subtitle, icon, style);
            return true;
        } catch (Throwable ignored) {
        }

        try {
            NotificationUtil.sendNotification(handler, message, subtitle, null, icon, style);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
