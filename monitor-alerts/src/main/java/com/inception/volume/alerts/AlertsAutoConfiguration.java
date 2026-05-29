package com.inception.volume.alerts;

import com.inception.volume.alerts.config.AlertProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ComponentScan(basePackages = "com.inception.volume.alerts")
@EnableConfigurationProperties(AlertProperties.class)
public class AlertsAutoConfiguration {
}
