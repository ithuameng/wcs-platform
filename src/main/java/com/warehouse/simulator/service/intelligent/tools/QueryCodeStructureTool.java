package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/**
 * query_code_structure 工具实现类
 * <p>
 * 让 AI 能够探索项目代码结构：
 * <ul>
 *   <li><b>tree</b>：查看 src/ 下目录树，了解项目模块组织</li>
 *   <li><b>list</b>：列出指定包/目录下的所有文件</li>
 *   <li><b>class_info</b>：解析 Java 源文件，返回包名、继承关系、注解、方法签名摘要</li>
 * </ul>
 */
@Component
public class QueryCodeStructureTool implements AiTool {

    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryCodeStructureTool.class);

    private static final Set<String> IGNORE_DIRS = new HashSet<>(Arrays.asList(
            "target", ".git", "node_modules", ".idea", "logs", ".codebuddy", "__pycache__"
    ));

    public QueryCodeStructureTool(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_code_structure", this::execute);
        log.info("[QueryCodeStructureTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_code_structure";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_code_structure");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_code_structure");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String action = args.getStr("action", "tree");
            String path = args.getStr("path", "");
            int depth = args.getInt("depth", 3);
            int limit = args.getInt("limit", 30);

            Path projectRoot = resolveProjectRoot();
            Path srcDir = projectRoot.resolve("src");

            JSONObject resp = new JSONObject();
            resp.set("action", action);

            switch (action) {
                case "tree":
                    if (path.isEmpty()) path = "main/java";
                    Path treeRoot = resolvePath(srcDir, path);
                    resp.set("tree", buildTree(treeRoot, srcDir, depth, limit));
                    resp.set("root", srcDir.relativize(treeRoot).toString().replace('\\', '/'));
                    break;

                case "list":
                    if (path.isEmpty()) path = "main/java/com/warehouse/simulator";
                    Path listRoot = resolvePath(srcDir, path);
                    resp.set("files", listFiles(listRoot, srcDir, limit));
                    resp.set("directory", srcDir.relativize(listRoot).toString().replace('\\', '/'));
                    break;

                case "class_info":
                    if (path.isEmpty()) {
                        return "{\"error\": \"class_info 操作需要指定完整类名(如 com.warehouse.simulator.service.task.StepExecutor)\"}";
                    }
                    resp.set("classInfo", extractClassInfo(srcDir, path));
                    break;

                default:
                    return "{\"error\": \"不支持的操作: " + action + "，支持 tree/list/class_info\"}";
            }

            return resp.toString();

        } catch (Exception e) {
            log.error("[query_code_structure] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }

    // ==================== tree ====================

    private JSONObject buildTree(Path root, Path srcDir, int maxDepth, int limit) {
        JSONObject tree = new JSONObject();
        tree.set("name", root.getFileName().toString());
        tree.set("type", "directory");

        JSONArray children = new JSONArray();
        tree.set("children", children);

        buildTreeRecursive(root, children, srcDir, 0, maxDepth, new int[]{0}, limit);
        return tree;
    }

    private void buildTreeRecursive(Path dir, JSONArray parentChildren, Path srcDir,
                                     int currentDepth, int maxDepth, int[] count, int limit) {
        if (currentDepth > maxDepth || count[0] >= limit) return;

        File[] files = dir.toFile().listFiles();
        if (files == null) return;

        // 目录优先，文件其次
        Arrays.sort(files, (a, b) -> {
            if (a.isDirectory() && !b.isDirectory()) return -1;
            if (!a.isDirectory() && b.isDirectory()) return 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });

        for (File file : files) {
            if (count[0] >= limit) return;
            String name = file.getName();
            if (IGNORE_DIRS.contains(name)) continue;
            if (name.startsWith(".")) continue;

            if (file.isDirectory()) {
                JSONObject child = new JSONObject();
                child.set("name", name);
                child.set("type", "directory");
                JSONArray subChildren = new JSONArray();
                buildTreeRecursive(file.toPath(), subChildren, srcDir, currentDepth + 1, maxDepth, count, limit);
                if (!subChildren.isEmpty() || currentDepth < maxDepth) {
                    child.set("children", subChildren);
                }
                parentChildren.add(child);
                count[0]++;
            } else {
                JSONObject child = new JSONObject();
                child.set("name", name);
                child.set("type", "file");
                parentChildren.add(child);
                count[0]++;
            }
        }
    }

    // ==================== list ====================

    private JSONArray listFiles(Path dir, Path srcDir, int limit) {
        JSONArray result = new JSONArray();
        File[] files = dir.toFile().listFiles();
        if (files == null) return result;

        Arrays.sort(files, (a, b) -> {
            if (a.isDirectory() && !b.isDirectory()) return -1;
            if (!a.isDirectory() && b.isDirectory()) return 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });

        int count = 0;
        for (File file : files) {
            if (count >= limit) break;
            JSONObject item = new JSONObject();
            item.set("name", file.getName());
            item.set("type", file.isDirectory() ? "directory" : "file");
            if (file.isFile()) {
                String ext = getExtension(file.getName());
                item.set("ext", ext);
            }
            item.set("path", srcDir.relativize(file.toPath()).toString().replace('\\', '/'));
            result.add(item);
            count++;
        }
        return result;
    }

    // ==================== class_info ====================

    private JSONObject extractClassInfo(Path srcDir, String fullClassName) throws IOException {
        // 将类名转为文件路径：com.warehouse.simulator.service.task.StepExecutor → main/java/com/warehouse/simulator/service/task/StepExecutor.java
        String filePath = "main/java/" + fullClassName.replace('.', '/') + ".java";
        Path javaFile = srcDir.resolve(filePath);

        JSONObject info = new JSONObject();
        info.set("className", fullClassName);

        if (!Files.exists(javaFile)) {
            info.set("error", "文件不存在: " + filePath);
            return info;
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(javaFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            info.set("error", "无法读取文件: " + e.getMessage());
            return info;
        }

        // 解析类信息
        String packageName = "";
        String className = "";
        String extendsClass = null;
        List<String> implementsList = new ArrayList<>();
        List<String> annotations = new ArrayList<>();
        List<JSONObject> methods = new ArrayList<>();
        List<JSONObject> fields = new ArrayList<>();
        boolean isInterface = false;
        boolean isAbstract = false;

        boolean inClass = false;
        StringBuilder classAnnotation = null;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();

            // 跳过空行、注释、import
            if (line.isEmpty()) continue;
            if (line.startsWith("//")) continue;
            if (line.startsWith("/*") || line.startsWith("*")) continue;
            if (line.startsWith("import ")) continue;

            // 包名
            if (line.startsWith("package ")) {
                packageName = line.replace("package ", "").replace(";", "").trim();
                continue;
            }

            // 收集类级别注解（在 class/interface 声明之前的注解）
            if (line.startsWith("@")) {
                String anno = line.startsWith("@SuppressWarnings") ? "@SuppressWarnings" : line.split("[(\\s]")[0];
                if (!inClass) {
                    annotations.add(line);
                }
                // 方法注解处理在方法解析中
                continue;
            }

            // 类/接口声明
            if (line.contains(" class ") || line.contains(" interface ") || line.contains(" @interface ")) {
                inClass = true;
                if (line.contains(" interface ") || line.contains(" @interface ")) {
                    isInterface = true;
                }
                if (line.contains("abstract class ")) {
                    isAbstract = true;
                }

                // 提取类名
                String[] parts = line.split("\\s+");
                for (int p = 0; p < parts.length; p++) {
                    if ("class".equals(parts[p]) || "interface".equals(parts[p])) {
                        if (p + 1 < parts.length) {
                            className = parts[p + 1].replace("{", "").split("<")[0];
                        }
                    }
                }

                // 提取 extends
                if (line.contains("extends ")) {
                    int extIdx = line.indexOf("extends ");
                    String afterExtends = line.substring(extIdx + 8).trim();
                    extendsClass = afterExtends.split("[\\s<{,{]")[0].trim();
                }

                // 提取 implements
                if (line.contains("implements ")) {
                    int implIdx = line.indexOf("implements ");
                    String afterImpl = line.substring(implIdx + 11).trim();
                    String[] implParts = afterImpl.split("[,\\s<{]");
                    for (String impl : implParts) {
                        if (!impl.isEmpty() && !">".equals(impl)) {
                            implementsList.add(impl.trim());
                        }
                    }
                }
                continue;
            }

            // 字段解析（在类内部）
            if (inClass && !line.contains("(") && (line.contains("private ") || line.contains("protected ")
                    || line.contains("public ") || line.contains("static final ")) && !line.contains(" class ")) {
                // 判断是字段声明
                boolean looksLikeField = false;
                for (String kw : new String[]{"String ", "int ", "long ", "boolean ", "double ", "float ",
                        "Map<", "List<", "Set<", "JSONObject ", "JSONArray ", "Atomic", "Path ", "File "}) {
                    if (line.contains(kw) || (kw.contains("<") && line.contains(kw.substring(0, kw.indexOf('<'))))) {
                        looksLikeField = true;
                        break;
                    }
                }
                if (looksLikeField) {
                    String cleanLine = line.replace(";", "").trim();
                    // 截断到80字符
                    if (cleanLine.length() > 120) cleanLine = cleanLine.substring(0, 120) + "...";
                    JSONObject fieldObj = new JSONObject();
                    fieldObj.set("declaration", cleanLine);
                    fieldObj.set("line", i + 1);
                    fields.add(fieldObj);
                }
                continue;
            }

            // 方法解析
            if (inClass && (line.contains("(") && line.contains(")"))
                    && (line.contains("public ") || line.contains("protected ") || line.contains("private ")
                    || line.startsWith("default ") || line.startsWith("static "))) {

                // 收集前面的方法注解
                List<String> methodAnno = new ArrayList<>();
                for (int j = i - 1; j >= 0 && j >= i - 3; j--) {
                    String prev = lines.get(j).trim();
                    if (prev.startsWith("@Override") || prev.startsWith("@Deprecated")
                            || prev.startsWith("@SuppressWarnings") || prev.startsWith("@PostConstruct")
                            || prev.startsWith("@Bean") || prev.startsWith("@EventListener")
                            || prev.startsWith("@Scheduled") || prev.startsWith("@Transactional")
                            || prev.startsWith("@Async")) {
                        methodAnno.add(0, prev);
                    } else if (!prev.startsWith("@")) {
                        break;
                    }
                }

                String methodSig = line.trim();
                // 截断方法签名
                if (methodSig.length() > 200) methodSig = methodSig.substring(0, 200) + "...";

                JSONObject methodObj = new JSONObject();
                methodObj.set("signature", methodSig);
                methodObj.set("line", i + 1);
                if (!methodAnno.isEmpty()) {
                    methodObj.set("annotations", new JSONArray(methodAnno));
                }
                methods.add(methodObj);
            }
        }

        // 组装结果
        info.set("package", packageName);
        info.set("simpleName", className);
        info.set("isInterface", isInterface);
        info.set("isAbstract", isAbstract);
        if (extendsClass != null) info.set("extends", extendsClass);
        if (!implementsList.isEmpty()) info.set("implements", new JSONArray(implementsList));
        if (!annotations.isEmpty()) info.set("classAnnotations", new JSONArray(annotations));
        info.set("methodCount", methods.size());
        info.set("fieldCount", fields.size());

        if (methods.size() > 20) {
            info.set("methods", new JSONArray(methods.subList(0, 20)));
            info.set("methodsTruncated", true);
        } else {
            info.set("methods", new JSONArray(methods));
        }

        if (fields.size() > 30) {
            info.set("fields", new JSONArray(fields.subList(0, 30)));
            info.set("fieldsTruncated", true);
        } else {
            info.set("fields", new JSONArray(fields));
        }

        info.set("totalLines", lines.size());
        info.set("filePath", srcDir.relativize(javaFile).toString().replace('\\', '/'));

        return info;
    }

    // ==================== 辅助方法 ====================

    private Path resolveProjectRoot() {
        String userDir = System.getProperty("user.dir");
        Path path = Paths.get(userDir);
        if (path.getFileName() != null && "target".equals(path.getFileName().toString())) {
            path = path.getParent();
        }
        return path;
    }

    private Path resolvePath(Path srcDir, String relativePath) {
        Path resolved = srcDir.resolve(relativePath.replace('/', FileSystems.getDefault().getSeparator().charAt(0)));
        if (Files.exists(resolved)) return resolved;
        // 尝试去掉 src/ 前缀
        if (relativePath.startsWith("src/")) {
            resolved = srcDir.getParent().resolve(relativePath);
            if (Files.exists(resolved)) return resolved;
        }
        return resolved;
    }

    private String getExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(dot + 1) : "";
    }
}
