package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.plugins.IClientPluginAccess;

@DisplayName("MCPClientBuilder")
class MCPClientBuilderTest
{
	private TestChatBuilder chatBuilder;
	private MCPClientBuilder<TestChatBuilder> mcp;

	@BeforeEach
	void setUp()
	{
		chatBuilder = new TestChatBuilder(mock(IClientPluginAccess.class));
		mcp = chatBuilder.createMCPClient();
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
		@DisplayName("STDIO accepts a command with or without environment")
		void stdioAccepted()
		{
			assertSame(mcp, mcp.connectViaSTDIO(new String[] { "node", "server.js" }));
			assertSame(mcp, mcp.connectViaSTDIO(new String[] { "node", "server.js" }, Map.of("KEY", "value")));
		}

		@Test
		@DisplayName("StreamableHTTP requires a url")
		void httpRequiresUrl()
		{
			assertThrows(RuntimeException.class, () -> mcp.connectViaStreamableHTTP(null));
			assertThrows(RuntimeException.class, () -> mcp.connectViaStreamableHTTP(""));
		}

		@Test
		@DisplayName("every StreamableHTTP overload returns the builder")
		void httpOverloads()
		{
			String url = "https://mcp.example.com";
			assertSame(mcp, mcp.connectViaStreamableHTTP(url));
			assertSame(mcp, mcp.connectViaStreamableHTTP(url, Map.of("Authorization", "Bearer x")));
			assertSame(mcp, mcp.connectViaStreamableHTTP(url, null, 5000));
			assertSame(mcp, mcp.connectViaStreamableHTTP(url, null, 5000, true));
			assertSame(mcp, mcp.connectViaStreamableHTTP(url, null, 5000, true, true));
			assertSame(mcp, mcp.connectViaStreamableHTTP(url, null, 5000, true, true, true));
		}
	}

	@Nested
	@DisplayName("optional settings")
	class Settings
	{
		@Test
		@DisplayName("all optional settings return the builder for chaining")
		void fluentSettings()
		{
			assertDoesNotThrow(() -> {
				MCPClientBuilder<TestChatBuilder> result = mcp.autoHealthCheck(false)
					.autoHealthCheckInterval(1000)
					.cacheResourceList(false)
					.cacheToolList(false)
					.clientName("servoy")
					.clientVersion("2.0")
					.initializationTimeout(2000)
					.pingTimeout(500)
					.protocolVersion("2024-11-05")
					.reconnectInterval(1500)
					.resourcesTimeout(3000)
					.toolExecutionTimeout(4000)
					.toolExecutionTimeoutErrorMessage("too slow")
					.toolFilters(new String[] { "search", "read" });
				assertSame(mcp, result);
			});
		}

		@Test
		@SuppressWarnings("unchecked")
		@DisplayName("roots are translated from name/uri maps")
		void roots()
		{
			Map<String, String> root = Map.of("name", "project", "uri", "file:///work");
			assertSame(mcp, mcp.roots(new Map[] { root }));
		}
	}

	@Test
	@DisplayName("build() without a configured transport fails with a helpful message")
	void buildWithoutTransport()
	{
		RuntimeException e = assertThrows(RuntimeException.class, () -> mcp.build());
		assertTrue(e.getMessage().contains("connectVia"));
	}
}
