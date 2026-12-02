package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * EL 文本 ⇄ 编排图 JSON 双向编译器（任务图的可读文本视图）。
 *
 * <p>给「画图即策略」提供一份人可读、可评审、可 diff、可手写的最小文本语法，
 * 与 {@link PlanGraphCompiler} 消费的图 JSON（{@code PlanGraphDefinition}）无损往返。</p>
 *
 * <p>语法（行式，{@code #} 起始为注释，允许空行）：</p>
 * <pre>
 * # 出库搬运
 * strategy CARRY_OUT "出库搬运" {
 *   code CARRY_OUT
 *   direction OUTBOUND
 *   desc "从存储区搬运到出库缓存区"
 *   param AISLE = "A1"
 *
 *   start
 *   guard direction == OUTBOUND &amp;&amp; source.state == HAS_RACK_GOODS else yield
 *   search bind=$target zoneType=OUTBOUND_BUFFER expectState=FREE excludes=$source {
 *     rule ANY
 *     rule SAME_ROW aisle=$aisle rowNo=2
 *     rule DESIGNATED codes=DOCK_01,DOCK_02
 *   }
 *   move CARRY $source -&gt; $target expectFrom=FREE afterFrom=FREE expectTo=FREE afterTo=HAS_RACK maxHeight=2
 *   wait timeout=PT10M onTimeout=SUSPEND device=PLC_01 tag=TAG_01 expect=1 mode=LEVEL
 *   write verify=true device=PLC_01 tag=TAG_02 value=1 pulseMs=100
 *   sub CARRY_SHORT
 *   end
 * }
 * </pre>
 *
 * <p>主链按语句顺序串联（always 边）；守卫（guard）产生 pass/fail 两条出边，fail 指向 END。
 * EL 是线性视图，表达「主路径」。</p>
 */
public final class ElGraphCodec {

    private ElGraphCodec() {
    }

    /** 内置示例，供前端「文本视图」空白时占位/上手参考。 */
    public static String sample() {
        return "# 示例：出库缓存区搬运\n"
                + "strategy SAMPLE_OUT \"示例出库\" {\n"
                + "  code SAMPLE_OUT\n"
                + "  direction OUTBOUND\n"
                + "  desc \"从立库搬到出库缓存位\"\n"
                + "  param AISLE = \"A1\"\n"
                + "\n"
                + "  start\n"
                + "  guard direction == OUTBOUND else yield\n"
                + "  search bind=$target zoneType=OUTBOUND_BUFFER expectState=FREE excludes=$source {\n"
                + "    rule ANY\n"
                + "    rule SAME_ROW aisle=$aisle rowNo=2\n"
                + "  }\n"
                + "  move CARRY $source -> $target expectFrom=HAS_RACK_GOODS afterFrom=FREE expectTo=FREE afterTo=HAS_RACK\n"
                + "  wait timeout=PT10M onTimeout=SUSPEND device=PLC_01 tag=TAG_01 expect=1 mode=LEVEL\n"
                + "  write verify=true device=PLC_01 tag=TAG_02 value=1 pulseMs=100\n"
                + "  end\n"
                + "}\n";
    }

    // ==================================================================
    // EL -> 图 JSON
    // ==================================================================

    public static JSONObject toGraph(String el) {
        if (el == null || el.trim().isEmpty()) {
            throw new IllegalArgumentException("EL 文本为空");
        }
        String[] raw = el.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        List<String> lines = new ArrayList<>();
        for (String r : raw) {
            String s = stripComment(r).trim();
            if (!s.isEmpty()) {
                lines.add(s);
            }
        }
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("EL 文本为空");
        }
        return new Parser(lines).parse();
    }

    private static final class Parser {
        private final List<String> lines;
        private String strategyName = "";
        private String displayName = "";
        private String graphCode = "";
        private String directionCode = "";
        private String description = "";
        private final JSONArray graphParams = new JSONArray();
        /** 语句序列（节点与并行块混合），由 assemble() 转成 nodes/edges */
        private final List<Item> items = new ArrayList<>();
        private int nodeSeq = 0;
        /** END 节点ID（守卫 fail 分支的落点），由 assemble() 填充 */
        private String endId;

        /** 语句项：单个节点 或 一个并行块 */
        private interface Item {
        }

        private static final class NodeItem implements Item {
            final JSONObject node;

            NodeItem(JSONObject node) {
                this.node = node;
            }
        }

        private static final class ParallelItem implements Item {
            final JSONObject fork;
            final JSONObject join;
            final List<List<Item>> branches;

            ParallelItem(JSONObject fork, JSONObject join, List<List<Item>> branches) {
                this.fork = fork;
                this.join = join;
                this.branches = branches;
            }
        }

        Parser(List<String> lines) {
            this.lines = lines;
        }

        JSONObject parse() {
            parseHeader(lines.get(0));
            int[] idx = {1};
            readSequence(idx, items);
            return assemble();
        }

        /**
         * 读取一段语句序列，直到遇到配对的 '}' 或行尾。
         * <p>记录型块（search/wait/write 的多行子项）用 mode 就地消费；
         * 并行块（when { branch { ... } ... }）递归读取为 {@link ParallelItem}。</p>
         */
        private void readSequence(int[] idx, List<Item> sink) {
            String mode = null;
            JSONObject blockParams = null;
            while (idx[0] < lines.size()) {
                String line = lines.get(idx[0]++);
                if ("}".equals(line)) {
                    if (mode != null) {
                        mode = null;
                        blockParams = null;
                        continue;
                    }
                    return;
                }
                boolean opens = line.endsWith("{");
                String body = opens ? line.substring(0, line.length() - 1).trim() : line;
                List<String> tk = tokenize(body);
                if (tk.isEmpty()) {
                    continue;
                }
                String kw = tk.get(0);
                if (mode != null) {
                    handleBlockLine(mode, blockParams, tk, idx[0]);
                    continue;
                }
                if ("when".equals(kw)) {
                    sink.add(readParallel(idx));
                    continue;
                }
                if ("search".equals(kw) || "wait".equals(kw) || "write".equals(kw)) {
                    JSONObject params = "search".equals(kw) ? searchParams(tk)
                            : ("wait".equals(kw) ? waitParams(tk) : writeParams(tk));
                    sink.add(new NodeItem(newNamedNode(nodeTypeOf(kw), labelOf(kw), params)));
                    if (opens) {
                        mode = kw;
                        blockParams = params;
                    }
                } else {
                    JSONObject node = handleRootNode(kw, tk, idx[0]);
                    if (node != null) {
                        sink.add(new NodeItem(node));
                    }
                }
            }
        }

        /** 读取 when { branch { ... } branch { ... } } 并行块（至少两个 branch） */
        private ParallelItem readParallel(int[] idx) {
            JSONObject fork = newNamedNode(PlanGraphCompiler.PARALLEL_FORK, "并行分叉", new JSONObject(true));
            List<List<Item>> branches = new ArrayList<>();
            while (idx[0] < lines.size()) {
                String line = lines.get(idx[0]++);
                if ("}".equals(line)) {
                    break;
                }
                boolean opens = line.endsWith("{");
                List<String> tk = tokenize(opens ? line.substring(0, line.length() - 1).trim() : line);
                if (tk.isEmpty()) {
                    continue;
                }
                if (!"branch".equals(tk.get(0))) {
                    throw new IllegalArgumentException("第 " + idx[0] + " 行：when 块内只允许 branch 子块");
                }
                if (!opens) {
                    throw new IllegalArgumentException("第 " + idx[0] + " 行：branch 必须以 { 开始");
                }
                List<Item> branch = new ArrayList<>();
                readSequence(idx, branch);
                branches.add(branch);
            }
            if (branches.size() < 2) {
                throw new IllegalArgumentException("when 并行块至少需要 2 个 branch 子块");
            }
            JSONObject join = newNamedNode(PlanGraphCompiler.PARALLEL_JOIN, "并行汇聚", new JSONObject(true));
            return new ParallelItem(fork, join, branches);
        }

        private JSONObject handleRootNode(String kw, List<String> tk, int lineNo) {
            switch (kw) {
                case "code":
                    graphCode = arg(tk, 1);
                    return null;
                case "direction":
                    directionCode = arg(tk, 1);
                    return null;
                case "desc":
                case "description":
                    description = join(tk, 1);
                    return null;
                case "param":
                    parseParam(tk);
                    return null;
                case "start":
                    return newNamedNode("START", "任务触发", new JSONObject(true));
                case "end":
                    return newNamedNode("END", "编排结束", new JSONObject(true));
                case "guard":
                    return newNamedNode("GUARD", "条件守卫", guardParams(tk));
                case "move":
                    return newNamedNode("VEHICLE_MOVE", "车辆搬运", moveParams(tk));
                case "sub":
                case "call":
                    return newNamedNode("SUB_CHAIN", "子流程", subParams(tk));
                default:
                    throw new IllegalArgumentException("第 " + lineNo + " 行无法识别关键字：" + kw);
            }
        }

        private void handleBlockLine(String mode, JSONObject params, List<String> tk, int lineNo) {
            String field = "search".equals(mode) ? "rules" : ("wait".equals(mode) ? "conditions" : "writes");
            JSONArray arr = params.getJSONArray(field);
            if (arr == null) {
                arr = new JSONArray();
                params.set(field, arr);
            }
            arr.add("search".equals(mode) ? ruleParams(tk) : signalRow(tk));
        }

        private void parseParam(List<String> tk) {
            List<String> rest = tk.subList(1, tk.size());
            if (rest.isEmpty()) {
                return;
            }
            String key;
            String value;
            String[] kv0 = splitKv(rest.get(0));
            if (kv0 != null) {
                key = kv0[0];
                value = kv0[1];
            } else {
                key = rest.get(0);
                int idx = 1;
                if (idx < rest.size() && "=".equals(rest.get(idx))) {
                    idx++;
                }
                value = join(rest, idx);
            }
            JSONObject p = new JSONObject(true);
            p.set("key", key);
            p.set("label", key);
            p.set("value", value);
            graphParams.add(p);
        }

        private JSONObject searchParams(List<String> tk) {
            JSONObject p = new JSONObject(true);
            p.set("rules", new JSONArray());
            for (int j = 1; j < tk.size(); j++) {
                String[] kv = splitKv(tk.get(j));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "bind":
                    case "bindTo":
                        p.set("bindTo", kv[1]);
                        break;
                    case "zone":
                    case "zoneType":
                        p.set("zoneType", kv[1]);
                        break;
                    case "state":
                    case "expectState":
                        p.set("expectState", kv[1]);
                        break;
                    case "excludes":
                        p.set("excludes", kv[1]);
                        break;
                    default:
                        break;
                }
            }
            return p;
        }

        private JSONObject ruleParams(List<String> tk) {
            JSONObject r = new JSONObject(true);
            r.set("algo", "ANY");
            r.set("aisle", "");
            r.set("rowNo", "");
            r.set("codes", "");
            r.set("role", "");
            r.set("zoneType", "");
            r.set("expectState", "");
            int from = 1;
            if (from < tk.size() && splitKv(tk.get(from)) == null) {
                r.set("algo", tk.get(from));
                from++;
            }
            for (int j = from; j < tk.size(); j++) {
                String[] kv = splitKv(tk.get(j));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "aisle":
                        r.set("aisle", kv[1]);
                        break;
                    case "row":
                    case "rowNo":
                        r.set("rowNo", kv[1]);
                        break;
                    case "codes":
                        r.set("codes", kv[1]);
                        break;
                    case "role":
                        r.set("role", kv[1]);
                        break;
                    case "zone":
                    case "zoneType":
                        r.set("zoneType", kv[1]);
                        break;
                    case "state":
                    case "expectState":
                        r.set("expectState", kv[1]);
                        break;
                    default:
                        break;
                }
            }
            return r;
        }

        private JSONObject waitParams(List<String> tk) {
            JSONObject p = new JSONObject(true);
            p.set("conditions", new JSONArray());
            for (int j = 1; j < tk.size(); j++) {
                String[] kv = splitKv(tk.get(j));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "device":
                        p.set("device", kv[1]);
                        break;
                    case "tag":
                        p.set("tag", kv[1]);
                        break;
                    case "expect":
                        p.set("expect", kv[1]);
                        break;
                    case "mode":
                        p.set("mode", kv[1]);
                        break;
                    case "timeout":
                        p.set("timeout", kv[1]);
                        break;
                    case "onTimeout":
                        p.set("onTimeout", kv[1]);
                        break;
                    case "logic":
                        p.set("logic", kv[1]);
                        break;
                    case "fanout":
                        p.set("fanout", isTrue(kv[1]));
                        break;
                    default:
                        break;
                }
            }
            return p;
        }

        private JSONObject writeParams(List<String> tk) {
            JSONObject p = new JSONObject(true);
            p.set("writes", new JSONArray());
            for (int j = 1; j < tk.size(); j++) {
                String[] kv = splitKv(tk.get(j));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "device":
                        p.set("device", kv[1]);
                        break;
                    case "tag":
                        p.set("tag", kv[1]);
                        break;
                    case "value":
                        p.set("value", kv[1]);
                        break;
                    case "pulseMs":
                        p.set("pulseMs", kv[1]);
                        break;
                    case "verify":
                        p.set("verify", isTrue(kv[1]));
                        break;
                    default:
                        break;
                }
            }
            return p;
        }

        /** 单条信号行（cond/set）：device/tag/expect/mode/value/pulseMs。 */
        private JSONObject signalRow(List<String> tk) {
            JSONObject r = new JSONObject(true);
            for (int j = 1; j < tk.size(); j++) {
                String[] kv = splitKv(tk.get(j));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "device":
                    case "tag":
                    case "expect":
                    case "mode":
                    case "value":
                    case "pulseMs":
                        r.set(kv[0], kv[1]);
                        break;
                    default:
                        break;
                }
            }
            return r;
        }

        private JSONObject moveParams(List<String> tk) {
            JSONObject p = new JSONObject(true);
            int idx = 1;
            p.set("vehicleClass", idx < tk.size() ? tk.get(idx++) : "CARRY");
            p.set("fromPosition", idx < tk.size() ? tk.get(idx++) : "");
            if (idx < tk.size() && "->".equals(tk.get(idx))) {
                idx++;
            }
            if (idx < tk.size() && splitKv(tk.get(idx)) == null) {
                p.set("toPosition", tk.get(idx++));
            } else {
                p.set("toPosition", "");
            }
            for (; idx < tk.size(); idx++) {
                String[] kv = splitKv(tk.get(idx));
                if (kv == null) {
                    continue;
                }
                switch (kv[0]) {
                    case "expectFrom":
                    case "expectFromState":
                        p.set("expectFromState", kv[1]);
                        break;
                    case "afterFrom":
                    case "afterFromState":
                        p.set("afterFromState", kv[1]);
                        break;
                    case "expectTo":
                    case "expectToState":
                        p.set("expectToState", kv[1]);
                        break;
                    case "afterTo":
                    case "afterToState":
                        p.set("afterToState", kv[1]);
                        break;
                    case "maxHeight":
                        p.set("maxHeight", kv[1]);
                        break;
                    case "aisle":
                    case "storageAisleCode":
                        p.set("storageAisleCode", kv[1]);
                        break;
                    default:
                        break;
                }
            }
            return p;
        }

        private JSONObject subParams(List<String> tk) {
            JSONObject p = new JSONObject(true);
            if (tk.size() > 1) {
                String[] kv = splitKv(tk.get(1));
                if (kv != null) {
                    if ("graphCode".equals(kv[0])) {
                        p.set("graphCode", kv[1]);
                    } else {
                        p.set("strategyName", kv[1]);
                    }
                } else {
                    p.set("strategyName", tk.get(1));
                }
            }
            return p;
        }

        private JSONObject guardParams(List<String> tk) {
            int elseIdx = -1;
            for (int j = tk.size() - 1; j >= 1; j--) {
                if ("else".equalsIgnoreCase(tk.get(j))) {
                    elseIdx = j;
                    break;
                }
            }
            if (elseIdx < 0) {
                throw new IllegalArgumentException("guard 语句缺少 else <yield|fail> 分支");
            }
            List<String> condTk = tk.subList(1, elseIdx);
            String act = elseIdx + 1 < tk.size() ? tk.get(elseIdx + 1) : "yield";
            JSONObject p = new JSONObject(true);
            p.set("condition", buildCondition(condTk));
            p.set("failAction", "fail".equalsIgnoreCase(act) ? "fail" : "yield");
            return p;
        }

        private static JSONObject buildCondition(List<String> tokens) {
            JSONObject cond = new JSONObject(true);
            if (tokens.size() == 1 && ("true".equalsIgnoreCase(tokens.get(0))
                    || "always".equalsIgnoreCase(tokens.get(0)))) {
                cond.set("logic", "AND");
                cond.set("rows", new JSONArray());
                return cond;
            }
            if (!tokens.isEmpty() && "expr:".equalsIgnoreCase(tokens.get(0))) {
                cond.set("expression", join(tokens, 1));
                return cond;
            }
            List<List<String>> atoms = new ArrayList<>();
            List<String> cur = new ArrayList<>();
            boolean sawAnd = false;
            boolean sawOr = false;
            for (String t : tokens) {
                if ("&&".equals(t) || "and".equalsIgnoreCase(t)) {
                    sawAnd = true;
                    atoms.add(cur);
                    cur = new ArrayList<>();
                } else if ("||".equals(t) || "or".equalsIgnoreCase(t)) {
                    sawOr = true;
                    atoms.add(cur);
                    cur = new ArrayList<>();
                } else {
                    cur.add(t);
                }
            }
            atoms.add(cur);
            JSONArray rows = new JSONArray();
            boolean complex = sawAnd && sawOr;
            if (!complex) {
                for (List<String> atom : atoms) {
                    JSONObject row = atomToRow(atom);
                    if (row == null) {
                        complex = true;
                        break;
                    }
                    rows.add(row);
                }
            }
            if (complex || tokens.isEmpty()) {
                cond.set("expression", join(tokens, 0));
                return cond;
            }
            cond.set("logic", sawOr ? "OR" : "AND");
            cond.set("rows", rows);
            return cond;
        }

        private static JSONObject atomToRow(List<String> atom) {
            if (atom.size() < 2 || atom.get(0).isEmpty()) {
                return null;
            }
            String mapped;
            switch (atom.get(1).toLowerCase()) {
                case "==":
                case "eq":
                    mapped = "eq";
                    break;
                case "!=":
                case "ne":
                    mapped = "ne";
                    break;
                case "in":
                    mapped = "in";
                    break;
                case "notempty":
                    mapped = "notEmpty";
                    break;
                case "isempty":
                    mapped = "isEmpty";
                    break;
                case "istrue":
                    mapped = "isTrue";
                    break;
                case "isfalse":
                    mapped = "isFalse";
                    break;
                default:
                    return null;
            }
            JSONObject row = new JSONObject(true);
            row.set("field", atom.get(0));
            row.set("op", mapped);
            row.set("value", atom.size() > 2 ? join(atom, 2) : "");
            return row;
        }

        private JSONObject newNamedNode(String type, String label, JSONObject params) {
            String id;
            if ("START".equals(type)) {
                id = "start";
            } else if ("END".equals(type)) {
                id = "end";
            } else {
                id = "n" + (++nodeSeq);
            }
            JSONObject node = new JSONObject(true);
            node.set("nodeId", id);
            node.set("nodeType", type);
            node.set("label", label);
            node.set("params", params);
            return node;
        }

        private JSONObject assemble() {
            if (strategyName.trim().isEmpty()) {
                throw new IllegalArgumentException("EL 缺少策略标识 strategyName");
            }
            JSONObject startNode = null;
            JSONObject endNode = null;
            List<Item> body = new ArrayList<>();
            for (Item it : items) {
                if (!(it instanceof NodeItem)) {
                    body.add(it);
                    continue;
                }
                JSONObject n = ((NodeItem) it).node;
                String t = n.getStr("nodeType");
                if ("START".equals(t)) {
                    if (startNode != null) {
                        throw new IllegalArgumentException("只能声明一个 start 节点");
                    }
                    startNode = n;
                } else if ("END".equals(t)) {
                    if (endNode != null) {
                        throw new IllegalArgumentException("只能声明一个 end 节点");
                    }
                    endNode = n;
                } else {
                    body.add(it);
                }
            }
            if (startNode == null) {
                startNode = buildFixed("start", "START", "任务触发");
            }
            if (endNode == null) {
                endNode = buildFixed("end", "END", "编排结束");
            }
            endId = endNode.getStr("nodeId");

            List<JSONObject> ordered = new ArrayList<>();
            ordered.add(startNode);
            for (Item it : body) {
                collectNodes(it, ordered);
            }
            ordered.add(endNode);

            for (JSONObject n : ordered) {
                if ("TARGET_SEARCH".equals(n.getStr("nodeType"))) {
                    JSONObject p = n.getJSONObject("params");
                    JSONArray rules = p.getJSONArray("rules");
                    if (rules == null || rules.isEmpty()) {
                        p.set("rules", new JSONArray().put(defaultRule()));
                    }
                }
            }
            for (int j = 0; j < ordered.size(); j++) {
                JSONObject pos = new JSONObject(true);
                pos.set("x", 360);
                pos.set("y", 80 + j * 120);
                ordered.get(j).set("position", pos);
            }

            JSONArray edges = new JSONArray();
            int[] e = {0};
            linkSequence(body, startNode.getStr("nodeId"), endNode.getStr("nodeId"), edges, e);

            JSONArray nodesArr = new JSONArray();
            for (JSONObject n : ordered) {
                nodesArr.add(n);
            }
            JSONObject graph = new JSONObject(true);
            graph.set("graphCode", graphCode.trim().isEmpty() ? strategyName : graphCode);
            graph.set("strategyName", strategyName);
            graph.set("displayName", displayName);
            graph.set("directionCode", directionCode);
            graph.set("description", description);
            graph.set("graphParams", graphParams);
            graph.set("nodes", nodesArr);
            graph.set("edges", edges);
            return graph;
        }

        /** 递归收集节点（并行块按 fork → 各分支 → join 的顺序）用于布局与 nodes 数组 */
        private void collectNodes(Item it, List<JSONObject> sink) {
            if (it instanceof NodeItem) {
                sink.add(((NodeItem) it).node);
                return;
            }
            ParallelItem pi = (ParallelItem) it;
            sink.add(pi.fork);
            for (List<Item> branch : pi.branches) {
                for (Item bi : branch) {
                    collectNodes(bi, sink);
                }
            }
            sink.add(pi.join);
        }

        private String firstEntryId(Item it) {
            return it instanceof NodeItem ? ((NodeItem) it).node.getStr("nodeId")
                    : ((ParallelItem) it).fork.getStr("nodeId");
        }

        /**
         * 把一串语句项首尾相连。守卫项产生 pass→后继、fail→END 两条出边；
         * 并行块项由 fork 连向各分支首节点、各分支末节点连回 join。
         *
         * @param fromId  该串入口的上一节点ID
         * @param afterId 该串末尾的成功后继节点ID（主线为 END，分支为汇聚节点）
         * @return 该串的出口节点ID
         */
        private String linkSequence(List<Item> seq, String fromId, String afterId, JSONArray edges, int[] e) {
            String prev = fromId;
            for (int i = 0; i < seq.size(); i++) {
                Item it = seq.get(i);
                String nextId = (i + 1 < seq.size()) ? firstEntryId(seq.get(i + 1)) : afterId;
                if (it instanceof NodeItem) {
                    JSONObject n = ((NodeItem) it).node;
                    String id = n.getStr("nodeId");
                    edges.add(edge("e" + (++e[0]), prev, id, "always"));
                    if ("GUARD".equals(n.getStr("nodeType"))) {
                        edges.add(edge("e" + (++e[0]), id, nextId, "pass"));
                        edges.add(edge("e" + (++e[0]), id, endId, "fail"));
                    }
                    prev = id;
                } else {
                    ParallelItem pi = (ParallelItem) it;
                    String forkId = pi.fork.getStr("nodeId");
                    String joinId = pi.join.getStr("nodeId");
                    edges.add(edge("e" + (++e[0]), prev, forkId, "always"));
                    for (List<Item> branch : pi.branches) {
                        if (branch.isEmpty()) {
                            edges.add(edge("e" + (++e[0]), forkId, joinId, "always"));
                        } else {
                            linkSequence(branch, forkId, joinId, edges, e);
                        }
                    }
                    prev = joinId;
                }
            }
            // 收尾补边：末项不是 GUARD 时（GUARD 已自行产出 pass→afterId），
            // 需补一条 prev→afterId 的 always 边，否则末节点悬空。
            // 主链末节点悬空无碍（编译器到断链即止），但并行分支末节点若接不到
            // PARALLEL_JOIN，编译会报「分支未汇聚到并行汇聚节点」。
            if (!seq.isEmpty()) {
                Item last = seq.get(seq.size() - 1);
                boolean guardLast = last instanceof NodeItem
                        && "GUARD".equals(((NodeItem) last).node.getStr("nodeType"));
                if (!guardLast) {
                    edges.add(edge("e" + (++e[0]), prev, afterId, "always"));
                }
            }
            return prev;
        }

        private static JSONObject buildFixed(String id, String type, String label) {
            JSONObject node = new JSONObject(true);
            node.set("nodeId", id);
            node.set("nodeType", type);
            node.set("label", label);
            node.set("params", new JSONObject(true));
            return node;
        }

        private static JSONObject defaultRule() {
            JSONObject r = new JSONObject(true);
            r.set("algo", "ANY");
            r.set("aisle", "");
            r.set("rowNo", "");
            r.set("codes", "");
            r.set("role", "");
            r.set("zoneType", "");
            r.set("expectState", "");
            return r;
        }

        private static JSONObject edge(String id, String source, String target, String on) {
            JSONObject e = new JSONObject(true);
            e.set("edgeId", id);
            e.set("source", source);
            e.set("target", target);
            e.set("on", on);
            return e;
        }

        private static String nodeTypeOf(String kw) {
            if ("search".equals(kw)) {
                return "TARGET_SEARCH";
            }
            return "wait".equals(kw) ? "SIGNAL_WAIT" : "SIGNAL_WRITE";
        }

        private static String labelOf(String kw) {
            if ("search".equals(kw)) {
                return "资源搜索";
            }
            return "wait".equals(kw) ? "信号等待" : "信号写入";
        }

        private void parseHeader(String head) {
            String body = head.endsWith("{") ? head.substring(0, head.length() - 1).trim() : head.trim();
            List<String> tk = tokenize(body);
            if (tk.isEmpty() || !"strategy".equals(tk.get(0))) {
                throw new IllegalArgumentException("第 1 行必须以 strategy 开头：" + head);
            }
            if (tk.size() < 2) {
                throw new IllegalArgumentException("strategy 缺少策略标识：" + head);
            }
            strategyName = tk.get(1);
            int idx = 2;
            if (idx < tk.size() && !"direction".equalsIgnoreCase(tk.get(idx))) {
                displayName = tk.get(idx++);
            }
            if (idx < tk.size() && "direction".equalsIgnoreCase(tk.get(idx)) && idx + 1 < tk.size()) {
                directionCode = tk.get(idx + 1);
            }
            if (displayName.isEmpty()) {
                displayName = strategyName;
            }
        }
    }

    // ==================================================================
    // 图 JSON -> EL
    // ==================================================================

    public static String toEl(JSONObject graph) {
        if (graph == null) {
            throw new IllegalArgumentException("编排图不能为空");
        }
        String strategyName = graph.getStr("strategyName", "");
        String displayName = graph.getStr("displayName", "");
        String graphCode = graph.getStr("graphCode", "");
        String directionCode = graph.getStr("directionCode", "");
        String description = graph.getStr("description", "");

        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(displayName.isEmpty() ? strategyName : displayName).append('\n');
        sb.append("strategy ").append(strategyName.isEmpty() ? "UNNAMED" : strategyName);
        if (!displayName.isEmpty()) {
            sb.append(' ').append(quote(displayName));
        }
        if (!directionCode.trim().isEmpty()) {
            sb.append(" direction ").append(directionCode.trim());
        }
        sb.append(" {\n");
        sb.append("  code ").append(kvValue(graphCode.trim().isEmpty() ? strategyName : graphCode)).append('\n');
        if (!description.trim().isEmpty()) {
            sb.append("  desc ").append(quote(description)).append('\n');
        }
        JSONArray params = graph.getJSONArray("graphParams");
        if (params != null) {
            for (int i = 0; i < params.size(); i++) {
                JSONObject p = params.getJSONObject(i);
                if (p == null) {
                    continue;
                }
                sb.append("  param ").append(p.getStr("key", "")).append(" = ")
                        .append(quote(p.getStr("value", ""))).append('\n');
            }
        }
        sb.append('\n');
        renderMain(graph, sb);
        sb.append("}\n");
        return sb.toString();
    }

    /** 渲染主线（并行块感知）：沿 START 前进，遇到 PARALLEL_FORK 输出 when { branch { ... } } 块 */
    private static void renderMain(JSONObject graph, StringBuilder sb) {
        JSONArray nodes = graph.getJSONArray("nodes");
        JSONArray edges = graph.getJSONArray("edges");
        if (nodes == null || nodes.isEmpty()) {
            return;
        }
        Map<String, JSONObject> byId = new HashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject n = nodes.getJSONObject(i);
            if (n != null) {
                byId.put(n.getStr("nodeId"), n);
            }
        }
        List<JSONObject> edgeList = new ArrayList<>();
        if (edges != null) {
            for (int i = 0; i < edges.size(); i++) {
                JSONObject e = edges.getJSONObject(i);
                if (e != null) {
                    edgeList.add(e);
                }
            }
        }
        String curId = null;
        for (JSONObject n : byId.values()) {
            if ("START".equals(n.getStr("nodeType"))) {
                curId = n.getStr("nodeId");
                break;
            }
        }
        if (curId == null) {
            JSONObject first = nodes.getJSONObject(0);
            curId = first == null ? null : first.getStr("nodeId");
        }
        renderChain(curId, byId, edgeList, sb, "", null, new HashSet<>());
    }

    /**
     * 递归渲染一段链条。
     *
     * @param indent     当前缩进
     * @param stopJoinId 分支渲染时需停靠的汇聚节点ID（主线为 null）
     */
    private static void renderChain(String startId, Map<String, JSONObject> byId,
                                    List<JSONObject> edges, StringBuilder sb, String indent,
                                    String stopJoinId, Set<String> seen) {
        String curId = startId;
        while (curId != null) {
            if (stopJoinId != null && stopJoinId.equals(curId)) {
                return;
            }
            if (!seen.add(curId)) {
                return;
            }
            JSONObject node = byId.get(curId);
            if (node == null) {
                return;
            }
            String type = node.getStr("nodeType");
            if ("END".equals(type)) {
                sb.append(indent).append("end\n");
                return;
            }
            if (PlanGraphCompiler.PARALLEL_JOIN.equals(type)) {
                curId = firstTargetOf(edges, curId);
                continue;
            }
            if (PlanGraphCompiler.PARALLEL_FORK.equals(type)) {
                String joinId = findJoinId(byId, edges, curId);
                if (joinId != null) {
                    sb.append(indent).append("when {\n");
                    for (JSONObject e : edges) {
                        if (!curId.equals(e.getStr("source"))) {
                            continue;
                        }
                        sb.append(indent).append("  branch {\n");
                        renderChain(e.getStr("target"), byId, edges, sb, indent + "    ", joinId, seen);
                        sb.append(indent).append("  }\n");
                    }
                    sb.append(indent).append("}\n");
                    curId = firstTargetOf(edges, joinId);
                    continue;
                }
                sb.append(indent).append("  # 并行分叉缺少汇聚节点：").append(curId).append('\n');
            }
            renderIndented(node, sb, indent);
            curId = "GUARD".equals(type) ? targetOf(edges, curId, "pass") : firstTargetOf(edges, curId);
        }
    }

    /** 以固定 2 空格渲染单节点后整体追加额外缩进（复用既有 renderNode 的子块缩进约定） */
    private static void renderIndented(JSONObject node, StringBuilder sb, String extraIndent) {
        StringBuilder tmp = new StringBuilder();
        renderNode(node, tmp);
        // split 默认丢弃行尾空串，内部空行原样保留；extraIndent 为空时输出与旧版逐字节一致
        for (String line : tmp.toString().split("\n")) {
            sb.append(extraIndent).append(line).append('\n');
        }
    }

    /** 定位并行分叉各分支共同汇聚的 PARALLEL_JOIN；不合法返回 null */
    private static String findJoinId(Map<String, JSONObject> byId, List<JSONObject> edges, String forkId) {
        String joinId = null;
        for (JSONObject e : edges) {
            if (!forkId.equals(e.getStr("source"))) {
                continue;
            }
            String end = findJoinOnBranch(byId, edges, e.getStr("target"));
            if (end == null) {
                return null;
            }
            if (joinId == null) {
                joinId = end;
            } else if (!joinId.equals(end)) {
                return null;
            }
        }
        return joinId;
    }

    private static String findJoinOnBranch(Map<String, JSONObject> byId, List<JSONObject> edges, String startId) {
        Set<String> seen = new HashSet<>();
        String curId = startId;
        while (curId != null && seen.add(curId)) {
            JSONObject n = byId.get(curId);
            if (n == null) {
                return null;
            }
            String type = n.getStr("nodeType");
            if (PlanGraphCompiler.PARALLEL_JOIN.equals(type)) {
                return curId;
            }
            if ("END".equals(type) || PlanGraphCompiler.PARALLEL_FORK.equals(type)) {
                return null;
            }
            curId = "GUARD".equals(type) ? targetOf(edges, curId, "pass") : firstTargetOf(edges, curId);
        }
        return null;
    }

    private static String targetOf(List<JSONObject> edges, String source, String on) {
        for (JSONObject e : edges) {
            if (source.equals(e.getStr("source")) && on.equalsIgnoreCase(e.getStr("on", "always"))) {
                return e.getStr("target");
            }
        }
        return null;
    }

    private static String firstTargetOf(List<JSONObject> edges, String source) {
        for (JSONObject e : edges) {
            if (source.equals(e.getStr("source"))) {
                return e.getStr("target");
            }
        }
        return null;
    }

    private static void renderNode(JSONObject node, StringBuilder sb) {
        String type = node.getStr("nodeType", "");
        JSONObject p = node.getJSONObject("params");
        if (p == null) {
            p = new JSONObject(true);
        }
        switch (type) {
            case "START":
                sb.append("  start\n");
                break;
            case "END":
                sb.append("  end\n");
                break;
            case "GUARD": {
                String cond = renderCondition(p.getJSONObject("condition"));
                String fail = "fail".equals(p.getStr("failAction")) ? "fail" : "yield";
                sb.append("  guard ").append(cond.isEmpty() ? "true" : cond)
                        .append(" else ").append(fail).append('\n');
                break;
            }
            case "TARGET_SEARCH":
                renderSearch(p, sb);
                break;
            case "VEHICLE_MOVE":
                renderMove(p, sb);
                break;
            case "SIGNAL_WAIT":
                renderWait(p, sb);
                break;
            case "SIGNAL_WRITE":
                renderWrite(p, sb);
                break;
            case "SUB_CHAIN":
                sb.append("  sub ").append(p.getStr("strategyName", p.getStr("graphCode", ""))).append('\n');
                break;
            default:
                sb.append("  # 未识别节点类型：").append(type).append('\n');
        }
    }

    private static void renderSearch(JSONObject p, StringBuilder sb) {
        sb.append("  search");
        appendKv(sb, "bind", p.getStr("bindTo", ""));
        appendKv(sb, "zoneType", p.getStr("zoneType", ""));
        appendKv(sb, "expectState", p.getStr("expectState", ""));
        appendKv(sb, "excludes", p.getStr("excludes", ""));
        JSONArray rules = p.getJSONArray("rules");
        if (rules == null || rules.isEmpty()) {
            sb.append('\n');
            return;
        }
        sb.append(" {\n");
        for (int i = 0; i < rules.size(); i++) {
            JSONObject r = rules.getJSONObject(i);
            if (r == null) {
                continue;
            }
            sb.append("    rule ").append(nvl(r.getStr("algo"), "ANY"));
            appendKv(sb, "aisle", r.getStr("aisle", ""));
            appendKv(sb, "rowNo", r.getStr("rowNo", ""));
            appendKv(sb, "codes", r.getStr("codes", ""));
            appendKv(sb, "role", r.getStr("role", ""));
            appendKv(sb, "zoneType", r.getStr("zoneType", ""));
            appendKv(sb, "expectState", r.getStr("expectState", ""));
            sb.append('\n');
        }
        sb.append("  }\n");
    }

    private static void renderMove(JSONObject p, StringBuilder sb) {
        sb.append("  move ").append(nvl(p.getStr("vehicleClass"), "CARRY"))
                .append(' ').append(nvl(p.getStr("fromPosition"), ""))
                .append(" -> ").append(nvl(p.getStr("toPosition"), ""));
        appendKv(sb, "expectFrom", p.getStr("expectFromState", ""));
        appendKv(sb, "afterFrom", p.getStr("afterFromState", ""));
        appendKv(sb, "expectTo", p.getStr("expectToState", ""));
        appendKv(sb, "afterTo", p.getStr("afterToState", ""));
        appendKv(sb, "maxHeight", p.getStr("maxHeight", ""));
        appendKv(sb, "aisle", p.getStr("storageAisleCode", ""));
        sb.append('\n');
    }

    private static void renderWait(JSONObject p, StringBuilder sb) {
        JSONArray conds = p.getJSONArray("conditions");
        sb.append("  wait");
        appendKv(sb, "timeout", p.getStr("timeout", ""));
        appendKv(sb, "onTimeout", p.getStr("onTimeout", ""));
        appendKv(sb, "logic", p.getStr("logic", ""));
        if (p.getBool("fanout", Boolean.FALSE)) {
            sb.append(" fanout=true");
        }
        if (conds != null && !conds.isEmpty()) {
            sb.append(" {\n");
            for (int i = 0; i < conds.size(); i++) {
                JSONObject c = conds.getJSONObject(i);
                if (c == null) {
                    continue;
                }
                sb.append("    cond");
                appendKv(sb, "device", c.getStr("device", ""));
                appendKv(sb, "tag", c.getStr("tag", ""));
                appendKv(sb, "expect", c.getStr("expect", ""));
                appendKv(sb, "mode", c.getStr("mode", ""));
                sb.append('\n');
            }
            sb.append("  }\n");
        } else {
            appendKv(sb, "device", p.getStr("device", ""));
            appendKv(sb, "tag", p.getStr("tag", ""));
            appendKv(sb, "expect", p.getStr("expect", ""));
            appendKv(sb, "mode", p.getStr("mode", ""));
            sb.append('\n');
        }
    }

    private static void renderWrite(JSONObject p, StringBuilder sb) {
        JSONArray writes = p.getJSONArray("writes");
        sb.append("  write");
        if (p.getBool("verify", Boolean.FALSE)) {
            sb.append(" verify=true");
        }
        if (writes != null && !writes.isEmpty()) {
            sb.append(" {\n");
            for (int i = 0; i < writes.size(); i++) {
                JSONObject w = writes.getJSONObject(i);
                if (w == null) {
                    continue;
                }
                sb.append("    set");
                appendKv(sb, "device", w.getStr("device", ""));
                appendKv(sb, "tag", w.getStr("tag", ""));
                appendKv(sb, "value", w.getStr("value", ""));
                appendKv(sb, "pulseMs", w.getStr("pulseMs", ""));
                sb.append('\n');
            }
            sb.append("  }\n");
        } else {
            appendKv(sb, "device", p.getStr("device", ""));
            appendKv(sb, "tag", p.getStr("tag", ""));
            appendKv(sb, "value", p.getStr("value", ""));
            appendKv(sb, "pulseMs", p.getStr("pulseMs", ""));
            sb.append('\n');
        }
    }

    private static String renderCondition(JSONObject cond) {
        if (cond == null) {
            return "";
        }
        String expr = cond.getStr("expression", "");
        if (!expr.trim().isEmpty()) {
            return "expr: " + expr.trim();
        }
        JSONArray rows = cond.getJSONArray("rows");
        if (rows == null || rows.isEmpty()) {
            return "";
        }
        String joiner = "OR".equalsIgnoreCase(cond.getStr("logic", "AND")) ? " || " : " && ";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(joiner);
            }
            sb.append(renderRow(row));
        }
        return sb.toString();
    }

    private static String renderRow(JSONObject row) {
        String field = row.getStr("field", "");
        String value = row.getStr("value", "");
        switch (row.getStr("op", "eq")) {
            case "eq":
                return field + " == " + kvValue(value);
            case "ne":
                return field + " != " + kvValue(value);
            case "in":
                return field + " in " + kvValue(value);
            case "notEmpty":
                return field + " notEmpty";
            case "isEmpty":
                return field + " isEmpty";
            case "isTrue":
                return field + " isTrue";
            case "isFalse":
                return field + " isFalse";
            default:
                return field + " " + row.getStr("op", "") + " " + kvValue(value);
        }
    }

    private static String nvl(String s, String def) {
        return s == null || s.trim().isEmpty() ? def : s.trim();
    }

    private static void appendKv(StringBuilder sb, String key, String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        sb.append(' ').append(key).append('=').append(kvValue(value));
    }

    /** 引号包裹并转义。 */
    private static String quote(String s) {
        return '"' + (s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"")) + '"';
    }

    /** 值不需要引号时裸写，否则加引号。 */
    private static String kvValue(String s) {
        String v = s == null ? "" : s.trim();
        if (!v.isEmpty() && v.matches("[A-Za-z0-9_$.,:/\\-]*")) {
            return v;
        }
        return quote(v);
    }

    // ==================================================================
    // 通用工具
    // ==================================================================

    /** 去掉行内注释（引号内的 # 不算注释）。 */
    private static String stripComment(String line) {
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuote) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inQuote = false;
                }
            } else if (c == '"') {
                inQuote = true;
            } else if (c == '#') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    /** 按空白切词，双引号内保留为一段（去掉引号并反转义）。 */
    private static List<String> tokenize(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuote = false;
        boolean started = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inQuote) {
                started = true;
                if (c == '\\' && i + 1 < s.length()) {
                    sb.append(s.charAt(++i));
                } else if (c == '"') {
                    inQuote = false;
                } else {
                    sb.append(c);
                }
            } else if (c == '"') {
                inQuote = true;
                started = true;
            } else if (Character.isWhitespace(c)) {
                if (started) {
                    out.add(sb.toString());
                    sb.setLength(0);
                    started = false;
                }
            } else {
                started = true;
                sb.append(c);
            }
        }
        if (started) {
            out.add(sb.toString());
        }
        return out;
    }

    private static String join(List<String> tokens, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < tokens.size(); i++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(tokens.get(i));
        }
        return sb.toString();
    }

    private static String arg(List<String> tk, int i) {
        return i < tk.size() ? tk.get(i) : "";
    }

    /** 拆分 key=value；无 = 返回 null。 */
    private static String[] splitKv(String token) {
        int eq = token.indexOf('=');
        if (eq <= 0) {
            return null;
        }
        return new String[]{token.substring(0, eq), token.substring(eq + 1)};
    }

    private static boolean isTrue(String s) {
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }
}
