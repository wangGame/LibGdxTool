package com.kw.gdx.sound;

import com.kw.gdx.save.SaveManager;
import com.kw.gdx.save.SaveStorage;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class AudioManagerTest {
    private static class FakeSoundPlayer implements AudioManager.SoundPlayer {
        long nextId = 1;
        final Map<Long, Float> volumes = new LinkedHashMap<Long, Float>();
        final List<Long> stopped = new ArrayList<Long>();
        boolean paused;
        boolean disposed;

        @Override
        public long play(String name, float volume, boolean loop) {
            long id = nextId++;
            volumes.put(id, volume);
            return id;
        }

        @Override
        public void setVolume(long id, float volume) {
            if (volumes.containsKey(id)) {
                volumes.put(id, volume);
            }
        }

        @Override
        public void stop(long id) {
            stopped.add(id);
            volumes.remove(id);
        }

        @Override
        public void stopAll() {
            volumes.clear();
        }

        @Override
        public void pause() {
            paused = true;
        }

        @Override
        public void resume() {
            paused = false;
        }

        @Override
        public void dispose() {
            disposed = true;
        }
    }

    private static class FakeMusicPlayer implements AudioManager.MusicPlayer {
        String name;
        float volume;
        int playCount;
        int stopCount;
        boolean paused;
        boolean disposed;

        @Override
        public void play(String name, float volume) {
            this.name = name;
            this.volume = volume;
            playCount++;
        }

        @Override
        public void setVolume(float volume) {
            this.volume = volume;
        }

        @Override
        public void stop() {
            stopCount++;
            name = null;
        }

        @Override
        public void pause() {
            paused = true;
        }

        @Override
        public void resume() {
            paused = false;
        }

        @Override
        public void dispose() {
            disposed = true;
        }
    }

    private FakeSoundPlayer sounds;
    private FakeMusicPlayer music;
    private AudioManager manager;

    @Before
    public void setUp() {
        sounds = new FakeSoundPlayer();
        music = new FakeMusicPlayer();
        manager = new AudioManager(sounds, music);
        manager.setCooldownMillis(0L);
    }

    @Test
    public void busMasterAndMuteUpdateActiveVoices() {
        long id = manager.play(AudioManager.Bus.SFX, "click", 0.8f, false);
        assertTrue(id > 0);
        assertEquals(0.8f, sounds.volumes.get(id), 0.0001f);

        manager.setBusVolume(AudioManager.Bus.SFX, 0.5f);
        assertEquals(0.4f, sounds.volumes.get(id), 0.0001f);
        manager.setMasterVolume(0.5f);
        assertEquals(0.2f, sounds.volumes.get(id), 0.0001f);
        manager.setMuted(true);
        assertEquals(0f, sounds.volumes.get(id), 0.0001f);
        manager.setMuted(false);
        assertEquals(0.2f, sounds.volumes.get(id), 0.0001f);
    }

    @Test
    public void concurrencyLimitAndCooldown() {
        manager.setMaxConcurrent(AudioManager.Bus.SFX, 2);
        long first = manager.play(AudioManager.Bus.SFX, "a", 1f, false);
        manager.play(AudioManager.Bus.SFX, "b", 1f, false);
        manager.play(AudioManager.Bus.SFX, "c", 1f, false);
        assertEquals(2, manager.getActiveVoiceCount());
        assertTrue(sounds.stopped.contains(first));

        manager.setCooldownMillis(5000L);
        assertEquals(-1, manager.play(AudioManager.Bus.SFX, "c", 1f, false));
    }

    @Test
    public void musicFadeDuckAndFadeOut() {
        manager.playMusic("bgm", 0.8f, 1f);
        assertEquals("bgm", music.name);
        assertEquals(0f, music.volume, 0.0001f);
        manager.update(0.5f);
        assertEquals(0.4f, music.volume, 0.0001f);
        manager.update(0.5f);
        assertEquals(0.8f, music.volume, 0.0001f);

        manager.duck(0.5f, 0.2f);
        assertEquals(0.4f, music.volume, 0.0001f);
        manager.update(0.5f); // 0.2s 保持 + 0.3s 恢复
        assertEquals(0.8f, music.volume, 0.0001f);

        manager.stopMusic(1f);
        assertTrue(manager.getCurrentMusic() != null);
        manager.update(0.5f);
        assertEquals(0.4f, music.volume, 0.0001f);
        manager.update(0.6f);
        assertNull(manager.getCurrentMusic());
        assertEquals(1, music.stopCount);
    }

    @Test
    public void focusAndVolumePersistence() {
        manager.setOnFocus(false);
        assertTrue(sounds.paused);
        assertTrue(music.paused);
        manager.setOnFocus(true);
        assertFalse(sounds.paused);
        assertFalse(music.paused);

        manager.setMasterVolume(0.7f);
        manager.setBusVolume(AudioManager.Bus.UI, 0.3f);
        manager.setMuted(true);
        SaveManager saves = new SaveManager(SaveStorage.inMemory());
        manager.setSaveManager(saves);
        manager.saveVolumes();

        AudioManager restored = new AudioManager(sounds, music);
        restored.setSaveManager(saves);
        restored.loadVolumes();
        assertEquals(0.7f, restored.getMasterVolume(), 0.0001f);
        assertEquals(0.3f, restored.getBusVolume(AudioManager.Bus.UI), 0.0001f);
        assertTrue(restored.isMuted());
    }
}
