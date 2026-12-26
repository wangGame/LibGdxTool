package com.kw.gdx.asset;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AssetRefCountTest {
    @Test
    public void retainIsIdempotentAndReleaseUnloadsOnlyWhenCountIsZero() {
        Asset asset = Asset.getAsset();
        asset.release("owner-a");
        asset.release("owner-b");

        asset.retain("owner-a", "ui/common.atlas");
        asset.retain("owner-a", "ui/common.atlas");
        asset.retain("owner-b", "ui/common.atlas");
        assertEquals(2, asset.getRefCount("ui/common.atlas"));

        asset.release("owner-a");
        assertEquals(1, asset.getRefCount("ui/common.atlas"));

        asset.release("owner-b");
        assertEquals(0, asset.getRefCount("ui/common.atlas"));
    }

    @Test
    public void releaseOnePathKeepsOtherPathsOfSameOwner() {
        Asset asset = Asset.getAsset();
        asset.release("owner-c");
        asset.retain("owner-c", "ui/a.png");
        asset.retain("owner-c", "ui/b.png");
        asset.release("owner-c", "ui/a.png");
        assertEquals(0, asset.getRefCount("ui/a.png"));
        assertEquals(1, asset.getRefCount("ui/b.png"));
        asset.release("owner-c");
        assertEquals(0, asset.getRefCount("ui/b.png"));
    }
}
