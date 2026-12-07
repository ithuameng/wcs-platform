package com.warehouse.wcs.aspect;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.entity.AuditLogEntity;
import com.warehouse.wcs.service.audit.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 操作审计切面
 *
 * 自动拦截人工写操作（POST/PUT/DELETE/PATCH）并落库 t_audit_log：
 *   - 覆盖 wcs-app 与 wcs-plc-starter 的全部 Controller；
 *   - 排除 WmsController / RcsController（外部系统协议流量，由 ApiLogAspect 留痕，非人工操作）；
 *   - GET 等读操作不记录；
 *   - 审计失败只记 warn，绝不影响业务。
 */
@Aspect
@Component
public class AuditLogAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditLogAspect.class);

    private final AuditLogService auditLogService;

    public AuditLogAspect(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /** Controller 类名 → 中文模块名（未映射的用原名） */
    private static final Map<String, String> MODULE_NAMES = Map.ofEntries(
            Map.entry("Auth", "系统登录"),
            Map.entry("RegisterCode", "注册码管理"),
            Map.entry("Exception", "异常中心"),
            Map.entry("Dashboard", "监控看板"),
            Map.entry("OpsTask", "任务操作"),
            Map.entry("ZoneType", "库区类型"),
            Map.entry("LocationMapping", "库位编码映射"),
            Map.entry("LocationVersion", "库位版本管理"),
            Map.entry("AisleDockConfig", "接驳位配置"),
            Map.entry("SceneConfig", "场景配置"),
            Map.entry("OrchestrationTrace", "编排追踪"),
            Map.entry("RcsConfig", "RCS 配置"),
            Map.entry("Preference", "偏好设置"),
            Map.entry("Update", "服务更新"),
            Map.entry("Simulation", "仿真实验室"),
            Map.entry("Plc", "PLC 调试"),
            Map.entry("PlcDevice", "设备管理"),
            Map.entry("PlcVariable", "变量点表"),
            Map.entry("PlcVariableHistory", "变量历史"),
            Map.entry("PlcProduct", "产品物模型"),
            Map.entry("PlcRule", "规则引擎"),
            Map.entry("PlcAlarm", "告警中心"),
            Map.entry("PlcSimulation", "PLC 仿真")
    );

    /**
     * 外部系统协议流量 Controller：由 {@code ApiLogAspect} 留痕，审计切面排除。
     *
     * <p>必须用<b>精确类名</b>匹配——早先用 {@code className.startsWith("Rcs")} 会把人工配置接口
     * {@code RcsConfigController} 一并排除，导致 RCS 实例/品类/车队的增删改在
     * {@code t_audit_log} 与 {@code t_api_log} 里<b>都没有留痕</b>。</p>
     */
    private static final java.util.Set<String> EXTERNAL_PROTOCOL_CONTROLLERS =
            java.util.Set.of("WmsController", "RcsController");

    @Around("execution(* com.warehouse.wcs..*Controller.*(..))")
    public Object audit(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        String httpMethod = detectWriteMethod(method);
        if (httpMethod == null) {
            return joinPoint.proceed(); // 读操作不审计
        }

        Class<?> clazz = joinPoint.getTarget().getClass();
        String className = clazz.getSimpleName();
        // 外部系统协议流量走 ApiLogAspect，非人工业务操作，不审计（精确类名，见 EXTERNAL_PROTOCOL_CONTROLLERS）
        if (EXTERNAL_PROTOCOL_CONTROLLERS.contains(className)) {
            return joinPoint.proceed();
        }

        String path = buildPath(clazz, method);
        AuditLogEntity entity = new AuditLogEntity();
        entity.setUsername(UserContext.get());
        entity.setModule(moduleOf(className));
        entity.setAction(actionOf(httpMethod));
        entity.setMethod(httpMethod);
        entity.setPath(path);
        entity.setParams(extractParams(joinPoint.getArgs()));
        entity.setIp(currentIp());
        entity.setSuccess(1);

        long start = System.currentTimeMillis();
        try {
            Object result = joinPoint.proceed();
            entity.setResult(summarizeResult(result));
            // 响应 {success:false} 也算操作失败（HTTP 仍 200）
            if (result instanceof Map<?, ?> map && Boolean.FALSE.equals(map.get("success"))) {
                entity.setSuccess(0);
                Object msg = map.get("message");
                entity.setErrorMessage(msg != null ? truncate(msg.toString(), 500) : "业务失败");
            }
            return result;
        } catch (Throwable e) {
            entity.setSuccess(0);
            entity.setErrorMessage(truncate(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), 500));
            throw e;
        } finally {
            entity.setDurationMs((int) (System.currentTimeMillis() - start));
            auditLogService.save(entity);
        }
    }

    /** 识别写操作：POST/PUT/DELETE/PATCH 返回对应 HTTP 方法名，读操作返回 null */
    private String detectWriteMethod(Method method) {
        if (method.isAnnotationPresent(org.springframework.web.bind.annotation.PostMapping.class)) return "POST";
        if (method.isAnnotationPresent(org.springframework.web.bind.annotation.PutMapping.class)) return "PUT";
        if (method.isAnnotationPresent(org.springframework.web.bind.annotation.DeleteMapping.class)) return "DELETE";
        if (method.isAnnotationPresent(org.springframework.web.bind.annotation.PatchMapping.class)) return "PATCH";
        org.springframework.web.bind.annotation.RequestMapping rm =
                method.getAnnotation(org.springframework.web.bind.annotation.RequestMapping.class);
        if (rm != null && rm.method().length > 0) {
            for (org.springframework.web.bind.annotation.RequestMethod m : rm.method()) {
                if (m == org.springframework.web.bind.annotation.RequestMethod.POST
                        || m == org.springframework.web.bind.annotation.RequestMethod.PUT
                        || m == org.springframework.web.bind.annotation.RequestMethod.DELETE
                        || m == org.springframework.web.bind.annotation.RequestMethod.PATCH) {
                    return m.name();
                }
            }
        }
        return null;
    }

    /** 拼接类级 + 方法级路径 */
    private String buildPath(Class<?> clazz, Method method) {
        String classPath = "";
        org.springframework.web.bind.annotation.RequestMapping cm =
                clazz.getAnnotation(org.springframework.web.bind.annotation.RequestMapping.class);
        if (cm != null && cm.value().length > 0) classPath = cm.value()[0];

        String methodPath = "";
        org.springframework.web.bind.annotation.PostMapping pm =
                method.getAnnotation(org.springframework.web.bind.annotation.PostMapping.class);
        if (pm != null && pm.value().length > 0) methodPath = pm.value()[0];
        org.springframework.web.bind.annotation.PutMapping putM =
                method.getAnnotation(org.springframework.web.bind.annotation.PutMapping.class);
        if (putM != null && putM.value().length > 0) methodPath = putM.value()[0];
        org.springframework.web.bind.annotation.DeleteMapping dm =
                method.getAnnotation(org.springframework.web.bind.annotation.DeleteMapping.class);
        if (dm != null && dm.value().length > 0) methodPath = dm.value()[0];
        if (methodPath.isEmpty()) {
            org.springframework.web.bind.annotation.RequestMapping rm =
                    method.getAnnotation(org.springframework.web.bind.annotation.RequestMapping.class);
            if (rm != null && rm.value().length > 0) methodPath = rm.value()[0];
        }
        return (classPath + methodPath).replaceAll("/+", "/");
    }

    private String moduleOf(String className) {
        String key = className.endsWith("Controller")
                ? className.substring(0, className.length() - "Controller".length()) : className;
        return MODULE_NAMES.getOrDefault(key, key);
    }

    private String actionOf(String httpMethod) {
        return switch (httpMethod) {
            case "POST" -> "CREATE";
            case "PUT", "PATCH" -> "UPDATE";
            case "DELETE" -> "DELETE";
            default -> "EXEC";
        };
    }

    /** 请求参数 JSON（跳过无法/不宜序列化的类型，截断 4000） */
    private String extractParams(Object[] args) {
        if (args == null || args.length == 0) return null;
        try {
            Object[] safe = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                Object a = args[i];
                if (a == null || a instanceof MultipartFile || a instanceof ServletRequest
                        || a instanceof ServletResponse || a instanceof byte[]) {
                    safe[i] = a instanceof MultipartFile ? "<file>" : null;
                } else {
                    safe[i] = a;
                }
            }
            return truncate(maskSensitive(JSONUtil.toJsonStr(safe)), 4000);
        } catch (Exception e) {
            return "<unserializable>";
        }
    }

    private String summarizeResult(Object result) {
        if (result == null) return null;
        try {
            String s = JSONUtil.toJsonStr(result);
            return truncate(s, 500);
        } catch (Exception e) {
            return truncate(result.toString(), 500);
        }
    }

    private String currentIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return null;
            HttpServletRequest req = attrs.getRequest();
            String fwd = req.getHeader("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                return fwd.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        } catch (Exception e) {
            return null;
        }
    }

    /** 敏感字段脱敏：密码/令牌类字段在审计参数中只保留掩码，不落明文 */
    private String maskSensitive(String json) {
        if (json == null) return null;
        return json.replaceAll(
                "(?i)(\"(?:password|oldPassword|newPassword|confirmPassword|registerCode|callbackToken)\"\\s*:\\s*\")[^\"]*(\")",
                "$1******$2");
    }

    static String truncate(String s, int maxLen) {
        if (s == null) return null;
        if (s.length() <= maxLen) return s;
        String suffix = "...(truncated)";
        return s.substring(0, Math.max(0, maxLen - suffix.length())) + suffix;
    }
}
