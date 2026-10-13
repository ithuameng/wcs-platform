package com.warehouse.wcs.strategy.sdk;

import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 策略包注册器 — Jar 级别插件加载器。
 *
 * <p>扫描 {@code plugins/} 目录下的 Jar 文件，使用独立的 {@link URLClassLoader} 加载，
 * 查找标注了 {@link StrategyMetadata} 并实现了 {@link OrchestrationStrategy} 的类。
 *
 * <p>使用方式：
 * <pre>{@code
 *  StrategyPackRegistrar registrar = new StrategyPackRegistrar();
 *  List<OrchestrationStrategy> plugins = registrar.scanAndLoad("plugins");
 * }</pre>
 *
 * <p>第三方只需将策略 Jar 放入 plugins/ 目录，无需重启即可在下次扫描时被自动发现。
 */
public class StrategyPackRegistrar {

    private static final Logger log = LoggerFactory.getLogger(StrategyPackRegistrar.class);

    /** 已加载的 Jar → ClassLoader 映射，用于后续热卸载 */
    private final Map<String, URLClassLoader> loadedPackClassLoaders = new ConcurrentHashMap<>();

    /** Jar 绝对路径 → 该 Jar 中加载出的策略名，用于按 Jar 精准卸载 */
    private final Map<String, List<String>> jarStrategyNames = new ConcurrentHashMap<>();

    /**
     * 扫描指定目录下的所有 .jar 文件，加载其中的 {@link OrchestrationStrategy} 实现。
     *
     * @param pluginDir 插件目录路径（默认为 classpath 根下的 "plugins/" 或绝对路径）
     * @return 发现的策略实例列表
     */
    public List<OrchestrationStrategy> scanAndLoad(String pluginDir) {
        if (pluginDir == null || pluginDir.trim().isEmpty()) {
            pluginDir = resolvePluginDir();
        }

        Path dir = Paths.get(pluginDir);
        if (!Files.isDirectory(dir)) {
            log.debug("插件目录不存在或不是目录: {}，跳过扫描", pluginDir);
            return Collections.emptyList();
        }

        List<OrchestrationStrategy> discovered = new ArrayList<>();

        try {
            File[] jars = dir.toFile().listFiles((f, name) -> name.toLowerCase().endsWith(".jar"));
            if (jars == null || jars.length == 0) {
                log.debug("插件目录 {} 中无 jar 文件", pluginDir);
                return Collections.emptyList();
            }

            for (File jar : jars) {
                List<OrchestrationStrategy> loaded = loadFromJar(jar);
                discovered.addAll(loaded);
            }
        } catch (Exception e) {
            log.error("扫描插件目录失败: {}", pluginDir, e);
        }

        log.info("StrategyPackRegistrar 扫描完成: 目录={}, 发现 {} 个插件策略",
                pluginDir, discovered.size());
        return discovered;
    }

    /**
     * 从单个 Jar 文件中加载策略类。
     * 若该 Jar 已被加载过，会先卸载旧 ClassLoader（支持热替换，避免 Windows 上 Jar 文件被占用）。
     *
     * @return 加载出的策略实例列表（可能为空，表示 Jar 中没有合法策略类）
     */
    public List<OrchestrationStrategy> loadFromJar(File jarFile) {
        List<OrchestrationStrategy> strategies = new ArrayList<>();
        String jarPath = jarFile.getAbsolutePath();

        // 若已加载过同名 Jar，先卸载旧 ClassLoader，释放文件句柄
        unload(jarPath);

        URLClassLoader classLoader = null;
        try {
            classLoader = new URLClassLoader(
                    new URL[]{jarFile.toURI().toURL()},
                    OrchestrationStrategy.class.getClassLoader()
            );
            loadedPackClassLoaders.put(jarPath, classLoader);

            List<String> jarStrategyNamesOfThisJar = new ArrayList<>();
            List<String> candidateClasses = scanJarForStrategyClasses(jarFile);
            for (String className : candidateClasses) {
                try {
                    Class<?> clazz = classLoader.loadClass(className);

                    // 必须实现了 OrchestrationStrategy 接口
                    if (!OrchestrationStrategy.class.isAssignableFrom(clazz)) {
                        log.debug("类 {} 未实现 OrchestrationStrategy，跳过", className);
                        continue;
                    }

                    // 检查是否有 @StrategyMetadata 注解
                    StrategyMetadata metadata = clazz.getAnnotation(StrategyMetadata.class);
                    if (metadata == null) {
                        log.warn("类 {} 缺少 @StrategyMetadata 注解，跳过", className);
                        continue;
                    }

                    OrchestrationStrategy instance = (OrchestrationStrategy) clazz.getDeclaredConstructor().newInstance();
                    String strategyName = getStrategyName(clazz, metadata);
                    jarStrategyNamesOfThisJar.add(strategyName);
                    strategies.add(instance);
                    log.info("从插件 Jar 加载策略: {} (类={}, jar={})",
                            strategyName, className, jarFile.getName());

                } catch (NoSuchMethodException e) {
                    log.error("策略类 {} 缺少无参构造器，跳过加载", className, e);
                } catch (Exception e) {
                    log.error("加载策略类 {} 失败", className, e);
                }
            }
            jarStrategyNames.put(jarPath, jarStrategyNamesOfThisJar);
        } catch (Exception e) {
            log.error("从 Jar {} 加载策略失败", jarFile.getName(), e);
        }

        if (strategies.isEmpty() && classLoader != null) {
            // Jar 中没有任何合法策略，主动卸载避免句柄占用
            unload(jarPath);
        }

        return strategies;
    }

    /**
     * 获取某个 Jar 中已加载出的策略名列表。
     */
    public List<String> getStrategiesByJar(String jarPath) {
        List<String> names = jarStrategyNames.get(jarPath);
        return names != null ? Collections.unmodifiableList(names) : Collections.emptyList();
    }

    /**
     * 获取当前已加载的所有 Jar 绝对路径。
     */
    public Set<String> listLoadedJars() {
        return Collections.unmodifiableSet(loadedPackClassLoaders.keySet());
    }

    /**
     * 卸载全部插件 ClassLoader，清空加载记录。
     */
    public void unloadAll() {
        List<String> paths = new ArrayList<>(loadedPackClassLoaders.keySet());
        for (String path : paths) {
            unload(path);
        }
    }

    /**
     * 扫描 Jar 中所有 .class 文件，筛选出标注了 {@link StrategyMetadata} 的候选类。
     */
    private List<String> scanJarForStrategyClasses(File jarFile) throws IOException {
        List<String> candidates = new ArrayList<>();
        try (JarFile jar = new JarFile(jarFile)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) continue;

                // 转为类名
                String className = name
                        .replace('/', '.')
                        .replace('\\', '.')
                        .replace(".class", "");
                candidates.add(className);
            }
        }
        return candidates;
    }

    /**
     * 获取最终策略名称：优先取 {@code name} 字段，为空则取类的 simpleName。
     */
    private String getStrategyName(Class<?> clazz, StrategyMetadata metadata) {
        if (metadata != null && !metadata.name().isEmpty()) {
            return metadata.name();
        }
        return clazz.getSimpleName();
    }

    /**
     * 解析默认插件目录：优先取系统属性 "wcs.plugins.dir"，否则取 classpath 下的 "plugins/"。
     */
    public String resolvePluginDir() {
        String sysProp = System.getProperty("wcs.plugins.dir");
        if (sysProp != null && !sysProp.trim().isEmpty()) {
            return sysProp;
        }
        // 兜底：取当前工作目录下的 plugins/
        return Paths.get("").toAbsolutePath().resolve("plugins").toString();
    }

    /**
     * 卸载指定 Jar 的 ClassLoader，释放资源。
     */
    public void unload(String jarPath) {
        jarStrategyNames.remove(jarPath);
        URLClassLoader cl = loadedPackClassLoaders.remove(jarPath);
        if (cl != null) {
            try {
                cl.close();
                log.info("已卸载插件 ClassLoader: {}", jarPath);
            } catch (IOException e) {
                log.warn("卸载插件 ClassLoader 失败: {}", jarPath, e);
            }
        }
    }

    /** 获取当前已加载的插件数量 */
    public int getLoadedPackCount() {
        return loadedPackClassLoaders.size();
    }
}
