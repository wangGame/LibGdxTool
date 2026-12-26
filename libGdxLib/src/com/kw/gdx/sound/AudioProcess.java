package com.kw.gdx.sound;


import com.kw.gdx.asset.Asset;
import com.kw.gdx.constant.Constant;
import com.kw.gdx.resource.annotation.AnnotationInfo;
import com.kw.gdx.resource.annotation.AudioResource;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.utils.log.NLog;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

public class AudioProcess {
    public static HashMap<String, SoundAsset> soundAssets = new HashMap<>();
    public static HashMap<String, MusicAsset> musicAssets = new HashMap<>();
    private static String currMusic = "";
    private static HashSet<String> currSoundLoop = new HashSet<>();
    private static boolean onFocus = true;
    private static boolean prepared = false;
    private static final HashMap<Long, SoundAsset> activeSoundIds = new HashMap<Long, SoundAsset>();

//    private static Array<SoundAsset> soundAssetTemp = new Array<>();
    private static Array<Long> soundLong = new Array<>();
    private static AssetManager assetManager;
//    private static AsyncExecutor asyncExecutor;

    public static void prepare(Class clazz) { // 准备哪些资源将要加载
        clear();
//        if (asyncExecutor!=null) {
//            asyncExecutor.dispose();
//            asyncExecutor = null;
//        }
//        asyncExecutor = new AsyncExecutor(1);
        assetManager = Asset.getAsset().getAssetManager();
        Field[] declaredFields = clazz.getDeclaredFields();
        for (Field declaredField : declaredFields) {
            AudioResource annotation = AnnotationInfo.checkFeildAnnotation(declaredField, AudioResource.class);
            if (annotation != null){
                if (annotation.value()) {
                    try {
                        String value = (String) declaredField.get(clazz);
                        soundAssets.put(value, AAsset.registerSoundAsset("sound/"+ value));
                    } catch (IllegalAccessException e) {
                        e.printStackTrace();
                    }
                }else {
                    try {
                        String value = (String) declaredField.get(clazz);
                        musicAssets.put(value, AAsset.registerMusicAsset(value,assetManager));
                    } catch (IllegalAccessException e) {
                        e.printStackTrace();
                    }
                }
            }
        }
        prepared = true;
        currMusic = "";
        loadSound();
    }

    public static void unloadSound(String soundName){
        SoundAsset soundAsset = soundAssets.get(soundName);
        if(soundAsset!=null) {
            soundAsset.dispose(null);
            soundAssets.remove(soundName);
        }
    }

    public static boolean isPrepared() {
        return prepared;
    }

    public static void setOnFocus(boolean flag) {
        onFocus = flag;
        if (!prepared) return;
        if (onFocus) {
            resumeMusic();
        } else {
            pauseAllMusic();
        }
    }

    public static void loadSound() {
        Iterator<SoundAsset> iterator = soundAssets.values().iterator();
        while (iterator.hasNext()) {
            iterator.next().loading(assetManager);
        }
    }

    public static void loadFinished(){
        Iterator<SoundAsset> iterator = soundAssets.values().iterator();
        assetManager.finishLoading();
        while (iterator.hasNext()) {
            iterator.next().finished(assetManager);
        }
    }

    public static void playSoundLoop(String name,float v) {
        if(!Constant.isSound)return;
        SoundAsset sa = getSoundAsset(name);
        if (sa!=null) {
            if (sa.isPlaying()) {
                return;
            }
            sa.loop(v);
        }
    }
//
//    public static void

    public static void stopSoundLoop(String name) {
        if (name != null) {
            if (soundAssets.get(name) != null) {
                soundAssets.get(name).stop();
            }
        }
    }

    public static void stopMusicLoop(String name) {
        if (name != null) {
            if (musicAssets.get(name) != null) {
                MusicAsset musicAsset = musicAssets.get(name);
                musicAsset.stopMusic();
            }
        }
    }

    public static void stopSound(String name){
        if (name != null) {
            if (soundAssets.get(name) != null) {
                soundAssets.get(name).stop();
            }
        }
    }

    public static void downSoundVol(String name) {
        if (name != null) {
            if (soundAssets.get(name) != null) {
                SoundAsset soundAsset = soundAssets.get(name);
                soundAssets.get(name).stop();
            }
        }
    }

    public static void stopAllSound() {
        Iterator<String> iterator = currSoundLoop.iterator();
        while (iterator.hasNext()) {
            String soundName = iterator.next();
            if (soundName != null) {
                if (soundAssets.get(soundName) != null) {
                    soundAssets.get(soundName).stop();
                }
            }
        }
        currSoundLoop.clear();
        activeSoundIds.clear();
    }


    public static void pauseAllSound() {
        Iterator<String> iterator = currSoundLoop.iterator();
        while (iterator.hasNext()) {
            String soundName = iterator.next();
            if (soundName != null) {
                if (soundAssets.get(soundName) != null) {
                    soundAssets.get(soundName).pause();
                }
            }
        }
    }

    public static void resumeAllSound() {
        Iterator<String> iterator = currSoundLoop.iterator();
        while (iterator.hasNext()) {
            String soundName = iterator.next();
            if (soundName != null) {
                if (soundAssets.get(soundName) != null) {
                    soundAssets.get(soundName).resume();
                }
            }
        }
    }

    public static void playsound1(String name,float v,boolean isLoop) {
        if (!Constant.isSound)return;
        SoundAsset sa = getSoundAsset(name);
        if (sa!=null) {
            long play;
            if (isLoop) {
                play = sa.loop(v);
            } else {
                play = sa.play(v);
            }
        }
    }

    public static void playsound(String name,float v,boolean isLoop) {
        if (!Constant.isSound)return;
        SoundAsset sa = getSoundAsset(name);
        if (sa!=null) {
            long play;
            if (isLoop){
                play = sa.loop(v);
            }else {
                play = sa.play(v);
            }
//            soundAssetTemp.add(sa);
//            soundLong.add(play);
//            if (soundLong.size>12){
//                Long aLong = soundLong.removeIndex(0);
//                SoundAsset soundAsset = soundAssetTemp.removeIndex(0);
//                soundAsset.stop(aLong);
//            }
        }
    }

    private static SoundAsset getSoundAsset(String name) {
        return soundAssets.get(name);
    }

    /** 播放并返回 voice id，供 AudioManager 做分总线音量、限流与淡出控制。 */
    public static long playSoundId(String name, float v, boolean loop) {
        if (!Constant.isSound || name == null) {
            return -1;
        }
        SoundAsset sa = getSoundAsset(name);
        if (sa == null) {
            return -1;
        }
        long id = loop ? sa.loop(v) : sa.play(v);
        if (id >= 0) {
            activeSoundIds.put(id, sa);
        }
        return id;
    }

    public static void setSoundVolume(long id, float volume) {
        SoundAsset sa = activeSoundIds.get(id);
        if (sa != null) {
            sa.setVolume(id, volume);
        }
    }

    public static void stopSoundId(long id) {
        SoundAsset sa = activeSoundIds.remove(id);
        if (sa != null) {
            sa.stop(id);
        }
    }


    public static void clear() {
        soundAssets.clear();
        musicAssets.clear();
        activeSoundIds.clear();
        prepared = false;
        currMusic = "";
    }

    public static void resumeMusic() {
        if (currMusic == null || currMusic.equals("")) return;
        MusicAsset musicAsset = musicAssets.get(currMusic);
        if (musicAsset != null) {
            musicAsset.resumeMusic();
        }
    }

    private static void pausemusic(String musicName) {
        musicAssets.get(musicName).pauseMusic();
    }

    public static void stopMusic() {
        if (currMusic != null) {
            stopmusic(currMusic);

        }
    }

    public static void stopMusic(String name) {
        if (!currMusic.equals(name))
            return;
        stopmusic(name);
        currMusic = "";
    }

    private static void stopmusic(String musicName) {
        if (musicName == null || musicName.length() == 0) {
            return;
        }
        MusicAsset musicAsset = musicAssets.get(musicName);
        if (musicAsset != null) {
            musicAsset.stopMusic();
            if (assetManager != null && assetManager.isLoaded(musicName)) {
                assetManager.unload(musicName);
            }
        }
    }

    public static void pauseAllMusic() {
        Iterator<MusicAsset> iteratorMusic = musicAssets.values().iterator();
        while (iteratorMusic.hasNext()) {
            iteratorMusic.next().pauseMusic();
        }
    }

    public static void stopAllMusic() {
        Iterator<MusicAsset> iteratorMusic = musicAssets.values().iterator();
        while (iteratorMusic.hasNext()) {
            iteratorMusic.next().stopMusic();
        }
        currMusic = "";
    }

    /** 停止全部音频并释放由 AssetManager 管理的音频资源。 */
    public static void destory() {
        stopAllSound();
        stopAllMusic();
        if (assetManager != null) {
            for (SoundAsset asset : soundAssets.values()) {
                if (assetManager.isLoaded(asset.getName(), Sound.class)) {
                    assetManager.unload(asset.getName());
                }
            }
            for (MusicAsset asset : musicAssets.values()) {
                if (assetManager.isLoaded(asset.getName(), Music.class)) {
                    assetManager.unload(asset.getName());
                }
            }
        }
        clear();
        currSoundLoop.clear();
        onFocus = true;
    }

    public static void playMusic(String musicName){
        playMusicVolume(musicName, 1f);
    }

    /** 按指定音量播放背景音乐，资源不存在时安全返回。 */
    public static void playMusicVolume(String musicName, float volume) {
        if (!Constant.isMusic || musicName == null || musicName.length() == 0) {
            return;
        }
        MusicAsset asset = musicAssets.get(musicName);
        if (asset == null) {
            return;
        }
        if (!musicName.equals(currMusic)) {
            stopmusic(currMusic);
            currMusic = musicName;
        }
        asset.playMusicLoop(MathUtils.clamp(volume, 0f, 1f));
    }

    public static String getCurrMusic() {
        return currMusic;
    }

    public static void setMusicValue(float value){
        try {
            MusicAsset musicAsset = musicAssets.get(currMusic);
            if (musicAsset == null){
                NLog.d("No active music to set volume");
            } else {
                musicAsset.setVolume(value);
            }
        }catch (Exception e){
            NLog.e("Failed to set music volume: %s", e.getMessage());
        }
    }

    public static void playSound(String name) {
        playsound(name,Constant.soundV,false);
    }

    public static void playSound(String name,float v) {
        playsound(name,v,false);
    }


    public static void playSound(String name,boolean loop) {
        playsound1(name,Constant.soundV,loop);
    }

    public static void setSoundAssetVolumn(String name, float volumn) {
        SoundAsset soundAsset = soundAssets.get(name);
        soundAsset.setVolume(volumn);
    }


    static long lastTime = 0;
    public static void playSoundWoodImpact(String woodImpact, float soundV) {
        long v = System.currentTimeMillis() - lastTime;

        if (v<250) {
            return;
        }
        lastTime = System.currentTimeMillis();
        if (!Constant.isSound)return;
        SoundAsset sa = getSoundAsset(woodImpact);
        if (sa!=null) {
            sa.play(soundV);
        }
    }
}
