package com.warehouse.wcs.annotation;

import java.lang.annotation.*;

/**
 * 操作审计日志注解
 *
 * 标注在需要审计的 Controller 方法上，AOP 自动采集操作记录。
 *
 * 使用示例：
 *   @AuditOperation(operateType = "UPDATE", targetType = "DEVICE", description = "停用设备")
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditOperation {

    /** 操作类型：CREATE / UPDATE / DELETE / CONNECT / DISCONNECT / WRITE_VAR / TOGGLE 等 */
    String operateType();

    /** 目标对象类型：DEVICE / VARIABLE / RULE / PRODUCT */
    String targetType();

    /** 操作描述（支持 SpEL 表达式，如 "'删除设备: ' + #deviceCode"） */
    String description() default "";

    /** 是否记录请求参数，默认 true */
    boolean logParams() default true;

    /** 是否记录返回结果，默认 false */
    boolean logResult() default false;
}
