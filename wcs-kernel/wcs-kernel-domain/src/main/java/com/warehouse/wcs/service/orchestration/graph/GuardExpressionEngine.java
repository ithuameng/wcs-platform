package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 守卫条件表达式引擎 —— 基于 Spring SpEL，替换原先 {@code GraphBasedStrategy} 中
 * 硬编码的字段 switch 与运算符 switch。
 *
 * <p>支持两种条件形态（表达式形态优先）：</p>
 * <ol>
 *   <li>{@code condition.expression}：直接书写的 EL 文本，例如
 *       {@code direction == 'INBOUND' and target.isStorage}；</li>
 *   <li>{@code condition.rows[]}：结构化条件行（前端可视化编辑），
 *       每行 {@code {field, op, value}} 编译为等价 EL 片段后按 logic 组合。</li>
 * </ol>
 *
 * <p>字段名即 {@link GuardVars} 的属性路径（如 {@code source.zoneType}），
 * 因此无需再枚举字段白名单；新增字段只要在 {@link GuardVars} 暴露 getter 即可。</p>
 *
 * <p>求值使用 {@link SimpleEvaluationContext} 只读数据绑定：允许读取属性、
 * 不允许方法调用 / 类型引用，避免任意代码执行。表达式文本带缓存。</p>
 */
public final class GuardExpressionEngine {

    private static final ExpressionParser PARSER = new SpelExpressionParser();
    private static final Map<String, Expression> CACHE = new ConcurrentHashMap<>();

    private GuardExpressionEngine() {
    }

    /**
     * 求值守卫条件。
     *
     * @param condition 守卫条件 JSON（可为 null，视为通过）
     * @param vars      变量空间
     * @return 是否满足
     * @throws IllegalArgumentException 条件为空行却配置了非法结构 / EL 语法或求值错误
     */
    public static boolean evaluate(JSONObject condition, GuardVars vars) {
        if (condition == null) {
            return true;
        }
        String expression = condition.getStr("expression");
        if (expression != null && !expression.trim().isEmpty()) {
            return eval(expression.trim(), vars);
        }
        JSONArray rows = condition.getJSONArray("rows");
        if (rows == null || rows.isEmpty()) {
            return true;
        }
        boolean orLogic = "OR".equalsIgnoreCase(condition.getStr("logic", "AND"));
        String joiner = orLogic ? " or " : " and ";
        StringBuilder sb = new StringBuilder();
        for (Object o : rows) {
            if (!(o instanceof JSONObject)) {
                continue;
            }
            String fragment = compileRow((JSONObject) o);
            if (fragment == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(joiner);
            }
            sb.append('(').append(fragment).append(')');
        }
        if (sb.length() == 0) {
            return true;
        }
        return eval(sb.toString(), vars);
    }

    /** 把一条结构化条件行编译为 EL 片段；无法编译（字段缺失/未知运算符）返回 null 跳过 */
    private static String compileRow(JSONObject row) {
        String field = row.getStr("field");
        if (field == null || field.trim().isEmpty()) {
            return null;
        }
        field = field.trim();
        String op = row.getStr("op", "eq");
        String value = row.getStr("value");
        switch (op) {
            case "eq":
                return field + " == " + literal(value);
            case "ne":
                return field + " != " + literal(value);
            case "in":
                return inExpression(field, value);
            case "notEmpty":
                return "(" + field + " != null and " + field + " != '')";
            case "isEmpty":
                return "(" + field + " == null or " + field + " == '')";
            case "isTrue":
                return field + " == true";
            case "isFalse":
                return field + " == false";
            default:
                return null;
        }
    }

    /** {@code in} 运算符：逗号分隔值展开为 (f == 'a' or f == 'b') */
    private static String inExpression(String field, String value) {
        if (value == null || value.trim().isEmpty()) {
            return "false";
        }
        StringBuilder sb = new StringBuilder("(");
        String[] parts = value.split(",");
        boolean first = true;
        for (String part : parts) {
            String v = part.trim();
            if (v.isEmpty()) {
                continue;
            }
            if (!first) {
                sb.append(" or ");
            }
            sb.append(field).append(" == ").append(literal(v));
            first = false;
        }
        if (first) {
            return "false";
        }
        return sb.append(')').toString();
    }

    /** 字符串字面量：单引号包裹并转义内部单引号 */
    private static String literal(String value) {
        if (value == null) {
            return "null";
        }
        return "'" + value.replace("'", "''") + "'";
    }

    private static boolean eval(String expression, GuardVars vars) {
        Expression parsed;
        try {
            parsed = CACHE.computeIfAbsent(expression, PARSER::parseExpression);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("表达式语法错误：" + expression + "（" + ex.getMessage() + "）", ex);
        }
        EvaluationContext context = SimpleEvaluationContext.forReadOnlyDataBinding()
                .withRootObject(vars)
                .build();
        Object value;
        try {
            value = parsed.getValue(context);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("表达式求值失败：" + expression + "（" + ex.getMessage() + "）", ex);
        }
        return value instanceof Boolean && (Boolean) value;
    }
}
