package com.inception.volume.core;

import com.inception.volume.core.config.ProvidersConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.boot.autoconfigure.domain.EntityScan;

@Configuration
@ComponentScan(basePackages = "com.inception.volume.core")
@EnableJpaRepositories(basePackages = "com.inception.volume.core.repo")
@EntityScan(basePackages = "com.inception.volume.core.domain")
@EnableConfigurationProperties(ProvidersConfig.class)
public class CoreAutoConfiguration {
}
