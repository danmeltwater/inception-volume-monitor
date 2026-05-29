package com.inception.volume.collector;

import com.inception.volume.collector.client.MeltwaterProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@ComponentScan(basePackages = "com.inception.volume.collector")
@EnableConfigurationProperties(MeltwaterProperties.class)
@EnableScheduling
public class CollectorAutoConfiguration {
}
