package com.github.wanggame.learning;

import org.gradle.api.provider.Property;

/** DSL 配置对象：Gradle 自动提供抽象 Property 的实现。 */
public abstract class LearningExtension {
    public abstract Property<String> getRecipient();
    public abstract Property<String> getMessage();
}
