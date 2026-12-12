package com.example.secondhost;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.kernel.port.OrderPoolProvider;
import com.warehouse.wcs.kernel.port.TaskStepRuntimePort;
import com.warehouse.wcs.kernel.port.UnownedLockPort;
import com.warehouse.wcs.service.SequenceService;
import com.warehouse.wcs.service.task.OpsTaskRouter;
import com.warehouse.wcs.service.task.TaskEntryService;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.PositionPort;
import com.warehouse.wcs.spi.RobotTagResolver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 第二宿主集成验证：基础包为 com.example.secondhost，未引入 wcs-app 与 wcs-kernel-jdbc，
 * 内核仅靠自动配置激活；宿主提供的端口/SPI 正常参与装配。
 */
@SpringBootTest(classes = {SecondHostApplication.class, SecondHostIntegrationTest.HostPortDoubles.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SecondHostIntegrationTest {

    @Autowired
    private ApplicationContext context;

    /**
     * 存储/设备相关的大端口在真实宿主中由自己的适配层实现；示例用测试替身占位，
     * 目的是验证内核在「无 JDBC 适配层」时仍可启动与注入。
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class HostPortDoubles {
        @Bean
        UnownedLockPort positionPort() {
            return mock(UnownedLockPort.class);
        }

        @Bean
        TaskPlanStorePort taskPlanStorePort() {
            return mock(TaskPlanStorePort.class);
        }

        @Bean
        AgvDriver agvDriver() {
            return mock(AgvDriver.class);
        }

        @Bean
        ExceptionCommandPort exceptionCommandPort() {
            return mock(ExceptionCommandPort.class);
        }

        @Bean
        TaskStepRuntimePort taskStepRuntimePort() {
            return mock(TaskStepRuntimePort.class);
        }

        @Bean
        OrderPoolProvider orderPoolProvider() {
            return mock(OrderPoolProvider.class);
        }

        @Bean
        SequenceService sequenceService() {
            return mock(SequenceService.class);
        }
    }

    @Test
    void kernelStartsWithoutAppOrJdbcAdapter() {
        assertThat(context.getBean(TaskEntryService.class)).isNotNull();
        assertThat(context.getBean(OpsTaskRouter.class)).isNotNull();
        assertThat(context.getBean(DirectionRegistry.class)).isNotNull();
        assertThat(context.getBeanNamesForType(PositionPort.class)).isNotEmpty();
    }

    @Test
    void hostSpiOverridesStarterDefault() {
        RobotTagResolver resolver = context.getBean(RobotTagResolver.class);
        assertThat(resolver.robotTag("CARRY")).isEqualTo("HOST_CARRY");
    }

    @Test
    void hostAdapterIsTheInjectedPositionPort() {
        assertThat(context.getBean(PositionPort.class))
                .isSameAs(context.getBean(UnownedLockPort.class));
    }
}
