package com.kw.gdx.constant;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ConfigurationTest {
    private String originalName;
    private Configuration.DeviceState originalState;

    @After
    public void restore() {
        Configuration.device_name = originalName;
        Configuration.device_state = originalState;
    }

    private void snapshot() {
        originalName = Configuration.device_name;
        originalState = Configuration.device_state;
    }

    @Test
    public void isPoorDetectsLgH410ByDeviceName() {
        snapshot();
        Configuration.device_name = "LG-H410";
        Configuration.device_state = Configuration.DeviceState.good;
        assertTrue(Configuration.isPoor());
        assertEquals(Configuration.DeviceState.good, Configuration.device_state);
    }

    @Test
    public void isPoorDetectsKnownLowEndDevices() {
        snapshot();
        Configuration.device_name = "DROIDX";
        Configuration.device_state = Configuration.DeviceState.good;
        assertTrue(Configuration.isPoor());

        Configuration.device_name = "SCH-I679";
        assertTrue(Configuration.isPoor());
    }

    @Test
    public void isPoorReturnsFalseForNormalDevice() {
        snapshot();
        Configuration.device_name = "Pixel-9";
        Configuration.device_state = Configuration.DeviceState.good;
        assertFalse(Configuration.isPoor());
    }

    @Test
    public void initDeviceMarksPoorDeviceAndSetsBannerHeight() {
        snapshot();
        Configuration.device_name = "LG-H410";
        Configuration.device_state = Configuration.DeviceState.good;
        Configuration.init_device();
        assertEquals(Configuration.DeviceState.poor, Configuration.device_state);
        assertEquals((int) (50 * Constant.gameDensity), Configuration.bannerHeight);
    }
}
