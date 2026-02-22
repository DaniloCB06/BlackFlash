package com.blackflash.systems;

import com.blackflash.config.BlackFlashConfig;
import com.blackflash.ui.BlackFlashHudManager;
import com.blackflash.util.NotificationHelper;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.spatial.SpatialResource;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.asset.type.particle.config.ParticleSpawnerGroup;
import com.hypixel.hytale.server.core.asset.type.particle.config.ParticleSystem;
import com.hypixel.hytale.server.core.asset.type.particle.config.WorldParticle;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.Rangef;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle;
import it.unimi.dsi.fastutil.objects.ObjectList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

public class BlackFlashDamageSystem extends DamageEventSystem {
    private static final ConcurrentHashMap<Class<?>, DamageDisplayAccessors> DISPLAY_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object[]> PARTICLE_ORIGINAL_CACHE = new ConcurrentHashMap<>();
    private static final String BLACK_FLASH_EFFECT_ID = "BlackFlashBloodParticles";
    private static final String HIT_SPLAT_SYSTEM_ID = "BlackFlash_HitSplat_PS";
    private static final String DIGIT_SYSTEM_PREFIX = "BlackFlash_Digit";
    private static final double HIT_SPLAT_HEIGHT_OFFSET = 0.3;
    private static final double HIT_SPLAT_SPREAD = 0.15;
    private static final double DIGIT_Y_OFFSET = 0.0;
    private static final float DEFAULT_HIT_SPLAT_LIFE = 0.5f;
    private static final float MIN_HIT_SPLAT_LIFE = 0.05f;
    private static final java.awt.Color CHAT_RED = new java.awt.Color(255, 60, 60);
    private static final java.awt.Color CHAT_GRAY = new java.awt.Color(176, 182, 192);

    private static volatile Field PARTICLE_LIFE_SPAN_FIELD;
    private static volatile Field EFFECT_PARTICLES_FIELD;
    private static volatile Field MODEL_PARTICLE_COLOR_FIELD;
    private static volatile Field EFFECT_PACKET_CACHE_FIELD;
    private static volatile Field APPLICATION_PARTICLES_FIELD;

    private final BlackFlashConfig config;
    private final BlackFlashHudManager hudManager;
    private final ConcurrentHashMap<UUID, Integer> blackFlashStreaks = new ConcurrentHashMap<>();

    private volatile double appliedHitSplatDuration = -1.0;
    private volatile double appliedRedParticlePercent = -1.0;
    private volatile double appliedBlackParticlePercent = -1.0;

    public BlackFlashDamageSystem(BlackFlashConfig config, BlackFlashHudManager hudManager) {
        this.config = config;
        this.hudManager = hudManager;
    }

    @Override
    public void handle(
            int index,
            ArchetypeChunk<EntityStore> chunk,
            Store<EntityStore> store,
            CommandBuffer<EntityStore> buffer,
            Damage damage
    ) {
        if (damage == null || damage.isCancelled() || config == null) {
            return;
        }

        Damage.Source source = damage.getSource();
        if (!(source instanceof Damage.EntitySource)) {
            return;
        }

        Ref<EntityStore> attackerRef = ((Damage.EntitySource) source).getRef();
        if (attackerRef == null || !attackerRef.isValid()) {
            return;
        }

        Player attacker = store.getComponent(attackerRef, Player.getComponentType());
        if (attacker == null) {
            return;
        }

        double chancePercent = config.chancePercent;
        double damageMultiplier = config.damageMultiplier;

        if (chancePercent <= 0.0 || damageMultiplier <= 0.0) {
            return;
        }

        PlayerRef playerRef = store.getComponent(attackerRef, PlayerRef.getComponentType());
        if (playerRef == null) {
            UUIDComponent uuidComponent = store.getComponent(attackerRef, UUIDComponent.getComponentType());
            if (uuidComponent != null) {
                Universe universe = Universe.get();
                if (universe != null) {
                    playerRef = universe.getPlayer(uuidComponent.getUuid());
                }
            }
        }

        UUID attackerUuid = resolvePlayerUuid(attackerRef, store, playerRef);

        double chance = chancePercent / 100.0;
        if (ThreadLocalRandom.current().nextDouble() >= chance) {
            resetBlackFlashStreak(attackerUuid);
            return;
        }

        int streak = incrementBlackFlashStreak(attackerUuid);
        if (streak < 1) {
            streak = 1;
        }

        float baseAmount = damage.getAmount();
        double streakFactor = streak * Math.max(0.0, config.streakMultiplier);
        float finalAmount = (float) (baseAmount * damageMultiplier * streakFactor);
        if (finalAmount <= 0.0f) {
            return;
        }

        damage.setAmount(finalAmount);
        applyDisplayAmount(damage, baseAmount, finalAmount);

        Ref<EntityStore> targetRef = chunk.getReferenceTo(index);
        if (targetRef != null && targetRef.isValid()) {
            applyBlackFlashParticles(targetRef, store);
            spawnBlackFlashHitSplat(targetRef, store, finalAmount);
        }

        applyBlackFlashRecovery(attackerRef, store);

        if (playerRef != null) {
            sendBlackFlashStreakMessage(playerRef, attacker, streak);
            playBlackFlashSound(playerRef);

            if (config.enableNotification) {
                String message = formatMessage(config.notificationMessage, damageMultiplier, baseAmount, finalAmount, chancePercent);

                if (config.useCustomHud && hudManager != null && hudManager.isAvailable()) {
                    hudManager.show(attacker, playerRef, message);
                } else {
                    NotificationStyle style = resolveStyle(config.notificationStyle);
                    NotificationHelper.sendNotification(playerRef, message, style, config.notificationIcon);
                }
            }
        }
    }

    @Override
    public SystemGroup<EntityStore> getGroup() {
        try {
            Class<?> moduleClass = Class.forName("com.hypixel.hytale.server.core.modules.entity.damage.DamageModule");
            Method getMethod = moduleClass.getMethod("get");
            Object module = getMethod.invoke(null);
            Method groupMethod = moduleClass.getMethod("getFilterDamageGroup");
            return (SystemGroup<EntityStore>) groupMethod.invoke(module);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public Query<EntityStore> getQuery() {
        return Query.any();
    }

    private static NotificationStyle resolveStyle(String style) {
        if (style == null || style.isBlank()) {
            return NotificationStyle.Default;
        }
        String normalized = style.trim().toUpperCase(Locale.ROOT);
        switch (normalized) {
            case "SUCCESS":
                return NotificationStyle.Success;
            case "WARNING":
                return NotificationStyle.Warning;
            case "DANGER":
                return NotificationStyle.Danger;
            default:
                return NotificationStyle.Default;
        }
    }

    private static String formatMessage(
            String template,
            double multiplier,
            float baseAmount,
            float finalAmount,
            double chancePercent
    ) {
        String message = template == null ? "" : template;
        if (message.isBlank()) {
            message = "Black Flash! x{multiplier}";
        }
        return message
                .replace("{multiplier}", formatNumber(multiplier))
                .replace("{base}", formatNumber(baseAmount))
                .replace("{damage}", formatNumber(finalAmount))
                .replace("{chance}", formatNumber(chancePercent));
    }

    private UUID resolvePlayerUuid(Ref<EntityStore> attackerRef, Store<EntityStore> store, PlayerRef playerRef) {
        if (playerRef != null) {
            try {
                return playerRef.getUuid();
            } catch (Throwable ignored) {
            }
        }
        if (attackerRef != null && store != null) {
            UUIDComponent uuidComponent = store.getComponent(attackerRef, UUIDComponent.getComponentType());
            if (uuidComponent != null) {
                return uuidComponent.getUuid();
            }
        }
        return null;
    }

    private int incrementBlackFlashStreak(UUID uuid) {
        if (uuid == null) {
            return 1;
        }
        return blackFlashStreaks.merge(uuid, 1, Integer::sum);
    }

    private void resetBlackFlashStreak(UUID uuid) {
        if (uuid == null) {
            return;
        }
        blackFlashStreaks.remove(uuid);
    }

    private void sendBlackFlashStreakMessage(PlayerRef playerRef, Player attacker, int streak) {
        if (playerRef == null || attacker == null || streak <= 0) {
            return;
        }

        String playerName = attacker.getDisplayName();
        if (playerName == null || playerName.isBlank()) {
            playerName = "Player";
        }

        String template = config != null ? config.streakChatMessage : null;
        if (template == null || template.isBlank()) {
            template = "{player} is on a Black Flash streak of: {streak}x";
        }

        String formatted = template.replace("{player}", playerName);
        String[] parts = splitOnce(formatted, "{streak}");

        Message message = Message.join(
                Message.raw("[BlackFlash]").color(CHAT_RED),
                Message.raw(" " + parts[0]).color(CHAT_GRAY),
                Message.raw(Integer.toString(streak)).color(CHAT_RED),
                Message.raw(parts[1]).color(CHAT_GRAY)
        );

        playerRef.sendMessage(message);
    }

    private static String[] splitOnce(String text, String token) {
        if (text == null) {
            return new String[]{"", ""};
        }
        int idx = text.indexOf(token);
        if (idx < 0) {
            return new String[]{text + " ", ""};
        }
        String before = text.substring(0, idx);
        String after = text.substring(idx + token.length());
        return new String[]{before, after};
    }

    private static String formatNumber(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.0001) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private void playBlackFlashSound(PlayerRef playerRef) {
        if (playerRef == null || config == null || !config.enableSound) {
            return;
        }

        String soundId = config.soundEventId;
        if (soundId == null || soundId.isBlank()) {
            soundId = "black_flash";
        }

        int soundEventId = SoundEvent.getAssetMap().getIndex(soundId);
        if (soundEventId == SoundEvent.EMPTY_ID) {
            return;
        }

        float volume = (float) config.soundVolume;
        if (volume <= 0.0f) {
            return;
        }

        if (volume > 1.0f) {
            volume = 1.0f;
        }

        SoundUtil.playSoundEvent2dToPlayer(playerRef, soundEventId, SoundCategory.SFX, volume, 1.0f);
    }

    private void applyBlackFlashParticles(Ref<EntityStore> targetRef, Store<EntityStore> store) {
        if (targetRef == null || store == null) {
            return;
        }

        if (config != null && config.redParticlePercent <= 0.0 && config.blackParticlePercent <= 0.0) {
            return;
        }

        EntityEffect effect = EntityEffect.getAssetMap().getAsset(BLACK_FLASH_EFFECT_ID);
        if (effect == null) {
            return;
        }

        applyParticleMixIfNeeded(effect);

        EffectControllerComponent controller = store.getComponent(
                targetRef,
                EffectControllerComponent.getComponentType()
        );

        boolean applied = false;
        if (controller != null) {
            try {
                applied = controller.addEffect(
                        targetRef,
                        effect,
                        effect.getDuration(),
                        OverlapBehavior.OVERWRITE,
                        store
                );
            } catch (Throwable ignored) {
                applied = false;
            }
        }

        if (!applied) {
            spawnBlackFlashParticlesFallback(targetRef, store, effect);
        }
    }

    private void applyBlackFlashRecovery(Ref<EntityStore> attackerRef, Store<EntityStore> store) {
        if (attackerRef == null || store == null || config == null) {
            return;
        }

        if (config.healHealthPercent <= 0.0 && config.healStaminaPercent <= 0.0) {
            return;
        }

        EntityStatMap statMap = store.getComponent(attackerRef, EntityStatMap.getComponentType());
        if (statMap == null) {
            return;
        }

        int healthStat = DefaultEntityStatTypes.getHealth();
        int staminaStat = DefaultEntityStatTypes.getStamina();

        applyStatRecovery(statMap, healthStat, config.healHealthPercent);
        applyStatRecovery(statMap, staminaStat, config.healStaminaPercent);
    }

    private static void applyStatRecovery(EntityStatMap statMap, int statId, double percent) {
        if (statMap == null || percent <= 0.0) {
            return;
        }

        EntityStatValue statValue = statMap.get(statId);
        if (statValue == null) {
            return;
        }

        float max = statValue.getMax();
        if (max <= 0.0f) {
            return;
        }

        float current = statValue.get();
        float add = (float) (max * (percent / 100.0));
        if (add <= 0.0f) {
            return;
        }

        float target = current + add;
        if (target > max) {
            target = max;
        }

        if (Math.abs(target - current) < 0.0001f) {
            return;
        }

        statMap.setStatValue(statId, target);
    }

    private void applyParticleMixIfNeeded(EntityEffect effect) {
        if (config == null || effect == null) {
            return;
        }

        double redPercent = config.redParticlePercent;
        double blackPercent = config.blackParticlePercent;

        if (Math.abs(redPercent - appliedRedParticlePercent) < 0.0001
                && Math.abs(blackPercent - appliedBlackParticlePercent) < 0.0001) {
            return;
        }

        appliedRedParticlePercent = redPercent;
        appliedBlackParticlePercent = blackPercent;

        try {
            Field effectsField = EFFECT_PARTICLES_FIELD;
            if (effectsField == null) {
                effectsField = EntityEffect.class.getDeclaredField("applicationEffects");
                effectsField.setAccessible(true);
                EFFECT_PARTICLES_FIELD = effectsField;
            }

            Object applicationEffects = effectsField.get(effect);
            if (applicationEffects == null) {
                return;
            }

            Field particlesField = applicationEffects.getClass().getDeclaredField("particles");
            particlesField.setAccessible(true);

            Object value = particlesField.get(applicationEffects);
            if (!(value instanceof Object[])) {
                return;
            }

            Object[] currentParticles = (Object[]) value;
            if (currentParticles.length == 0) {
                return;
            }
            String effectId = effect.getId();
            Object[] particles = currentParticles;
            if (effectId != null) {
                particles = PARTICLE_ORIGINAL_CACHE.computeIfAbsent(effectId, id -> currentParticles.clone());
            }

            Class<?> particleType = particles.getClass().getComponentType();

            Field colorField = MODEL_PARTICLE_COLOR_FIELD;
            if (colorField == null) {
                colorField = Class.forName("com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle")
                        .getDeclaredField("color");
                colorField.setAccessible(true);
                MODEL_PARTICLE_COLOR_FIELD = colorField;
            }

            int totalAvailable = particles.length;
            if (redPercent <= 0.0 && blackPercent <= 0.0) {
                Object emptyArray = java.lang.reflect.Array.newInstance(particleType, 0);
                particlesField.set(applicationEffects, emptyArray);
                clearEffectPacketCache(effect);
                return;
            }

            int redAvailable = 0;
            int blackAvailable = 0;
            boolean[] isRed = new boolean[particles.length];

            for (int i = 0; i < particles.length; i++) {
                Object particle = particles[i];
                if (particle == null) {
                    continue;
                }
                Color color = (Color) colorField.get(particle);
                boolean red = color != null && (color.red != 0 || color.green != 0 || color.blue != 0);
                isRed[i] = red;
                if (red) {
                    redAvailable++;
                } else {
                    blackAvailable++;
                }
            }

            double sum = redPercent + blackPercent;
            if (sum <= 0.0) {
                Object emptyArray = java.lang.reflect.Array.newInstance(particleType, 0);
                particlesField.set(applicationEffects, emptyArray);
                clearEffectPacketCache(effect);
                return;
            }

            int redTarget = (int) Math.round(totalAvailable * (redPercent / sum));
            if (redTarget > redAvailable) {
                redTarget = redAvailable;
            } else if (redTarget < 0) {
                redTarget = 0;
            }

            int blackTarget = totalAvailable - redTarget;
            if (blackTarget > blackAvailable) {
                blackTarget = blackAvailable;
                redTarget = Math.min(redAvailable, totalAvailable - blackTarget);
            }

            Object mixedArray = java.lang.reflect.Array.newInstance(particleType, redTarget + blackTarget);
            Object[] mixed = (Object[]) mixedArray;
            int index = 0;
            for (int i = 0; i < particles.length && index < mixed.length; i++) {
                if (particles[i] == null || !isRed[i] || index >= redTarget) {
                    continue;
                }
                mixed[index++] = particles[i];
            }

            int blackStart = index;
            for (int i = 0; i < particles.length && index < mixed.length; i++) {
                if (particles[i] == null || isRed[i] || index - blackStart >= blackTarget) {
                    continue;
                }
                mixed[index++] = particles[i];
            }

            if (index < mixed.length) {
                Object trimmedArray = java.lang.reflect.Array.newInstance(particleType, index);
                System.arraycopy(mixed, 0, trimmedArray, 0, index);
                mixed = (Object[]) trimmedArray;
            }

            particlesField.set(applicationEffects, mixed);
            clearEffectPacketCache(effect);
        } catch (Throwable ignored) {
        }
    }

    private void spawnBlackFlashParticlesFallback(Ref<EntityStore> targetRef, Store<EntityStore> store, EntityEffect effect) {
        if (targetRef == null || store == null || effect == null) {
            return;
        }

        TransformComponent transform = store.getComponent(
                targetRef,
                TransformComponent.getComponentType()
        );
        if (transform == null) {
            return;
        }

        Vector3d basePosition = transform.getPosition().clone();
        ModelParticle[] particles = getEffectParticles(effect);
        if (particles == null || particles.length == 0) {
            return;
        }

        java.util.List<Ref<EntityStore>> viewers = collectNearbyPlayers(basePosition, store);
        if (viewers == null || viewers.isEmpty()) {
            return;
        }

        for (ModelParticle particle : particles) {
            if (particle == null) {
                continue;
            }
            WorldParticle worldParticle = new WorldParticle(
                    particle.getSystemId(),
                    particle.getColor(),
                    particle.getScale(),
                    particle.getPositionOffset(),
                    particle.getRotationOffset()
            );
            ParticleUtil.spawnParticleEffect(worldParticle, basePosition, viewers, store);
        }
    }

    private ModelParticle[] getEffectParticles(EntityEffect effect) {
        try {
            Field effectsField = EFFECT_PARTICLES_FIELD;
            if (effectsField == null) {
                effectsField = EntityEffect.class.getDeclaredField("applicationEffects");
                effectsField.setAccessible(true);
                EFFECT_PARTICLES_FIELD = effectsField;
            }

            Object applicationEffects = effectsField.get(effect);
            if (applicationEffects == null) {
                return null;
            }

            Field particlesField = APPLICATION_PARTICLES_FIELD;
            if (particlesField == null) {
                particlesField = applicationEffects.getClass().getDeclaredField("particles");
                particlesField.setAccessible(true);
                APPLICATION_PARTICLES_FIELD = particlesField;
            }

            Object value = particlesField.get(applicationEffects);
            if (value instanceof ModelParticle[]) {
                return (ModelParticle[]) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private java.util.List<Ref<EntityStore>> collectNearbyPlayers(Vector3d position, Store<EntityStore> store) {
        if (position == null || store == null) {
            return null;
        }
        try {
            ResourceType playerSpatial = EntityModule.get().getPlayerSpatialResourceType();
            if (playerSpatial == null) {
                return null;
            }
            SpatialResource resource = (SpatialResource) store.getResource(playerSpatial);
            if (resource == null) {
                return null;
            }
            ObjectList<Ref<EntityStore>> refs = SpatialResource.getThreadLocalReferenceList();
            resource.getSpatialStructure().collect(position, ParticleUtil.DEFAULT_PARTICLE_DISTANCE, refs);
            return refs;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void clearEffectPacketCache(EntityEffect effect) {
        if (effect == null) {
            return;
        }
        try {
            Field cacheField = EFFECT_PACKET_CACHE_FIELD;
            if (cacheField == null) {
                cacheField = EntityEffect.class.getDeclaredField("cachedPacket");
                cacheField.setAccessible(true);
                EFFECT_PACKET_CACHE_FIELD = cacheField;
            }
            cacheField.set(effect, null);
        } catch (Throwable ignored) {
        }
    }

    private void spawnBlackFlashHitSplat(Ref<EntityStore> targetRef, Store<EntityStore> store, float amount) {
        if (targetRef == null || store == null) {
            return;
        }

        TransformComponent transform = store.getComponent(
                targetRef,
                TransformComponent.getComponentType()
        );
        BoundingBox boundingBox = store.getComponent(
                targetRef,
                BoundingBox.getComponentType()
        );
        if (transform == null || boundingBox == null) {
            return;
        }

        Vector3d position = transform.getPosition().clone();
        position.y += boundingBox.getBoundingBox().max.y + HIT_SPLAT_HEIGHT_OFFSET;

        if (HIT_SPLAT_SPREAD > 0.0) {
            position.x += (ThreadLocalRandom.current().nextDouble() * 2.0 - 1.0) * HIT_SPLAT_SPREAD;
            position.z += (ThreadLocalRandom.current().nextDouble() * 2.0 - 1.0) * HIT_SPLAT_SPREAD;
        }

        applyHitSplatDurationIfNeeded();
        ParticleUtil.spawnParticleEffect(HIT_SPLAT_SYSTEM_ID, position, store);

        int value = Math.max(0, Math.min(999, Math.round(amount)));
        spawnDigitParticles(value, position, store);
    }

    private void spawnDigitParticles(int value, Vector3d basePosition, Store<EntityStore> store) {
        if (store == null || basePosition == null) {
            return;
        }

        String digits = Integer.toString(value);
        int count = digits.length();

        for (int i = 0; i < count; i++) {
            int digit = digits.charAt(i) - '0';
            if (digit < 0 || digit > 9) {
                continue;
            }

            String suffix = resolveDigitSuffix(count, i);
            Vector3d position = basePosition.clone();
            position.y += DIGIT_Y_OFFSET;

            ParticleUtil.spawnParticleEffect(
                    DIGIT_SYSTEM_PREFIX + digit + suffix + "_PS",
                    position,
                    store
            );
        }
    }

    private static String resolveDigitSuffix(int totalDigits, int index) {
        if (totalDigits <= 1) {
            return "";
        }
        if (totalDigits == 2) {
            return index == 0 ? "x" : "";
        }
        return index == 0 ? "xx" : (index == 1 ? "x" : "");
    }

    private void applyHitSplatDurationIfNeeded() {
        if (config == null) {
            return;
        }

        double desired = config.hitSplatDurationSeconds;
        if (desired <= 0.0) {
            desired = DEFAULT_HIT_SPLAT_LIFE;
        }

        if (desired < MIN_HIT_SPLAT_LIFE) {
            desired = MIN_HIT_SPLAT_LIFE;
        }

        if (Math.abs(desired - appliedHitSplatDuration) < 0.0001) {
            return;
        }

        appliedHitSplatDuration = desired;
        float life = (float) desired;

        updateParticleSystemLifeSpan(HIT_SPLAT_SYSTEM_ID, life);
        for (int d = 0; d <= 9; d++) {
            updateParticleSystemLifeSpan(DIGIT_SYSTEM_PREFIX + d + "_PS", life);
            updateParticleSystemLifeSpan(DIGIT_SYSTEM_PREFIX + d + "x_PS", life);
            updateParticleSystemLifeSpan(DIGIT_SYSTEM_PREFIX + d + "xx_PS", life);
        }
    }

    private void updateParticleSystemLifeSpan(String systemId, float life) {
        if (systemId == null || systemId.isBlank()) {
            return;
        }

        ParticleSystem system = ParticleSystem.getAssetMap().getAsset(systemId);
        if (system == null) {
            return;
        }

        ParticleSpawnerGroup[] spawners = system.getSpawners();
        if (spawners == null) {
            return;
        }

        Rangef range = new Rangef(life, life);
        Field lifeSpanField = PARTICLE_LIFE_SPAN_FIELD;
        try {
            if (lifeSpanField == null) {
                lifeSpanField = ParticleSpawnerGroup.class.getDeclaredField("lifeSpan");
                lifeSpanField.setAccessible(true);
                PARTICLE_LIFE_SPAN_FIELD = lifeSpanField;
            }
            for (ParticleSpawnerGroup spawner : spawners) {
                if (spawner == null) {
                    continue;
                }
                lifeSpanField.set(spawner, range);
            }
        } catch (Throwable ignored) {
        }
    }

    private static DamageDisplayAccessors resolveDisplayAccessors(Class<?> type) {
        Method putMeta = null;
        try {
            putMeta = type.getMethod("putMeta", Object.class, Object.class);
        } catch (Throwable ignored) {
        }

        Method setInitialAmount = null;
        try {
            setInitialAmount = type.getMethod("setInitialAmount", float.class);
        } catch (Throwable ignored) {
        }

        Field initialAmountField = null;
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField("initialAmount");
                field.setAccessible(true);
                initialAmountField = field;
                break;
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            } catch (Throwable e) {
                break;
            }
        }

        return new DamageDisplayAccessors(putMeta, setInitialAmount, initialAmountField);
    }

    private void applyDisplayAmount(Damage damage, float previousAmount, float newAmount) {
        DamageDisplayAccessors accessors = DISPLAY_CACHE.computeIfAbsent(
                damage.getClass(),
                BlackFlashDamageSystem::resolveDisplayAccessors
        );

        if (accessors.putMeta != null) {
            try {
                accessors.putMeta.invoke(damage, "DisplayAmount", Float.valueOf(newAmount));
                accessors.putMeta.invoke(damage, "Amount", Float.valueOf(newAmount));
            } catch (Throwable ignored) {
            }
        }

        if (accessors.setInitialAmount != null) {
            try {
                accessors.setInitialAmount.invoke(damage, Float.valueOf(newAmount));
                return;
            } catch (Throwable ignored) {
            }
        }

        if (accessors.initialAmountField != null) {
            try {
                accessors.initialAmountField.setFloat(damage, newAmount);
                return;
            } catch (Throwable ignored) {
            }
        }

        Field matchedField = accessors.matchedAmountField.get();
        if (matchedField != null) {
            try {
                if (matchedField.getType() == float.class) {
                    matchedField.setFloat(damage, newAmount);
                } else {
                    matchedField.set(damage, Float.valueOf(newAmount));
                }
                return;
            } catch (Throwable ignored) {
                accessors.matchedAmountField.compareAndSet(matchedField, null);
            }
        }

        Class<?> type = damage.getClass();
        while (type != null && type != Object.class) {
            Field[] fields = type.getDeclaredFields();
            for (Field field : fields) {
                if (field.getType() != float.class && field.getType() != Float.class) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    float currentValue;
                    if (field.getType() == float.class) {
                        currentValue = field.getFloat(damage);
                    } else {
                        Object value = field.get(damage);
                        if (!(value instanceof Number)) {
                            continue;
                        }
                        currentValue = ((Number) value).floatValue();
                    }

                    if (Math.abs(currentValue - previousAmount) >= 0.01f) {
                        continue;
                    }

                    if (field.getType() == float.class) {
                        field.setFloat(damage, newAmount);
                    } else {
                        field.set(damage, Float.valueOf(newAmount));
                    }

                    accessors.matchedAmountField.compareAndSet(null, field);
                    return;
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
    }

    private static final class DamageDisplayAccessors {
        final Method putMeta;
        final Method setInitialAmount;
        final Field initialAmountField;
        final AtomicReference<Field> matchedAmountField = new AtomicReference<>(null);

        DamageDisplayAccessors(Method putMeta, Method setInitialAmount, Field initialAmountField) {
            this.putMeta = putMeta;
            this.setInitialAmount = setInitialAmount;
            this.initialAmountField = initialAmountField;
        }
    }
}
