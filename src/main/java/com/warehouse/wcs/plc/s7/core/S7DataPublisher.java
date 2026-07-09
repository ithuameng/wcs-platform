package com.warehouse.wcs.plc.s7.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * PLC 数据事件发布器
 *
 * 同时支持两种订阅机制（发布即触达两种）：
 *   1. Spring ApplicationEvent：调用 applicationEventPublisher.publishEvent(event)，
 *      任何加了 @EventListener(PlcDataEvent.class) 的 Bean 都会收到（订阅方式一）。
 *   2. PlcDataListener 注册表：遍历已注册的监听器，按 deviceCode / varName 过滤后调用
 *      onPlcData（订阅方式二）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class S7DataPublisher {

    private static final Logger log = LoggerFactory.getLogger(S7DataPublisher.class);

    private final ApplicationEventPublisher appPublisher;
    private final List<Registration> registrations = new CopyOnWriteArrayList<>();

    public S7DataPublisher(ApplicationEventPublisher appPublisher) {
        this.appPublisher = appPublisher;
    }

    /** 注册监听器（接收全部事件） */
    public void register(PlcDataListener listener) {
        register(listener, null, null);
    }

    /** 注册监听器（按 deviceCode / varName 精确订阅，传 null 表示不限） */
    public void register(PlcDataListener listener, String deviceCode, String varName) {
        registrations.add(new Registration(listener, deviceCode, varName));
        log.info("注册 PLC 数据监听器: device={}, var={}", deviceCode, varName);
    }

    /** 发布事件：同时触达 @EventListener 与 PlcDataListener */
    public void publish(PlcDataEvent event) {
        if (appPublisher != null) {
            appPublisher.publishEvent(event);
        }
        for (Registration r : registrations) {
            if ((r.deviceCode == null || r.deviceCode.equals(event.getDeviceCode()))
                    && (r.varName == null || r.varName.equals(event.getVarName()))) {
                try {
                    r.listener.onPlcData(event);
                } catch (Exception ex) {
                    log.error("PLC 监听器处理事件异常: {}", event, ex);
                }
            }
        }
    }

    private static final class Registration {
        private final PlcDataListener listener;
        private final String deviceCode;
        private final String varName;

        Registration(PlcDataListener listener, String deviceCode, String varName) {
            this.listener = listener;
            this.deviceCode = deviceCode;
            this.varName = varName;
        }
    }
}
