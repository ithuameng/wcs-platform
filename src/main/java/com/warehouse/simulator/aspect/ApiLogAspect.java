package com.warehouse.simulator.aspect;

import cn.hutool.json.JSONUtil;
import com.warehouse.simulator.entity.ApiLogEntity;
import com.warehouse.simulator.service.wms.ApiLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * 接口调用日志切面（WMS + RCS）
 *
 * 自动拦截 WmsController 和 RcsController 所有方法，
 * 记录请求参数、响应结果、耗时和异常。
 */
@Aspect
@Component
public class ApiLogAspect {

    private static final Logger log = LoggerFactory.getLogger(ApiLogAspect.class);

    private final ApiLogService apiLogService;

    public ApiLogAspect(ApiLogService apiLogService) {
        this.apiLogService = apiLogService;
    }

    /** API描述映射 */
    private static final java.util.Map<String, String> DESC_MAP = new java.util.HashMap<>();
    static {
        // WMS 接口
        DESC_MAP.put("bindRack",    "空架绑定仓位");
        DESC_MAP.put("bindPallet",  "托盘绑定仓位");
        DESC_MAP.put("unbindRack",  "空架解绑仓位");
        DESC_MAP.put("unbindPallet","托盘解绑仓位");
        DESC_MAP.put("inboundTask", "接收入库任务");
        DESC_MAP.put("outboundTask","接收出库任务");
        DESC_MAP.put("moveTask",    "接收移库任务");
        DESC_MAP.put("cancelTask",  "取消任务");
        // RCS 接口
        DESC_MAP.put("rcsTaskResultBack",      "RCS指令任务回传");
        DESC_MAP.put("rcsPickPlacePermission",  "取卸货权限申请");
    }

    @Around("execution(* com.warehouse.simulator.controller.WmsController.*(..))" +
            " || execution(* com.warehouse.simulator.controller.RcsController.*(..))")
    public Object logAround(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String methodName = method.getName();

        // 提取 @RequestMapping + @PostMapping 路径
        String apiPath = buildApiPath(joinPoint);
        String apiDesc = DESC_MAP.getOrDefault(methodName, methodName);

        // 提取请求体
        String requestBody = extractRequestBody(joinPoint.getArgs());

        ApiLogEntity entity = new ApiLogEntity();
        entity.setApiPath(apiPath);
        entity.setApiDesc(apiDesc);
        entity.setRequestBody(requestBody);

        Object result = null;
        try {
            result = joinPoint.proceed();
            entity.setSuccess(1);
            entity.setResponseBody(toJsonString(result));
        } catch (Throwable e) {
            entity.setSuccess(0);
            entity.setErrorMessage(truncate(e.getMessage(), 500));
            entity.setResponseBody("{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            throw e; // 仍然抛出异常，让 Spring 的异常处理器处理
        } finally {
            entity.setDurationMs((int) (System.currentTimeMillis() - start));
            try {
                apiLogService.save(entity);
            } catch (Exception ex) {
                log.warn("保存接口日志失败: {}", ex.getMessage());
            }
        }

        return result;
    }

    /** 构建完整 API 路径 */
    private String buildApiPath(ProceedingJoinPoint joinPoint) {
        Class<?> clazz = joinPoint.getTarget().getClass();
        RequestMapping classMapping = clazz.getAnnotation(RequestMapping.class);
        String classPath = (classMapping != null && classMapping.value().length > 0)
                ? classMapping.value()[0] : "";

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        String methodPath = "";
        PostMapping postMapping = method.getAnnotation(PostMapping.class);
        if (postMapping != null && postMapping.value().length > 0) {
            methodPath = postMapping.value()[0];
        }
        GetMapping getMapping = method.getAnnotation(GetMapping.class);
        if (getMapping != null && getMapping.value().length > 0) {
            methodPath = getMapping.value()[0];
        }
        RequestMapping reqMapping = method.getAnnotation(RequestMapping.class);
        if (reqMapping != null && reqMapping.value().length > 0) {
            methodPath = reqMapping.value()[0];
        }

        return (classPath + methodPath).replaceAll("/+", "/");
    }

    /** 从参数中提取 JSON 请求体 */
    private String extractRequestBody(Object[] args) {
        if (args == null || args.length == 0) return null;
        for (Object arg : args) {
            if (arg instanceof Map) {
                return toJsonString(arg);
            }
        }
        // 对于非 Map 类型的参数也尝试序列化
        for (Object arg : args) {
            if (arg != null && !(arg instanceof Map)) {
                return toJsonString(arg);
            }
        }
        return null;
    }

    private String toJsonString(Object obj) {
        if (obj == null) return null;
        if (obj instanceof String) return (String) obj;
        try {
            return truncate(JSONUtil.toJsonStr(obj), 4000);
        } catch (Exception e) {
            return truncate(obj.toString(), 4000);
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...(truncated)";
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
