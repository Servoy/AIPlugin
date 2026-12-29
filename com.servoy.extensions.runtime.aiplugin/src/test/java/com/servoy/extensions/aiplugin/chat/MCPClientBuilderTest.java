package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpRoot;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import dev.langchain4j.service.tool.ToolProvider;

@DisplayName("MCPClientBuilder")
class MCPClientBuilderTest
{
	private TestChatBuilder chatBuilder;
	private DefaultMcpClient.Builder clientBuilder;
	private MCPClientBuilder<TestChatBuilder> mcp;

	@BeforeEach
	void setUp()
	{
		chatBuilder = new TestChatBuilder(mock(IClientPluginAccess.class));
		// the MCP client builder is handed in (package-private constructor), so the test sees which settings reach it
		clientBuilder = mock(DefaultMcpClient.Builder.class, RETURNS_SELF);
		mcp = new MCPClientBuilder<>(chatBuilder, clientBuilder);
	}

	private McpTransport configuredTransport()
	{
		ArgumentCaptor<McpTransport> transport = ArgumentCaptor.forClass(McpTransport.class);
		verify(clientBuilder).transport(transport.capture());
		return transport.getValue();
	}

	@Nested
	@DisplayName("transport configuration")
	class Transport
	{
		@Test
		@DisplayName("STDIO requires a command")
		void stdioRequiresCommand()
		{
			assertThrows(RuntimeException.class, () -> mcp.connectViaSTDIO(null));
			assertThrows(RuntimeException.class, () -> mcp.connectViaSTDIO(new String[0]));
			assertThrows(RuntimeException.class, () -> mcp.connectViaSTDIO(new String[0], Map.of()));
		}

		@Test
		@DisplayName("STDIO configures a stdio transport on the client")
		void stdioConfiguresTransport()
		{
			assertSame(mcp, mcp.connectViaSTDIO(new String[] { "node", "server.js" }, Map.of("KEY", "value")));
			assertInstanceOf(StdioMcpTransport.class, configuredTransport());
		}

		@Test
		@DisplayName("StreamableHTTP requires a url")
		void httpRequiresUrl()
		{
			assertThrows(RuntimeException.class, () -> mcp.connectViaStreamableHTTP(null));
			assertThrows(RuntimeException.class, () -> mcp.connectViaStreamableHTTP(""));
		}

		@Test
		@DisplayName("StreamableHTTP configures a streamable http transport on the client")
		void httpConfiguresTransport()
		{
			assertSame(mcp, mcp.connectViaStreamableHTTP("https://mcp.example.com", Map.of("Authorization", "Bearer x"), 5000, true, true, true));
			assertInstanceOf(StreamableHttpMcpTransport.class, configuredTransport());
		}
	}

	@Nested
	@DisplayName("optional settings")
	class Settings
	{
		@Test
		@DisplayName("timeouts and intervals are passed to the client as durations in milliseconds")
		void durationsAreMilliseconds()
		{
			mcp.autoHealthCheckInterval(1000).initializationTimeout(2000).pingTimeout(500).reconnectInterval(1500)
				.resourcesTimeout(3000).toolExecutionTimeout(4000);

			verify(clientBuilder).autoHealthCheckInterval(Duration.ofMillis(1000));
			verify(clientBuilder).initializationTimeout(Duration.ofMillis(2000));
			verify(clientBuilder).pingTimeout(Duration.ofMillis(500));
			verify(clientBuilder).reconnectInterval(Duration.ofMillis(1500));
			verify(clientBuilder).resourcesTimeout(Duration.ofMillis(3000));
			verify(clientBuilder).toolExecutionTimeout(Duration.ofMillis(4000));
		}

		@Test
		@DisplayName("flags, names and messages are passed to the client unchanged")
		void valuesArePassedThrough()
		{
			mcp.autoHealthCheck(false).cacheResourceList(false).cacheToolList(false).clientName("servoy").clientVersion("2.0")
				.protocolVersion("2024-11-05").toolExecutionTimeoutErrorMessage("too slow");

			verify(clientBuilder).autoHealthCheck(false);
			verify(clientBuilder).cacheResourceList(false);
			verify(clientBuilder).cacheToolList(false);
			verify(clientBuilder).clientName("servoy");
			verify(clientBuilder).clientVersion("2.0");
			verify(clientBuilder).protocolVersion("2024-11-05");
			verify(clientBuilder).toolExecutionTimeoutErrorMessage("too slow");
		}

		@Test
		@SuppressWarnings("unchecked")
		@DisplayName("roots are translated from name/uri maps")
		void roots()
		{
			Map<String, String> root = Map.of("name", "project", "uri", "file:///work");
			assertSame(mcp, mcp.roots(new Map[] { root }));
			verify(clientBuilder).roots(List.of(new McpRoot("project", "file:///work")));
		}
	}

	@Nested
	@DisplayName("build()")
	class Build
	{
		@Test
		@DisplayName("without a configured transport it fails with a helpful message")
		void buildWithoutTransport()
		{
			RuntimeException e = assertThrows(RuntimeException.class, () -> mcp.build());
			assertTrue(e.getMessage().contains("connectVia"));
		}

		@Test
		@DisplayName("hands the built client to the chat builder and returns it")
		void buildHandsClientToChatBuilder()
		{
			DefaultMcpClient client = mock(DefaultMcpClient.class);
			when(clientBuilder.build()).thenReturn(client);
			mcp.connectViaSTDIO(new String[] { "node", "server.js" });

			assertSame(chatBuilder, mcp.build());
			verify(chatBuilder.assemble().aiServices()).toolProvider(any(ToolProvider.class));
		}
	}
}
