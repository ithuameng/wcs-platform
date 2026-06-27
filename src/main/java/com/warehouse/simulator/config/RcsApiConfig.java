package com.warehouse.simulator.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "rcs")
public class RcsApiConfig {

    private Boolean enabled;

    private String ip;

    private Integer port;

    private String rcsAddOrderUrl;

    private String rcsCancelOrderUrl;

    private Integer timeOut;
}
