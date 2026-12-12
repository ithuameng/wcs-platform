package com.example.secondhost;

import com.warehouse.wcs.annotation.EnableWcs;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第二宿主（示例）：与 wcs-app 完全不同的基础包，不扫描 com.warehouse.wcs，
 * 也不引入 wcs-app / wcs-kernel-jdbc。
 *
 * <p>内核能力完全由各模块的 AutoConfiguration.imports 与 {@link EnableWcs} 激活；
 * 宿主只需在自己的包里提供端口实现（见 {@link HostKernelAdapters}）与可选的 SPI 覆盖。</p>
 */
@SpringBootApplication
@EnableWcs
public class SecondHostApplication {

    public static void main(String[] args) {
        SpringApplication.run(SecondHostApplication.class, args);
    }
}
