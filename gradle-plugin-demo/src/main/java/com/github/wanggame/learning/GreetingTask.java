package com.github.wanggame.learning;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 输入和输出声明让 Gradle 判断是否需要重新执行任务。 */
public abstract class GreetingTask extends DefaultTask {
    @Input
    public abstract Property<String> getRecipient();

    @Input
    public abstract Property<String> getMessage();

    @OutputFile
    public abstract RegularFileProperty getOutputFile();

    // 只有执行任务时才写文件，配置阶段不会写文件。
    @TaskAction
    public void greet() throws IOException {
        String greeting = getMessage().get() + ", " + getRecipient().get() + "!";
        Path output = getOutputFile().get().getAsFile().toPath();
        Files.createDirectories(output.getParent());
        Files.write(output, (greeting + "\n").getBytes(StandardCharsets.UTF_8));
        getLogger().lifecycle(greeting);
        getLogger().lifecycle("Generated: {}", output);
    }
}
