package com.kw.gdx.layout.animation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Align;
import com.esotericsoftware.spine.Bone;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonJson;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.Skin;
import com.esotericsoftware.spine.Slot;
import com.esotericsoftware.spine.attachments.ActorAttachment;
import com.esotericsoftware.spine.attachments.AtlasAttachmentLoader;
import com.esotericsoftware.spine.attachments.Attachment;
import com.esotericsoftware.spine.attachments.MeshAttachment;
import com.esotericsoftware.spine.attachments.RegionAttachment;
import com.esotericsoftware.spine.loader.SpineActor;
import com.kw.gdx.spine.SpineReadAttribute;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** SpineActor.updateAttribute 与 SpineReadAttribute 的运行支持。 */
public class SpineRuntimeTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Throwable failure;
    private Thread appThread;
    private final CountDownLatch done = new CountDownLatch(1);
    private Path spineJson, spineAtlas;

    private static Path repoAsset(String relative) {
        for (String base : new String[]{".", ".."}) {
            Path candidate = Paths.get(base, relative);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    @Test(timeout = 60000)
    public void updateAttributeAndReadAttributeWork() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path json = repoAsset("assets/spine/idle.json");
        Assume.assumeTrue("仓库缺少示例 Spine 资源", json != null && Files.isRegularFile(json.resolveSibling("idle.atlas")));
        spineJson = json.toAbsolutePath().normalize();
        spineAtlas = spineJson.resolveSibling("idle.atlas");
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.width = 360;
        config.height = 480;
        config.forceExit = false;
        config.title = "Spine runtime test";
        Gdx.gl = null;
        Gdx.gl20 = null;
        Gdx.gl30 = null;
        new LwjglApplication(new ApplicationAdapter() {
            @Override
            public void create() {
                appThread = Thread.currentThread();
                try {
                    verify();
                } catch (Throwable t) {
                    failure = t;
                    t.printStackTrace();
                } finally {
                    done.countDown();
                    Gdx.app.exit();
                }
            }
        }, config);
        assertTrue("Spine 运行验证超时", done.await(50, TimeUnit.SECONDS));
        if (appThread != null) appThread.join(5000);
        if (failure != null) throw new AssertionError("Spine 运行验证失败: " + failure, failure);
    }

    private void verify() {
        List<TextureAtlas> atlases = new ArrayList<>();
        List<Texture> textures = new ArrayList<>();
        try {
            SkeletonData data = load(atlases);
            SpineActor actor = new SpineActor(data, new SkeletonRenderer());
            Attachment regionTarget = null, meshTarget = null;
            for (Skin skin : data.getSkins()) {
                for (Skin.SkinEntry entry : skin.getAttachments()) {
                    Attachment a = entry.getAttachment();
                    if (a instanceof RegionAttachment && regionTarget == null) regionTarget = a;
                    if (a instanceof MeshAttachment && meshTarget == null) meshTarget = a;
                }
            }
            assertNotNull("示例 Spine 应包含 RegionAttachment", regionTarget);
            Texture replacement = solid(Color.MAGENTA, textures);
            TextureRegion region = new TextureRegion(replacement);
            int changed = actor.updateAttribute(regionTarget.getName(), region);
            assertTrue("updateAttribute 应命中附件 " + regionTarget.getName(), changed > 0);
            assertSame("RegionAttachment 应换成新贴图", region, ((RegionAttachment) regionTarget).getRegion());
            if (meshTarget != null) {
                assertTrue("MeshAttachment 也应支持替换", actor.updateAttribute(meshTarget.getName(), region) > 0);
                assertSame(region, ((MeshAttachment) meshTarget).getRegion());
            }
            // 兼容带扩展名的写法与路径末段名称
            Texture second = solid(Color.CYAN, textures);
            TextureRegion secondRegion = new TextureRegion(second);
            String raw = regionTarget.getName();
            String leaf = raw.substring(Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1);
            String withExt = leaf.matches("(?i).*\\.(png|jpg|jpeg)") ? leaf : leaf + ".png";
            assertTrue("带扩展名的名称也应命中: " + withExt, actor.updateAttribute(withExt, secondRegion) > 0);
            assertSame(secondRegion, ((RegionAttachment) regionTarget).getRegion());

            // 未命中 / 非法输入返回 0
            assertEquals(0, actor.updateAttribute("__no_such_attachment__", region));
            assertEquals(0, actor.updateAttribute("", region));
            assertEquals(0, actor.updateAttribute((String) null, region));
            assertEquals(0, actor.updateAttribute(regionTarget.getName(), (TextureRegion) null));

            // ActorAttachment 替换：皮肤条目与当前使用旧附件的插槽都应更新
            SkeletonData data2 = load(atlases);
            SpineActor actor2 = new SpineActor(data2, new SkeletonRenderer());
            Skeleton skeleton = actor2.getSkeleton();
            skeleton.setToSetupPose();
            Attachment setupTarget = null;
            Slot usingSlot = null;
            for (Slot slot : skeleton.getSlots()) {
                Attachment a = slot.getAttachment();
                if (a instanceof RegionAttachment || a instanceof MeshAttachment) {
                    setupTarget = a;
                    usingSlot = slot;
                    break;
                }
            }
            assertNotNull("示例 Spine 应有默认显示的附件", setupTarget);
            ActorAttachment actorAttachment = new ActorAttachment("custom-ui");
            actorAttachment.setActor(new Actor());
            assertTrue("ActorAttachment 替换应命中", actor2.updateAttribute(setupTarget.getName(), actorAttachment) > 0);
            assertSame("当前插槽应立即换成 ActorAttachment", actorAttachment, usingSlot.getAttachment());
            boolean skinUpdated = false;
            for (Skin skin : data2.getSkins())
                for (Skin.SkinEntry entry : skin.getAttachments())
                    if (entry.getAttachment() == actorAttachment) skinUpdated = true;
            assertTrue("皮肤条目也应换成 ActorAttachment", skinUpdated);

            // SpineReadAttribute：绑定属性、重复 startAnimation 不叠加 Action、缺失骨骼/插槽明确报错
            SkeletonData data3 = load(atlases);
            SpineActor actor3 = new SpineActor(data3, new SkeletonRenderer());
            Skeleton sk = actor3.getSkeleton();
            Bone bone = sk.getBones().first();
            Slot slot = sk.getSlots().first();
            String boneName = bone.getData().getName();
            String slotName = slot.getData().getName();
            Actor follower = new Actor();
            SpineReadAttribute reader = new SpineReadAttribute(follower, actor3);
            try {
                reader.setScale("__missing_bone__");
                fail("缺失骨骼应报错");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("__missing_bone__"));
            }
            try {
                reader.setColor("__missing_slot__");
                fail("缺失插槽应报错");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("__missing_slot__"));
            }
            reader.setScale(boneName, follower);
            reader.setColor(slotName, follower);
            reader.setRotation(boneName, follower);
            reader.setTrans(12f, 34f, boneName, follower);
            reader.startAnimation("1", true);
            assertEquals("首次 startAnimation 应添加一个读取控制器", 1, follower.getActions().size);
            reader.startAnimation("2", true);
            assertEquals("重复 startAnimation 不应叠加控制器", 1, follower.getActions().size);

            actor3.getAnimaState().update(0.25f);
            actor3.getAnimaState().apply(sk);
            sk.updateWorldTransform(Skeleton.Physics.reset);
            follower.act(0.1f);
            assertEquals("缩放跟随骨骼", bone.getScaleX(), follower.getScaleX(), 0.0001f);
            assertEquals("颜色跟随插槽", slot.getColor(), follower.getColor());
            assertEquals("旋转跟随骨骼世界角度", bone.getWorldRotationX(), follower.getRotation(), 0.001f);
            assertEquals("位置跟随骨骼世界坐标", 12f + bone.getWorldX(), follower.getX(Align.center), 0.01f);

            // SpineReadAttribute 中也能直接替换附件贴图
            Attachment thirdTarget = null;
            for (Skin skin : data3.getSkins())
                for (Skin.SkinEntry entry : skin.getAttachments())
                    if (entry.getAttachment() instanceof RegionAttachment) {
                        thirdTarget = entry.getAttachment();
                        break;
                    }
            assertNotNull("示例 Spine 应包含可替换贴图附件", thirdTarget);
            Texture third = solid(Color.YELLOW, textures);
            assertTrue("SpineReadAttribute.updateAttribute 可替换贴图",
                    reader.updateAttribute(thirdTarget.getName(), new TextureRegion(third)) > 0);
            assertSame(((RegionAttachment) thirdTarget).getRegion().getTexture(), third);

            reader.stop();
            assertEquals("stop 后应移除读取控制器", 0, follower.getActions().size);
            assertFalse(follower.getActions().size > 0);
        } finally {
            for (Texture texture : textures) texture.dispose();
            for (TextureAtlas atlas : atlases) atlas.dispose();
        }
    }

    private SkeletonData load(List<TextureAtlas> atlases) {
        TextureAtlas atlas = new TextureAtlas(new FileHandle(spineAtlas.toFile()));
        atlases.add(atlas);
        return new SkeletonJson(new AtlasAttachmentLoader(atlas)).readSkeletonData(new FileHandle(spineJson.toFile()));
    }

    private static Texture solid(Color color, List<Texture> textures) {
        Pixmap pixmap = new Pixmap(16, 12, Pixmap.Format.RGBA8888);
        pixmap.setColor(color);
        pixmap.fill();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        textures.add(texture);
        return texture;
    }
}
