package com.warehouse.simulator.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将 AGV 调度 AI 助手的 Markdown 回复转为精美 HTML，
 * 供 JavaFX WebView 渲染。
 * <p>
 * 支持：标题 / 粗斜体 / 删除线 / 行内代码 / 代码块 / 表格 /
 * 无序/有序列表 / 引用块 / 水平线 / 链接 / 图片 / 纯文本段落。
 */
public class MarkdownToHtmlConverter {

    // ════════════════════════════════════════════════════════════
    // 调色板（与 AiChatPanel 深空暗蓝科技风保持一致）
    // ════════════════════════════════════════════════════════════
    private static final String BG         = "#0f1422";
    private static final String TEXT       = "#d4ddf0";
    private static final String TEXT_MUTED = "#7a90b8";
    private static final String ACCENT     = "#6399ff";
    private static final String GREEN      = "#34d399";
    private static final String RED        = "#f87171";
    private static final String AMBER      = "#fbbf24";
    private static final String CODE_BG    = "#060d1a";
    private static final String CODE_BD    = "#1a2845";
    private static final String TABLE_HDR  = "#111d36";
    private static final String TABLE_ROW0 = "#0d152a";
    private static final String TABLE_ROW1 = "#0b1224";
    private static final String TABLE_BD   = "#1a2a48";
    private static final String QUOTE_BG   = "#0e1528";
    private static final String QUOTE_BAR  = "#6399ff";
    private static final String HR_COLOR   = "#1e3050";
    private static final String LINK       = "#7aadff";

    /**
     * 将 Markdown 文本转为完整 HTML 页面。
     */
    public static String toHtml(String markdown) {
        if (markdown == null || markdown.isEmpty()) return wrap("");

        // 先清除 LLM 回复中可能混入的 emoji/特殊符号（JDK 8 WebView 无法渲染）
        String filtered = stripEmoji(markdown);
        String normalized = filtered.replace("\r\n", "\n").replace("\r", "\n");

        // 按空行分块（代码块保持完整）
        List<String> blocks = splitBlocks(normalized);

        StringBuilder body = new StringBuilder();
        for (String block : blocks) {
            body.append(renderBlock(block));
        }

        return wrap(body.toString());
    }

    /**
     * 清除 LLM 回复中的 emoji 和高位 Unicode（JDK 8 WebView 无字体导致 � ）
     * 移除：代理对(emoji主区)、杂项符号、装饰符、几何形状
     * 保留：汉字/假名/韩文/拉丁/数字/标点/空格
     */
    private static String stripEmoji(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // 跳过高位代理（BMP外 emoji，JDK8 WebView 不支持）
            if (Character.isHighSurrogate(c) || Character.isLowSurrogate(c)) continue;
            // 跳过变体选择符
            if (c == '\uFE0F' || c == '\u200D') continue;
            // 跳过 emoji/符号区间
            if (c >= '\u2300' && c <= '\u27BF') continue;   // 杂项技术+符号+装饰
            if (c >= '\u2B50' && c <= '\u2B55') continue;   // 星标等
            if (c >= '\uFE00' && c <= '\uFE0F') continue;   // 变体选择符区间
            if (c >= '\uE000' && c <= '\uF8FF') continue;   // 私用区
            // 跳过已替换字符标记
            if (c == '\uFFFD') continue;
            sb.append(c);
        }
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    // 块级拆分
    // ════════════════════════════════════════════════════════════

    private static List<String> splitBlocks(String text) {
        List<String> blocks = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inFence = false;

        for (String line : text.split("\n", -1)) {
            if (line.trim().startsWith("```")) {
                if (!inFence) {
                    flush(sb, blocks);
                    sb.append(line).append("\n");
                    inFence = true;
                } else {
                    sb.append(line);
                    flush(sb, blocks);
                    inFence = false;
                }
            } else if (inFence) {
                sb.append(line).append("\n");
            } else if (line.trim().isEmpty() && sb.length() > 0) {
                flush(sb, blocks);
            } else {
                sb.append(line).append("\n");
            }
        }
        flush(sb, blocks);
        return blocks;
    }

    private static void flush(StringBuilder sb, List<String> blocks) {
        String t = sb.toString().trim();
        if (!t.isEmpty()) blocks.add(t);
        sb.setLength(0);
    }

    // ════════════════════════════════════════════════════════════
    // 块级渲染
    // ════════════════════════════════════════════════════════════

    private static String renderBlock(String block) {
        // 代码块
        if (block.startsWith("```")) return renderCodeBlock(block);
        // 纯表格（整块都是表格）
        if (isTable(block)) return renderTable(block);
        // 混有表格的段落 —— 拆分出表格单独渲染
        String[] lines = block.split("\n");
        int sepIdx = findTableSeparator(lines);
        if (sepIdx >= 0) {
            return renderMixedWithTable(lines, sepIdx);
        }
        // 标题（块级）：检测第一行是否为标题（而非用 matches 检测整块）
        String cl = cleanLine(block);
        if (isFirstLineHeading(cl)) {
            int nl = cl.indexOf('\n');
            if (nl < 0) return renderHeadingLine(cl);               // 单行标题
            String heading = renderHeadingLine(cl.substring(0, nl)); // 第一行标题
            return heading + renderBlock(cl.substring(nl + 1));      // 剩余递归
        }
        // 水平线
        if (block.equals("---") || block.equals("***") || block.equals("___")) return "<hr>";
        // 引用块
        if (block.startsWith("> ")) return renderBlockquote(block);
        // 列表
        if (block.startsWith("- ") || block.startsWith("* "))
            return renderList(block, false);
        if (block.matches("^\\d+\\.\\s.*"))
            return renderList(block, true);
        // 检查块内是否混有标题行（如「开头文字\n### 标题」）
        if (block.contains("\n#")) {
            return renderBlockWithInlineHeadings(lines);
        }
        // 默认：段落
        return "<p>" + inline(block) + "</p>";
    }

    /** 判断块的第一行是否为标题 */
    private static boolean isFirstLineHeading(String block) {
        if (block == null || block.isEmpty()) return false;
        int nl = block.indexOf('\n');
        String firstLine = nl < 0 ? block : block.substring(0, nl);
        return isHeadingLine(firstLine);
    }

    /**
     * 处理混合块：将内含的 #/##/### 行单独渲染为标题，其余行作为段落。
     */
    private static String renderBlockWithInlineHeadings(String[] lines) {
        StringBuilder sb = new StringBuilder();
        StringBuilder para = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (isHeadingLine(trimmed)) {
                flushPara(sb, para);
                sb.append(renderHeadingLine(trimmed));
            } else {
                if (para.length() > 0) para.append("\n");
                para.append(line);
            }
        }
        flushPara(sb, para);
        return sb.toString();
    }

    private static void flushPara(StringBuilder sb, StringBuilder para) {
        String t = para.toString().trim();
        if (!t.isEmpty()) sb.append("<p>").append(inline(t)).append("</p>");
        para.setLength(0);
    }

    /** 在多行中查找表格分隔行（|---|---），返回行号，找不到返回 -1 */
    private static int findTableSeparator(String[] lines) {
        for (int i = 1; i < lines.length; i++) {
            String t = lines[i].trim();
            // 分隔行模式：|------|------|  或  --- | ---
            if (!t.contains("|") || !t.contains("-")) continue;
            if (t.matches("^\\|?[\\s\\-:]+(\\|[\\s\\-:]+)+\\|?$")) return i;
        }
        return -1;
    }

    /** 渲染一个同时包含文本和表格的混合块 */
    private static String renderMixedWithTable(String[] lines, int sepIdx) {
        int headerIdx = sepIdx - 1;
        // 表格结束位置
        int tableEnd = sepIdx;
        for (int j = sepIdx + 1; j < lines.length; j++) {
            String t = lines[j].trim();
            if (t.contains("|") && !t.startsWith(">") && !t.startsWith("```")
                    && !t.startsWith("- ") && !t.startsWith("* ") && !t.startsWith("#")) {
                tableEnd = j;
            } else {
                break;
            }
        }

        StringBuilder result = new StringBuilder();

        // 表格前文本（含可能的内嵌标题）
        StringBuilder before = new StringBuilder();
        for (int j = 0; j < headerIdx; j++) before.append(lines[j]).append("\n");
        String beforeText = before.toString().trim();
        if (!beforeText.isEmpty()) {
            // 检查前方文本是否是纯标题（如 ### 执行步骤明细单独成行）
            result.append(renderBeforeWithHeadings(beforeText));
        }

        // 检查 headerIdx 行本身是否是标题（如「### 执行步骤明细」后紧跟表格）
        String headerLine = lines[headerIdx].trim();
        if (isHeadingLine(headerLine)) {
            // headerIdx 行是标题，单独渲染，表格从 headerIdx+1 开始
            result.append(renderHeadingLine(headerLine));
            int tableStart = headerIdx + 1;
            if (tableStart <= tableEnd) {
                StringBuilder table = new StringBuilder();
                for (int j = tableStart; j <= tableEnd; j++) table.append(lines[j]).append("\n");
                result.append(renderTable(table.toString().trim()));
            }
        } else {
            // 正常表格
            StringBuilder table = new StringBuilder();
            for (int j = headerIdx; j <= tableEnd; j++) table.append(lines[j]).append("\n");
            result.append(renderTable(table.toString().trim()));
        }

        // 表格后文本（也可能含标题行）
        if (tableEnd < lines.length - 1) {
            StringBuilder after = new StringBuilder();
            for (int j = tableEnd + 1; j < lines.length; j++) after.append(lines[j]).append("\n");
            String t = after.toString().trim();
            if (!t.isEmpty()) result.append(renderBeforeWithHeadings(t));
        }
        return result.toString();
    }

    // 匹配 # / ## / ### 后跟任意空白（含全角空格、NBSP）再接内容的行
    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,3})[\\s\\p{Zs}]*(.+)$");
    // 不可见/格式控制字符正则（零宽空格、BOM、软连字符、方向标记等）
    private static final Pattern INVISIBLE_CHAR = Pattern.compile("[\\u200B-\\u200F\\u2028-\\u202F\\u00AD\\uFEFF\\u2060-\\u2064]+");

    /** 清除行首行尾的不可见 Unicode 字符（trim() 只能去 ASCII 空白） */
    private static String cleanLine(String line) {
        if (line == null || line.isEmpty()) return line;
        String t = line.trim();
        // 去除开头的不可见字符
        while (!t.isEmpty()) {
            char c = t.charAt(0);
            if (isInvisibleChar(c)) t = t.substring(1);
            else break;
        }
        // 去除结尾的不可见字符
        while (!t.isEmpty()) {
            char c = t.charAt(t.length() - 1);
            if (isInvisibleChar(c)) t = t.substring(0, t.length() - 1);
            else break;
        }
        return t;
    }

    private static boolean isInvisibleChar(char c) {
        return c == '\uFEFF' || c == '\u200B' || c == '\u200C' || c == '\u200D'
            || c == '\u200E' || c == '\u200F' || c == '\u00AD'
            || (c >= '\u2060' && c <= '\u2064')
            || (c >= '\u2028' && c <= '\u202F');
    }

    private static boolean isHeadingLine(String line) {
        return HEADING_PATTERN.matcher(cleanLine(line)).matches();
    }

    private static String renderHeadingLine(String line) {
        Matcher m = HEADING_PATTERN.matcher(cleanLine(line));
        if (!m.matches()) return inline(line);
        String hashes = m.group(1);
        String content = m.group(2);
        switch (hashes.length()) {
            case 1: return "<h1>" + inline(content) + "</h1>";
            case 2: return "<h2>" + inline(content) + "</h2>";
            default: return "<h3>" + inline(content) + "</h3>";
        }
    }

    /** 前导文本中可能混有标题行，拆开渲染 */
    private static String renderBeforeWithHeadings(String text) {
        // 单行标题：直接渲染
        if (isHeadingLine(text.trim())) {
            return renderHeadingLine(text.trim());
        }
        if (!text.contains("\n#")) {
            return "<p>" + inline(text) + "</p>";
        }
        // 逐行处理，标题单独渲染
        StringBuilder sb = new StringBuilder();
        StringBuilder para = new StringBuilder();
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (isHeadingLine(t)) {
                if (para.length() > 0) {
                    String p = para.toString().trim();
                    if (!p.isEmpty()) sb.append("<p>").append(inline(p)).append("</p>");
                    para.setLength(0);
                }
                sb.append(renderHeadingLine(t));
            } else {
                if (para.length() > 0) para.append("\n");
                para.append(line);
            }
        }
        String p = para.toString().trim();
        if (!p.isEmpty()) sb.append("<p>").append(inline(p)).append("</p>");
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    // 内联格式（粗体 / 斜体 / 删除线 / 行内代码 / 链接 / 图片）
    // ════════════════════════════════════════════════════════════

    private static String inline(String text) {
        // 先保护行内代码
        List<String> codes = new ArrayList<>();
        Matcher cm = Pattern.compile("`([^`]+)`").matcher(text);
        StringBuffer csb = new StringBuffer();
        while (cm.find()) {
            codes.add(cm.group(1));
            cm.appendReplacement(csb, "\u0000C" + (codes.size() - 1) + "\u0000");
        }
        cm.appendTail(csb);
        text = csb.toString();

        // 图片
        text = text.replaceAll("!\\[([^\\]]*)\\]\\(([^)]+)\\)",
                "<img src=\"$2\" alt=\"$1\" style=\"max-width:100%;border-radius:8px;margin:6px 0;\" />");

        // 链接
        text = text.replaceAll("\\[([^\\]]+)\\]\\(([^)]+)\\)",
                "<a href=\"$2\" target=\"_blank\" style=\"color:" + LINK + ";text-decoration:none;border-bottom:1px solid " + LINK + "40;\">$1</a>");

        // 粗斜体
        text = text.replaceAll("\\*{3}(.+?)\\*{3}", "<strong><em>$1</em></strong>");
        // 粗体
        text = text.replaceAll("\\*{2}(.+?)\\*{2}", "<strong>$1</strong>");
        // 斜体
        text = text.replaceAll("\\*(.+?)\\*", "<em>$1</em>");
        // 删除线
        text = text.replaceAll("~~(.+?)~~", "<del>$1</del>");

        // 恢复行内代码
        for (int i = 0; i < codes.size(); i++) {
            text = text.replace("\u0000C" + i + "\u0000",
                    "<code class=\"inline\">" + escapeHtml(codes.get(i)) + "</code>");
        }

        return text;
    }

    // ════════════════════════════════════════════════════════════
    // 代码块
    // ════════════════════════════════════════════════════════════

    private static String renderCodeBlock(String block) {
        String[] parts = block.split("\n", 2);
        String lang = parts[0].substring(3).trim();
        String code = parts.length > 1 ? parts[1] : "";
        if (code.endsWith("```")) code = code.substring(0, code.length() - 3);
        code = escapeHtml(code.trim());

        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"code-block\">");
        sb.append("<div class=\"code-header\">");
        sb.append("<span class=\"code-dot\"></span>");
        sb.append("<span class=\"code-lang\">").append(lang.isEmpty() ? "code" : escapeHtml(lang)).append("</span>");
        sb.append("<span class=\"code-copy\" onclick=\"navigator.clipboard.writeText(this.dataset.code)\" data-code=\"")
          .append(escapeAttr(code)).append("\">Copy</span>");
        sb.append("</div>");
        sb.append("<pre><code>").append(code).append("</code></pre>");
        sb.append("</div>");
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    // 表格
    // ════════════════════════════════════════════════════════════

    private static boolean isTable(String block) {
        String[] lines = block.split("\n");
        if (lines.length < 3) return false;
        // 第二行必须是分隔行
        if (!lines[1].trim().matches("^\\|[\\s\\-:|]+\\|$")) return false;
        for (String line : lines) {
            if (!line.trim().contains("|")) return false;
        }
        return true;
    }

    private static String renderTable(String block) {
        String[] lines = block.split("\n");
        if (lines.length < 3) return "<p>" + inline(block) + "</p>";

        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"table-wrap\"><table>");

        // 表头
        sb.append("<thead><tr>");
        for (String cell : parseRow(lines[0])) {
            sb.append("<th>").append(inline(cell.trim())).append("</th>");
        }
        sb.append("</tr></thead>");

        // 数据行
        sb.append("<tbody>");
        for (int r = 2; r < lines.length; r++) {
            String[] cells = parseRow(lines[r]);
            sb.append("<tr>");
            for (int c = 0; c < cells.length; c++) {
                String val = cells[c].trim();
                String cls = "";
                if (isSuccess(val)) cls = " class=\"cell-ok\"";
                else if (isFail(val)) cls = " class=\"cell-err\"";
                sb.append("<td").append(cls).append(">").append(inline(val)).append("</td>");
            }
            sb.append("</tr>");
        }
        sb.append("</tbody></table></div>");
        return sb.toString();
    }

    private static String[] parseRow(String line) {
        String t = line.trim();
        if (t.startsWith("|")) t = t.substring(1);
        if (t.endsWith("|")) t = t.substring(0, t.length() - 1);
        return t.split("\\|");
    }

    private static boolean isSuccess(String s) {
        return s.contains("成功") || s.equals("1") || s.equalsIgnoreCase("SUCCESS");
    }

    private static boolean isFail(String s) {
        return s.contains("失败") || s.equals("0") || s.equalsIgnoreCase("FAILED");
    }

    // ════════════════════════════════════════════════════════════
    // 列表
    // ════════════════════════════════════════════════════════════

    private static String renderList(String block, boolean ordered) {
        String[] lines = block.split("\n");
        StringBuilder sb = new StringBuilder();
        sb.append(ordered ? "<ol>" : "<ul>");
        for (String line : lines) {
            String content;
            if (ordered) {
                content = line.replaceAll("^\\d+\\.\\s*", "");
            } else {
                content = line.replaceAll("^[-*]\\s+", "");
            }
            String trimmed = content.trim();
            // 列表项内容本身如果是标题标记，渲染为标题而非列表项
            if (isHeadingLine(trimmed)) {
                sb.append(renderHeadingLine(trimmed));
            } else {
                sb.append("<li>").append(inline(trimmed)).append("</li>");
            }
        }
        sb.append(ordered ? "</ol>" : "</ul>");
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    // 引用块
    // ════════════════════════════════════════════════════════════

    private static String renderBlockquote(String block) {
        String[] lines = block.split("\n");
        StringBuilder content = new StringBuilder();
        for (String line : lines) {
            if (line.startsWith("> ")) content.append(line.substring(2)).append("\n");
            else if (line.startsWith(">")) content.append(line.substring(1)).append("\n");
            else content.append(line).append("\n");
        }
        return "<blockquote>" + inline(content.toString().trim()) + "</blockquote>";
    }

    // ════════════════════════════════════════════════════════════
    // HTML 包装（完整页面 + 内联 CSS）
    // ════════════════════════════════════════════════════════════

    private static String wrap(String body) {
        return "<!DOCTYPE html>\n<html><head><meta charset=\"UTF-8\">\n"
                + "<style>\n"
                + CSS
                + "</style></head>\n"
                + "<body>\n" + body + "\n</body></html>";
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String escapeAttr(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;")
                .replace("'", "&#39;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ════════════════════════════════════════════════════════════
    // 内嵌 CSS（深空暗蓝科技风）
    // ════════════════════════════════════════════════════════════

    private static final String CSS =
        "* { margin:0; padding:0; box-sizing:border-box; }\n"
        + "html, body {\n"
        + "  margin:0; padding:0; height:auto; overflow:hidden;\n"
        + "}\n"
        + "body {\n"
        + "  font-family: -apple-system, 'Microsoft YaHei', 'PingFang SC', sans-serif;\n"
        + "  font-size: 13.5px; line-height: 1.7; color:" + TEXT + ";\n"
        + "  background:" + BG + ";\n"
        + "  -webkit-font-smoothing: antialiased;\n"
        + "}\n"

        // ── 标题 ──
        + "h1 { font-size:19px; font-weight:700; color:#eef3ff; margin:10px 0 6px;"
        + "  padding-left:10px; border-left:3px solid " + ACCENT + "; }\n"
        + "h2 { font-size:16px; font-weight:700; color:#e6ecf8; margin:8px 0 4px;"
        + "  padding-left:8px; border-left:2px solid " + ACCENT + "90; }\n"
        + "h3 { font-size:14px; font-weight:600; color:#cdd8f0; margin:6px 0 2px; }\n"

        // ── 段落 ──
        + "p { margin:6px 0; color:" + TEXT + "; }\n"

        // ── 行内格式 ──
        + "strong { color:#f0f4ff; font-weight:700; }\n"
        + "em { color:#c0d0f0; font-style:italic; }\n"
        + "del { color:#5a7090; text-decoration:line-through; }\n"
        + "code.inline {\n"
        + "  background:" + CODE_BG + "; color:#f0c070;\n"
        + "  padding:1px 6px; border-radius:4px; font-size:12.5px;\n"
        + "  font-family:'Consolas','Monaco','Courier New',monospace;\n"
        + "  border:1px solid " + CODE_BD + ";\n"
        + "}\n"

        // ── 代码块 ──
        + ".code-block {\n"
        + "  background:" + CODE_BG + "; border:1px solid " + CODE_BD + ";\n"
        + "  border-radius:10px; margin:8px 0; overflow:hidden;\n"
        + "  box-shadow: 0 2px 8px rgba(0,0,0,0.35);\n"
        + "}\n"
        + ".code-header {\n"
        + "  display:flex; align-items:center; gap:8px;\n"
        + "  padding:7px 14px; background:#070e1c;\n"
        + "  border-bottom:1px solid " + CODE_BD + ";\n"
        + "}\n"
        + ".code-dot { width:10px; height:10px; border-radius:50%;"
        + "  background:" + RED + "; box-shadow: 16px 0 0 " + AMBER + ", 32px 0 0 " + GREEN + "; }\n"
        + ".code-lang { color:#556688; font-size:11px; font-weight:600;"
        + "  text-transform:uppercase; letter-spacing:0.5px; flex:1; }\n"
        + ".code-copy { color:#445577; font-size:11px; cursor:pointer;"
        + "  padding:2px 8px; border-radius:4px; transition:all .15s; }\n"
        + ".code-copy:hover { background:#1a2845; color:#8899bb; }\n"
        + ".code-block pre {\n"
        + "  padding:12px 16px; margin:0; overflow-x:auto;\n"
        + "  font-family:'Consolas','Monaco','Courier New',monospace;\n"
        + "  font-size:12.5px; line-height:1.65; color:#c9d1d9;\n"
        + "}\n"
        + ".code-block code { font-family:inherit; }\n"

        // ── 表格 ──
        + ".table-wrap { margin:8px 0; overflow-x:auto; border-radius:8px;"
        + "  border:1px solid " + TABLE_BD + "; }\n"
        + "table { width:100%; border-collapse:collapse; font-size:12.5px; }\n"
        + "thead th {\n"
        + "  background:" + TABLE_HDR + "; color:#c9d4f0; font-weight:700;\n"
        + "  padding:9px 14px; text-align:left;\n"
        + "  border-bottom:2px solid " + TABLE_BD + ";\n"
        + "}\n"
        + "tbody td {\n"
        + "  padding:8px 14px; color:#bcc8e0;\n"
        + "  border-bottom:1px solid " + TABLE_BD + "30;\n"
        + "}\n"
        + "tbody tr:nth-child(even) td { background:" + TABLE_ROW0 + "; }\n"
        + "tbody tr:nth-child(odd)  td { background:" + TABLE_ROW1 + "; }\n"
        + "tbody tr:hover td { background:#152042; }\n"
        + "td.cell-ok { color:" + GREEN + "; font-weight:700; }\n"
        + "td.cell-err { color:" + RED + "; font-weight:700; }\n"

        // ── 列表 ──
        + "ul, ol { padding-left:20px; margin:5px 0; }\n"
        + "li { margin:3px 0; color:" + TEXT + "; }\n"
        + "li::marker { color:" + ACCENT + "90; }\n"

        // ── 引用块 ──
        + "blockquote {\n"
        + "  background:" + QUOTE_BG + "; border-left:4px solid " + QUOTE_BAR + ";\n"
        + "  border-radius:0 8px 8px 0; padding:10px 16px; margin:8px 0;\n"
        + "  color:#a0b4d0; font-style:italic;\n"
        + "}\n"

        // ── 水平线 ──
        + "hr { border:none; height:1px; background:" + HR_COLOR + "; margin:10px 0; }\n"

        // ── 图片 ──
        + "img { max-width:100%; border-radius:8px; display:block; margin:6px 0; }\n"

        // ── 链接 ──
        + "a { color:" + LINK + "; text-decoration:none; border-bottom:1px solid " + LINK + "30; }\n"
        + "a:hover { color:#99c0ff; border-bottom-color:#99c0ff; }\n"

        // ── 滚动条 ──
        + "::-webkit-scrollbar { width:5px; height:5px; }\n"
        + "::-webkit-scrollbar-track { background:transparent; }\n"
        + "::-webkit-scrollbar-thumb { background:#1a2845; border-radius:3px; }\n"
        + "::-webkit-scrollbar-thumb:hover { background:#263655; }\n";
}
