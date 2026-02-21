package com.blackflash;

import com.blackflash.config.BlackFlashConfig;
import com.blackflash.systems.BlackFlashDamageSystem;
import com.blackflash.ui.BlackFlashHudManager;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

import java.io.File;

public class BlackFlashMain extends JavaPlugin {
    private static BlackFlashMain instance;
    private File dataFolder;
    private BlackFlashConfig config;
    private BlackFlashHudManager hudManager;

    public BlackFlashMain(JavaPluginInit init) {
        super(init);
        instance = this;
    }

    @Override
    protected void setup() {
        this.dataFolder = new File("mods/BlackFlash");
        if (!dataFolder.exists()) {
            dataFolder.mkdirs();
        }

        loadConfig();
        this.hudManager = new BlackFlashHudManager(config);
        registerSystems();
    }

    @Override
    protected void start() {
        // Called after setup.
    }

    @Override
    protected void shutdown() {
        // Cleanup resources here.
        if (hudManager != null) {
            hudManager.shutdown();
        }
    }

    private void loadConfig() {
        File configFile = new File(dataFolder, "blackflash_config.json");
        this.config = BlackFlashConfig.load(configFile);
    }

    private void registerSystems() {
        try {
            getEntityStoreRegistry().registerSystem(new BlackFlashDamageSystem(config, hudManager));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static BlackFlashMain getInstance() {
        return instance;
    }

    public BlackFlashConfig getConfig() {
        return config;
    }

    public BlackFlashHudManager getHudManager() {
        return hudManager;
    }
}
