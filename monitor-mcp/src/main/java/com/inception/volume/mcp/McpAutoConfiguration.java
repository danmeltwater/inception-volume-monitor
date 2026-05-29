package com.inception.volume.mcp;

import com.inception.volume.mcp.tools.VolumeMcpTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ComponentScan(basePackages = "com.inception.volume.mcp")
public class McpAutoConfiguration {

    @Bean
    public ToolCallbackProvider volumeToolCallbacks(VolumeMcpTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
