package com.inception.volume.app;

import com.inception.volume.alerts.AlertsAutoConfiguration;
import com.inception.volume.api.ApiAutoConfiguration;
import com.inception.volume.collector.CollectorAutoConfiguration;
import com.inception.volume.core.CoreAutoConfiguration;
import com.inception.volume.mcp.McpAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({
        CoreAutoConfiguration.class,
        CollectorAutoConfiguration.class,
        ApiAutoConfiguration.class,
        AlertsAutoConfiguration.class,
        McpAutoConfiguration.class
})
public class MonitorApplication {

    public static void main(String[] args) {
        SpringApplication.run(MonitorApplication.class, args);
    }
}
