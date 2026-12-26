package com.kw.gdx.sound;

import com.kw.gdx.save.SaveManager;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分总线音频管理：BGM/SFX/UI 独立音量、淡入淡出、并发限流、同音效冷却、
 * 失焦暂停恢复、音效触发时 BGM ducking，以及音量持久化。
 * 播放器通过接口注入，单元测试可在无 GL/音频设备下运行。
 */
public class AudioManager {
    public enum Bus { MUSIC, SFX, UI }

    public interface SoundPlayer {
        long play(String name, float volume, boolean loop);

        void setVolume(long id, float volume);

        void stop(long id);

        void stopAll();

        void pause();

        void resume();

        void dispose();
    }

    public interface MusicPlayer {
        void play(String name, float volume);

        void setVolume(float volume);

        void stop();

        void pause();

        void resume();

        void dispose();
    }

    /** 基于原有 AudioProcess / SoundAsset 的默认音效后端。 */
    public static class AudioProcessSoundPlayer implements SoundPlayer {
        @Override
        public long play(String name, float volume, boolean loop) {
            return AudioProcess.playSoundId(name, volume, loop);
        }

        @Override
        public void setVolume(long id, float volume) {
            AudioProcess.setSoundVolume(id, volume);
        }

        @Override
        public void stop(long id) {
            AudioProcess.stopSoundId(id);
        }

        @Override
        public void stopAll() {
            AudioProcess.stopAllSound();
        }

        @Override
        public void pause() {
            AudioProcess.pauseAllSound();
        }

        @Override
        public void resume() {
            AudioProcess.resumeAllSound();
        }

        @Override
        public void dispose() {
            stopAll();
        }
    }

    /** 基于原有 AudioProcess / MusicAsset 的默认背景音乐后端。 */
    public static class AudioProcessMusicPlayer implements MusicPlayer {
        private float lastVolume = 1f;

        @Override
        public void play(String name, float volume) {
            lastVolume = volume;
            AudioProcess.playMusicVolume(name, volume);
        }

        @Override
        public void setVolume(float volume) {
            lastVolume = volume;
            AudioProcess.setMusicValue(volume);
        }

        @Override
        public void stop() {
            AudioProcess.stopMusic();
        }

        @Override
        public void pause() {
            AudioProcess.pauseAllMusic();
        }

        @Override
        public void resume() {
            AudioProcess.resumeMusic();
        }

        @Override
        public void dispose() {
            stop();
        }

        public float getLastVolume() {
            return lastVolume;
        }
    }

    private static final class Voice {
        final long id;
        final String name;
        final Bus bus;
        final float baseVolume;
        final boolean loop;

        Voice(long id, String name, Bus bus, float baseVolume, boolean loop) {
            this.id = id;
            this.name = name;
            this.bus = bus;
            this.baseVolume = baseVolume;
            this.loop = loop;
        }
    }

    private static final String KEY_MASTER = "audio.master";
    private static final String KEY_MUSIC = "audio.music";
    private static final String KEY_SFX = "audio.sfx";
    private static final String KEY_UI = "audio.ui";
    private static final String KEY_MUTED = "audio.muted";
    private static final float DUCK_RESTORE_SECONDS = 0.3f;

    private static AudioManager instance;

    public static AudioManager getInstance() {
        if (instance == null) {
            instance = new AudioManager();
        }
        return instance;
    }

    public static void setInstance(AudioManager manager) {
        instance = manager;
    }

    private final SoundPlayer soundPlayer;
    private final MusicPlayer musicPlayer;
    private final Map<Bus, Float> busVolumes = new EnumMap<Bus, Float>(Bus.class);
    private final Map<Bus, Integer> maxConcurrent = new EnumMap<Bus, Integer>(Bus.class);
    private final Map<Long, Voice> activeVoices = new LinkedHashMap<Long, Voice>();
    private final Map<String, Long> lastPlayed = new HashMap<String, Long>();
    private float masterVolume = 1f;
    private boolean muted;
    private boolean onFocus = true;
    private long cooldownMillis = 35L;
    private boolean duckOnSfx;
    private float duckFactor = 1f;
    private float duckHold;
    private SaveManager saveManager;

    private String currentMusic;
    private float musicBaseVolume = 1f;
    private float musicVolume;
    private float musicTargetVolume;
    private boolean musicFading;
    private boolean fadeOutAfter;
    private float fadeDuration;
    private float fadeElapsed;
    private float fadeFrom;

    public AudioManager() {
        this(new AudioProcessSoundPlayer(), new AudioProcessMusicPlayer());
    }

    public AudioManager(SoundPlayer soundPlayer, MusicPlayer musicPlayer) {
        if (soundPlayer == null || musicPlayer == null) {
            throw new IllegalArgumentException("soundPlayer and musicPlayer must not be null");
        }
        this.soundPlayer = soundPlayer;
        this.musicPlayer = musicPlayer;
        busVolumes.put(Bus.MUSIC, 1f);
        busVolumes.put(Bus.SFX, 1f);
        busVolumes.put(Bus.UI, 1f);
        maxConcurrent.put(Bus.MUSIC, 1);
        maxConcurrent.put(Bus.SFX, 12);
        maxConcurrent.put(Bus.UI, 4);
    }

    public void setSaveManager(SaveManager saveManager) {
        this.saveManager = saveManager;
    }

    public void saveVolumes() {
        if (saveManager == null) {
            return;
        }
        saveManager.save(KEY_MASTER, masterVolume);
        saveManager.save(KEY_MUSIC, busVolumes.get(Bus.MUSIC));
        saveManager.save(KEY_SFX, busVolumes.get(Bus.SFX));
        saveManager.save(KEY_UI, busVolumes.get(Bus.UI));
        saveManager.save(KEY_MUTED, muted);
    }

    public void loadVolumes() {
        if (saveManager == null) {
            return;
        }
        Float master = saveManager.load(KEY_MASTER, Float.class);
        Float music = saveManager.load(KEY_MUSIC, Float.class);
        Float sfx = saveManager.load(KEY_SFX, Float.class);
        Float ui = saveManager.load(KEY_UI, Float.class);
        Boolean mute = saveManager.load(KEY_MUTED, Boolean.class);
        if (master != null) setMasterVolume(master);
        if (music != null) setBusVolume(Bus.MUSIC, music);
        if (sfx != null) setBusVolume(Bus.SFX, sfx);
        if (ui != null) setBusVolume(Bus.UI, ui);
        if (mute != null) setMuted(mute);
    }

    public float getMasterVolume() {
        return masterVolume;
    }

    public void setMasterVolume(float volume) {
        masterVolume = clamp(volume);
        refreshVolumes();
    }

    public float getBusVolume(Bus bus) {
        return bus == null ? 1f : busVolumes.get(bus);
    }

    public void setBusVolume(Bus bus, float volume) {
        if (bus == null) {
            return;
        }
        busVolumes.put(bus, clamp(volume));
        refreshVolumes();
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
        refreshVolumes();
    }

    public void setCooldownMillis(long cooldownMillis) {
        this.cooldownMillis = Math.max(0L, cooldownMillis);
    }

    public void setMaxConcurrent(Bus bus, int limit) {
        if (bus != null && limit > 0) {
            maxConcurrent.put(bus, limit);
        }
    }

    public void setDuckOnSfx(boolean duckOnSfx, float duckFactor, float holdSeconds) {
        this.duckOnSfx = duckOnSfx;
        this.duckFactor = clamp(duckFactor);
        this.duckHold = Math.max(0f, holdSeconds);
    }

    /** 播放音效/UI 声音，返回 voice id；被限流或冷却时返回 -1。MUSIC 总线请用 playMusic()。 */
    public long play(Bus bus, String name, float volume, boolean loop) {
        if (bus == null || bus == Bus.MUSIC) {
            return -1;
        }
        if (muted || !onFocus || name == null || name.length() == 0) {
            return -1;
        }
        long now = System.currentTimeMillis();
        Long last = lastPlayed.get(name);
        if (!loop && last != null && now - last < cooldownMillis) {
            return -1;
        }
        lastPlayed.put(name, now);
        enforceLimit(bus);
        float effective = clamp(masterVolume * busVolumes.get(bus) * volume);
        long id = soundPlayer.play(name, effective, loop);
        if (id < 0) {
            return -1;
        }
        activeVoices.put(id, new Voice(id, name, bus, clamp(volume), loop));
        if (duckOnSfx && currentMusic != null) {
            duck(0.6f, 0.2f);
        }
        return id;
    }

    public long play(Bus bus, String name) {
        return play(bus, name, 1f, false);
    }

    public void stop(long voiceId) {
        Voice voice = activeVoices.remove(voiceId);
        if (voice != null) {
            soundPlayer.stop(voiceId);
        }
    }

    public void stopName(String name) {
        if (name == null) {
            return;
        }
        List<Long> toStop = new ArrayList<Long>();
        for (Voice voice : activeVoices.values()) {
            if (name.equals(voice.name)) {
                toStop.add(voice.id);
            }
        }
        for (Long id : toStop) {
            stop(id);
        }
    }

    public void stopAllSounds() {
        activeVoices.clear();
        soundPlayer.stopAll();
    }

    public void stopAll() {
        stopAllSounds();
        stopMusic(0f);
    }

    public int getActiveVoiceCount() {
        return activeVoices.size();
    }

    public String getCurrentMusic() {
        return currentMusic;
    }

    /** 播放背景音乐；fadeSeconds > 0 时从静音淡入。 */
    public void playMusic(String name, float volume, float fadeSeconds) {
        if (name == null || name.length() == 0) {
            return;
        }
        if (name.equals(currentMusic) && !fadeOutAfter) {
            return;
        }
        musicBaseVolume = clamp(volume);
        currentMusic = name;
        fadeOutAfter = false;
        musicTargetVolume = effectiveMusicVolume();
        if (fadeSeconds <= 0f) {
            musicFading = false;
            musicVolume = musicTargetVolume;
            musicPlayer.play(name, clamp(musicVolume * duckFactor));
        } else {
            musicFading = true;
            fadeDuration = fadeSeconds;
            fadeElapsed = 0f;
            fadeFrom = 0f;
            musicVolume = 0f;
            musicPlayer.play(name, 0f);
        }
    }

    /** 停止背景音乐；fadeSeconds > 0 时先淡出再停止。 */
    public void stopMusic(float fadeSeconds) {
        if (currentMusic == null) {
            return;
        }
        musicTargetVolume = 0f;
        if (fadeSeconds <= 0f) {
            musicPlayer.stop();
            currentMusic = null;
            musicVolume = 0f;
            musicFading = false;
            fadeOutAfter = false;
        } else {
            fadeOutAfter = true;
            musicFading = true;
            fadeDuration = fadeSeconds;
            fadeElapsed = 0f;
            fadeFrom = musicVolume;
        }
    }

    /** 临时压低背景音乐音量（例如重要音效或弹窗提示），随后自动恢复。 */
    public void duck(float factor, float holdSeconds) {
        duckFactor = clamp(factor);
        duckHold = Math.max(0f, holdSeconds);
        applyMusicVolume();
    }

    public void setOnFocus(boolean onFocus) {
        if (this.onFocus == onFocus) {
            return;
        }
        this.onFocus = onFocus;
        if (onFocus) {
            soundPlayer.resume();
            musicPlayer.resume();
        } else {
            soundPlayer.pause();
            musicPlayer.pause();
        }
    }

    /** 由 BaseGame.render() 每帧驱动，负责淡入淡出与 ducking 恢复。 */
    public void update(float delta) {
        float dt = Math.max(0f, delta);
        if (duckHold > 0f) {
            if (dt < duckHold) {
                duckHold -= dt;
                dt = 0f;
            } else {
                dt -= duckHold;
                duckHold = 0f;
            }
        }
        if (duckHold <= 0f && duckFactor < 1f) {
            duckFactor = Math.min(1f, duckFactor + dt / DUCK_RESTORE_SECONDS);
            applyMusicVolume();
        }
        if (!musicFading) {
            return;
        }
        fadeElapsed += Math.max(0f, delta);
        float progress = fadeDuration <= 0f ? 1f : Math.min(1f, fadeElapsed / fadeDuration);
        musicVolume = fadeFrom + (musicTargetVolume - fadeFrom) * progress;
        applyMusicVolume();
        if (progress >= 1f) {
            musicFading = false;
            if (fadeOutAfter) {
                musicPlayer.stop();
                currentMusic = null;
                musicVolume = 0f;
            }
        }
    }

    public void dispose() {
        stopAll();
        soundPlayer.dispose();
        musicPlayer.dispose();
        lastPlayed.clear();
        if (instance == this) {
            instance = null;
        }
    }

    private void enforceLimit(Bus bus) {
        int limit = maxConcurrent.get(bus);
        List<Long> busVoices = new ArrayList<Long>();
        for (Voice voice : activeVoices.values()) {
            if (voice.bus == bus) {
                busVoices.add(voice.id);
            }
        }
        int excess = busVoices.size() - (limit - 1);
        for (int i = 0; i < excess; i++) {
            stop(busVoices.get(i));
        }
    }

    private void refreshVolumes() {
        for (Voice voice : activeVoices.values()) {
            soundPlayer.setVolume(voice.id, effectiveVoiceVolume(voice));
        }
        if (currentMusic != null) {
            musicTargetVolume = effectiveMusicVolume();
            if (!musicFading) {
                musicVolume = musicTargetVolume;
            }
            applyMusicVolume();
        }
    }

    private float effectiveVoiceVolume(Voice voice) {
        return muted ? 0f : clamp(masterVolume * busVolumes.get(voice.bus) * voice.baseVolume);
    }

    private float effectiveMusicVolume() {
        return muted ? 0f : clamp(masterVolume * busVolumes.get(Bus.MUSIC) * musicBaseVolume);
    }

    private void applyMusicVolume() {
        if (currentMusic != null) {
            musicPlayer.setVolume(clamp(musicVolume * duckFactor));
        }
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
