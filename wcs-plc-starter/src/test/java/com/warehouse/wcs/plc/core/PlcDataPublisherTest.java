package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.enums.PlcDataType;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link PlcDataPublisher} 单测：注册、按设备/变量过滤、Spring 事件同时发布、
 * 以及单个监听器异常不中断其它监听器。
 */
class PlcDataPublisherTest {

    @Test
    void publish_notifiesAllAndFilteredListenersAndAppEvent() {
        ApplicationEventPublisher app = mock(ApplicationEventPublisher.class);
        PlcDataPublisher pub = new PlcDataPublisher(app);
        PlcDataListener all = mock(PlcDataListener.class);
        PlcDataListener filtered = mock(PlcDataListener.class);
        pub.register(all);
        pub.register(filtered, "D1", "v1");

        PlcDataEvent e = new PlcDataEvent("D1", "v1", "addr", PlcDataType.BOOL, true, false, 0L);
        pub.publish(e);

        verify(all).onPlcData(e);
        verify(filtered).onPlcData(e);
        verify(app).publishEvent(e);
    }

    @Test
    void publish_filteredListenerReceivesOnlyMatchingDeviceAndVar() {
        ApplicationEventPublisher app = mock(ApplicationEventPublisher.class);
        PlcDataPublisher pub = new PlcDataPublisher(app);
        PlcDataListener filtered = mock(PlcDataListener.class);
        pub.register(filtered, "D1", "v1");

        pub.publish(new PlcDataEvent("D2", "v1", "addr", PlcDataType.BOOL, true, false, 0L));
        pub.publish(new PlcDataEvent("D1", "v2", "addr", PlcDataType.BOOL, true, false, 0L));
        verify(filtered, never()).onPlcData(any());

        pub.publish(new PlcDataEvent("D1", "v1", "addr", PlcDataType.BOOL, true, false, 0L));
        verify(filtered, times(1)).onPlcData(any());
    }

    @Test
    void publish_listenerExceptionDoesNotStopOthers() {
        ApplicationEventPublisher app = mock(ApplicationEventPublisher.class);
        PlcDataPublisher pub = new PlcDataPublisher(app);
        PlcDataListener bad = mock(PlcDataListener.class);
        PlcDataListener good = mock(PlcDataListener.class);
        doThrow(new RuntimeException("boom")).when(bad).onPlcData(any());
        pub.register(bad);
        pub.register(good);

        pub.publish(new PlcDataEvent("D1", "v1", "a", PlcDataType.BOOL, true, false, 0L));

        verify(good).onPlcData(any()); // 未被异常中断
    }
}
