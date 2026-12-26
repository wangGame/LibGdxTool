package com.kw.gdx.resource.annotation;

import com.kw.gdx.constant.Constant;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface GameInfo {
    float width() default Constant.STDWIDTH;
    float height() default Constant.STDHIGHT;
    int batch() default Constant.SPRITEBATCH;
    int viewportType() default Constant.EXTENDVIEWPORT;
    /** ExtendViewport 最大世界宽，0 表示不限制。 */
    float maxWidth() default 0;
    /** ExtendViewport 最大世界高，0 表示不限制。 */
    float maxHeight() default 0;
}
