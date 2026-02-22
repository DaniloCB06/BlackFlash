package com.blackflash.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public class BlackFlashConfig {
    public double chancePercent = 0.05;
    public double damageMultiplier = 100.0;
    public double streakMultiplier = 1.0;
    public String streakChatMessage = "{player} is on a Black Flash streak of: {streak}x";
    public boolean enableNotification = true;
    public String notificationMessage = "Black Flash! x{multiplier}";
    public String notificationStyle = "Danger";
    public String notificationIcon = "";
    public boolean enableSound = true;
    public String soundEventId = "black_flash";
    public double soundVolume = 0.75;
    public double healHealthPercent = 25.0;
    public double healStaminaPercent = 25.0;
    public double redParticlePercent = 50.0;
    public double blackParticlePercent = 50.0;
    public double hitSplatDurationSeconds = 0.5;
    public boolean useCustomHud = true;
    public int hudDurationSeconds = 3;
    public String hudUiPath = "black_flash_notification.ui";
    public String hudIconPath = "icons/black_flash_icon.png";

    public static BlackFlashConfig load(File file) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        BlackFlashConfig config = null;

        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                config = gson.fromJson(reader, BlackFlashConfig.class);
            } catch (Exception e) {
                System.out.println("[BlackFlash] Failed to read config, using defaults: " + e.getMessage());
            }
        }

        if (config == null) {
            config = new BlackFlashConfig();
        }

        config.sanitize();

        try {
            save(file, config, gson);
        } catch (IOException e) {
            System.out.println("[BlackFlash] Failed to write config: " + e.getMessage());
        }

        return config;
    }

    public static void save(File file, BlackFlashConfig config, Gson gson) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            gson.toJson(config, writer);
        }
    }

    public void sanitize() {
        if (chancePercent < 0.0) {
            chancePercent = 0.0;
        } else if (chancePercent > 100.0) {
            chancePercent = 100.0;
        }

        if (damageMultiplier < 0.0) {
            damageMultiplier = 0.0;
        }

        if (streakMultiplier < 0.0) {
            streakMultiplier = 0.0;
        }

        if (streakChatMessage == null || streakChatMessage.isBlank()) {
            streakChatMessage = "{player} is on a Black Flash streak of: {streak}x";
        }

        if (notificationMessage == null || notificationMessage.isBlank()) {
            notificationMessage = "Black Flash! x{multiplier}";
        }

        if (notificationStyle == null || notificationStyle.isBlank()) {
            notificationStyle = "Default";
        }

        if (notificationIcon == null) {
            notificationIcon = "";
        }

        if (soundEventId == null || soundEventId.isBlank()) {
            soundEventId = "black_flash";
        }

        if (soundVolume < 0.0) {
            soundVolume = 0.0;
        } else if (soundVolume > 1.0) {
            soundVolume = 1.0;
        }

        if (healHealthPercent < 0.0) {
            healHealthPercent = 0.0;
        } else if (healHealthPercent > 100.0) {
            healHealthPercent = 100.0;
        }

        if (healStaminaPercent < 0.0) {
            healStaminaPercent = 0.0;
        } else if (healStaminaPercent > 100.0) {
            healStaminaPercent = 100.0;
        }

        if (redParticlePercent < 0.0) {
            redParticlePercent = 0.0;
        } else if (redParticlePercent > 100.0) {
            redParticlePercent = 100.0;
        }

        if (blackParticlePercent < 0.0) {
            blackParticlePercent = 0.0;
        } else if (blackParticlePercent > 100.0) {
            blackParticlePercent = 100.0;
        }

        if (hitSplatDurationSeconds < 0.05) {
            hitSplatDurationSeconds = 0.05;
        }

        if (hudDurationSeconds < 1) {
            hudDurationSeconds = 1;
        }

        if (hudUiPath == null || hudUiPath.isBlank()) {
            hudUiPath = "black_flash_notification.ui";
        }

        if (hudIconPath == null) {
            hudIconPath = "";
        }
    }
}
