# monitor-mcp

Spring AI **MCP server** that exposes the query API as tools an LLM client
(Claude Desktop, Cursor, etc.) can call directly. Built on
`spring-ai-starter-mcp-server-webmvc`.

## Tools

| Tool                | Signature                                                                        | Returns                              |
|---------------------|----------------------------------------------------------------------------------|--------------------------------------|
| `getVolume`         | `(provider, source, mediaType, from, to, granularity)`                          | Aggregated time series               |
| `getDelta`          | `(provider, source, mediaType, window, compareTo)`                              | Current vs baseline delta            |
| `getTopDrops`       | `(window, limit)`                                                                | Biggest drops                        |
| `listProviders`     | `()`                                                                             | Configured providers                 |
| `describeIncident`  | `(provider, source, from, to)`                                                  | Templated written summary using stored counts. **No LLM call inside the tool** — it just shapes structured context the caller's LLM will reason over. |

All tools live in `VolumeMcpTools` and are annotated with Spring AI's
`@Tool` / `@ToolParam`. They are registered via a
`MethodToolCallbackProvider` bean in `McpAutoConfiguration`.

## Transports

Spring AI exposes the server over **stdio** and **SSE**. SSE is the default
for the bundled WebMVC starter; the SSE endpoint is `/sse` with the message
endpoint at `/mcp/message`.

> **Note.** The Spring AI WebMVC MCP starter shares the main application port
> (`8080`). The `application.yml` lists `8081` for documentation/future use;
> if you need true port isolation you'll currently need a separate Spring
> Boot context. Stdio mode is the supported way to isolate from the REST API.

## Claude Desktop config

### SSE

```json
{
  "mcpServers": {
    "inception-volume-monitor": {
      "transport": "sse",
      "url": "http://localhost:8080/sse"
    }
  }
}
```

### stdio

```json
{
  "mcpServers": {
    "inception-volume-monitor": {
      "command": "java",
      "args": [
        "--enable-preview",
        "-jar", "/path/to/inception-volume-monitor.jar",
        "--spring.ai.mcp.server.stdio=true",
        "--spring.main.web-application-type=none"
      ],
      "env": {
        "SPRING_DATASOURCE_URL": "jdbc:postgresql://localhost:5432/inception",
        "SPRING_DATASOURCE_USERNAME": "inception",
        "SPRING_DATASOURCE_PASSWORD": "inception"
      }
    }
  }
}
```

## Configuration

```yaml
spring:
  ai:
    mcp:
      server:
        name: inception-volume-monitor
        version: 0.1.0
        stdio: false
        sse-message-endpoint: /mcp/message
```
