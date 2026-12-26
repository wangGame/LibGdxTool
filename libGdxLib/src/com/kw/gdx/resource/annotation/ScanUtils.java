package com.kw.gdx.resource.annotation;

import com.joker.discover.ClassScanner;
import com.kw.gdx.resource.AssetRes;

import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.Set;

/** 注解扫描。 */
public class ScanUtils {

    /** 扫描指定包下带目标注解的类，并实例化调用 loadRes。 */
    public static void scanAndLoad(String packageName, Class<? extends Annotation> clazz) {
        for (Class<?> aClass : scanAndGet(packageName, clazz)) {
            try {
                AssetRes assetRes = (AssetRes) aClass.getDeclaredConstructor().newInstance();
                assetRes.loadRes();
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Cannot load resource from " + aClass.getName(), e);
            }
        }
    }

    /** 扫描指定包下带目标注解的类并返回，不执行加载。 */
    public static Set<Class<?>> scanAndGet(String packageName, Class<? extends Annotation> clazz) {
        Set<Class<?>> result = new LinkedHashSet<Class<?>>();
        for (String name : ClassScanner.scan(packageName)) {
            try {
                Class<?> aClass = ClassScanner.loadClass(name);
                if (aClass.isAnnotationPresent(clazz)) {
                    result.add(aClass);
                }
            } catch (ClassNotFoundException e) {
                throw new RuntimeException("Cannot load class " + name, e);
            }
        }
        return result;
    }
}
