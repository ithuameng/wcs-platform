package com.example.strategy;

import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import com.warehouse.wcs.strategy.sdk.StrategyPackRegistrar;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 插件加载链路测试：验证本策略 Jar 能被平台的 {@link StrategyPackRegistrar} 动态加载。
 *
 * <p>模拟前端上传场景：把编译产物打成 Jar 放入 plugins/ 目录，
 * 由 StrategyPackRegistrar 扫描并识别出 {@link TemplateInboundStrategy}。
 */
class PluginLoadingTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("StrategyPackRegistrar 可动态加载本插件 Jar 中的策略")
    void registrar_loadsPluginJar() throws Exception {
        // 1. 将 target/classes 下的策略类打成插件 Jar（模拟第三方 mvn package 产物）
        Path classesDir = Paths.get("target/classes/com/example/strategy");
        assertThat(Files.isDirectory(classesDir)).as("target/classes 存在").isTrue();

        Path pluginDir = tempDir.resolve("plugins");
        Files.createDirectories(pluginDir);
        Path jarFile = pluginDir.resolve("wcs-strategy-template.jar");

        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jarFile))) {
            try (java.util.stream.Stream<Path> stream = Files.list(classesDir)) {
                for (Path cls : (Iterable<Path>) stream::iterator) {
                    if (!cls.getFileName().toString().endsWith(".class")) continue;
                    String entryName = "com/example/strategy/" + cls.getFileName();
                    jos.putNextEntry(new JarEntry(entryName));
                    Files.copy(cls, jos);
                    jos.closeEntry();
                }
            }
        }

        // 2. 用平台的插件加载器扫描该目录（等价于前端上传后触发加载）
        StrategyPackRegistrar registrar = new StrategyPackRegistrar();
        List<OrchestrationStrategy> loaded = registrar.scanAndLoad(pluginDir.toString());

        // 3. 校验：识别出且实例为 TemplateInboundStrategy
        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0)).isInstanceOf(TemplateInboundStrategy.class);

        // 4. 校验可卸载（热更新/删除的基础能力）
        File jar = jarFile.toFile();
        registrar.unload(jar.getAbsolutePath());
        assertThat(registrar.getLoadedPackCount()).isZero();
    }
}
