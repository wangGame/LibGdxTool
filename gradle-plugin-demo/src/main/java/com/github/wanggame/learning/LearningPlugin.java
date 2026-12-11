package com.github.wanggame.learning;

import org.gradle.api.Plugin;
import org.gradle.api.Project;

/** 插件入口：应用插件时注册 DSL 和任务。 */
public class LearningPlugin implements Plugin<Project> {
    @Override
    public void apply(Project project) {
        LearningExtension extension = project.getExtensions()
                .create("learning", LearningExtension.class);
        extension.getRecipient().convention("Gradle learner");
        extension.getMessage().convention("Hello");

        // register 懒创建任务；连接 Property，而不是此处调用 get() 取值。
        // 因此使用方随后在 learning {} 中修改配置也能生效。
        project.getTasks().register("learningGreeting", GreetingTask.class, task -> {
            task.setGroup("learning");
            task.setDescription("Generate a greeting using the learning plugin.");
            task.getRecipient().convention(extension.getRecipient());
            task.getMessage().convention(extension.getMessage());
            task.getOutputFile().convention(project.getLayout().getBuildDirectory()
                    .file("learning/greeting.txt"));
        });
    }
}
