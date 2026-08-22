package com.warehouse.wcs.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.annotation.AuditOperation;
import com.warehouse.wcs.entity.AuditLogEntity;
import com.warehouse.wcs.service.AuditLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;

/**
 * 操作审计日志 AOP 切面
 *
 * 拦截标注了 @AuditOperation 的方法，自动记录：
 *   - 操作人（从请求 Header: X-Operator 获取）
 *   - 操作类型、目标类型（来自注解）
 *   - 请求参数（JSON）
 *   - 是否成功、耗时、错误信息
 */
@Aspect
@Component
public class AuditLogAspect {

    private final AuditLogService auditLogService;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public AuditLogAspect(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Around("@annotation(auditOperation)")
    public Object around(ProceedingJoinPoint joinPoint, AuditOperation auditOperation) throws Throwable {
        AuditLogEntity entity = new AuditLogEntity();
        entity.setOperateType(auditOperation.operateType());
        entity.setTargetType(auditOperation.targetType());
        entity.setDescription(auditOperation.description());
        entity.setCreateTime(LocalDateTime.now());

        // 获取操作人
        String operator = getOperator();
        entity.setOperator(operator != null ? operator : "anonymous");

        // 获取客户端 IP
        String clientIp = getClientIp();
        entity.setClientIp(clientIp);

        // 记录请求参数
        if (auditOperation.logParams()) {
            try {
                MethodSignature signature = (MethodSignature) joinPoint.getSignature();
                String[] paramNames = signature.getParameterNames();
                Object[] paramValues = joinPoint.getArgs();
                if (paramNames != null && paramValues != null) {
                    StringBuilder sb = new StringBuilder("{");
                    for (int i = 0; i < paramNames.length; i++) {
                        if (i > 0) sb.append(", ");
                        sb.append("\"").append(paramNames[i]).append("\":");
                        try {
                            // 对于 MultipartFile 等二进制参数，跳过序列化
                            if (paramValues[i] != null && paramValues[i].getClass().getName().startsWith("org.springframework.web.multipart")) {
                                sb.append("\"[Binary]\"");
                            } else {
                                sb.append(OBJECT_MAPPER.writeValueAsString(paramValues[i]));
                            }
                        } catch (Exception e) {
                            sb.append("\"[serialize error]\"");
                        }
                    }
                    sb.append("}");
                    String json = sb.toString();
                    if (json.length() > 2000) {
                        json = json.substring(0, 2000) + "...";
                    }
                    entity.setRequestParams(json);
                }
            } catch (Exception ignored) {
            }
        }

        long startTime = System.currentTimeMillis();
        Object result;
        try {
            result = joinPoint.proceed();
            entity.setSuccess(1);
            entity.setDurationMs(Math.toIntExact(System.currentTimeMillis() - startTime));

            // 记录返回结果
            if (auditOperation.logResult() && result != null) {
                try {
                    String resultJson = OBJECT_MAPPER.writeValueAsString(result);
                    if (resultJson.length() > 1000) {
                        resultJson = resultJson.substring(0, 1000) + "...";
                    }
                    entity.setAfterData(resultJson);
                } catch (Exception ignored) {
                }
            }
        } catch (Throwable e) {
            entity.setSuccess(0);
            entity.setDurationMs(Math.toIntExact(System.currentTimeMillis() - startTime));
            entity.setErrorMessage(e.getMessage() != null && e.getMessage().length() > 500
                    ? e.getMessage().substring(0, 500) : e.getMessage());
            throw e;
        } finally {
            auditLogService.save(entity);
        }

        return result;
    }

    private String getOperator() {
        try {
            RequestAttributes ra = RequestContextHolder.getRequestAttributes();
            if (ra != null) {
                HttpServletRequest request = ((ServletRequestAttributes) ra).getRequest();
                return request.getHeader("X-Operator");
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String getClientIp() {
        try {
            RequestAttributes ra = RequestContextHolder.getRequestAttributes();
            if (ra != null) {
                HttpServletRequest request = ((ServletRequestAttributes) ra).getRequest();
                String forwarded = request.getHeader("X-Forwarded-For");
                if (forwarded != null && !forwarded.isEmpty()) {
                    return forwarded.split(",")[0].trim();
                }
                return request.getRemoteAddr();
            }
        } catch (Exception ignored) {
        }
        return "unknown";
    }
}
