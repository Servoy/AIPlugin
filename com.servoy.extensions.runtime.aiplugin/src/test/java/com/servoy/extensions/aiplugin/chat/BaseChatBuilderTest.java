package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.extensions.aiplugin.tools.builtin.ServoyBuiltInTools;
import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.service.tool.ToolProvider;

@DisplayName("BaseChatBuilder")
class BaseChatBuilderTest
{
	private TestChatBuilder builder;

	@BeforeEach
	void setUp()
	{
		builder = new TestChatBuilder(mock(IClientPluginAccess.class));
	}

	@Test
	@DisplayName("fluent setters return the builder itself")
	void fluentSetters()
	{
		assertSame(builder, builder.useBuiltInTools(true));
		assertSame(builder, builder.maxMemoryTokens(1000));
		assertSame(builder, builder.addSystemMessage("be brief"));
	}

	@Test
	@DisplayName("maxMemoryTokens is stored for the provider builders")
	void maxMemoryTokensStored()
	{
		builder.maxMemoryTokens(2048);
		assertEquals(2048, builder.tokens);
	}

	@Test
	@DisplayName("createTool() and createMCPClient() return configured sub builders")
	void subBuilders()
	{
		assertNotNull(builder.createTool(mock(org.mozilla.javascript.Function.class), "t", "d"));
		assertNotNull(builder.createMCPClient());
	}

	@Test
	@DisplayName("without MCP clients the closeable list is null and no tool provider is set")
	void noMcpClients()
	{
		TestChatBuilder.Assembled assembled = builder.assemble();
		assertNull(assembled.result().getRight());
		assertSame(assembled.aiServices(), assembled.result().getLeft());
		verify(assembled.aiServices(), never()).toolProvider(any(ToolProvider.class));
		verify(assembled.aiServices(), never()).systemMessageProvider(any());
	}

	@Test
	@DisplayName("built-in tools are only registered when enabled")
	void builtInTools()
	{
		TestChatBuilder.Assembled off = builder.assemble();
		verify(off.aiServices(), never()).tools(any(ServoyBuiltInTools.class));

		builder.useBuiltInTools(true);
		TestChatBuilder.Assembled on = builder.assemble();
		verify(on.aiServices()).tools(any(ServoyBuiltInTools.class));
	}

	@Test
	@DisplayName("the system message is provided to the assistant")
	@SuppressWarnings("unchecked")
	void systemMessage()
	{
		builder.addSystemMessage("be brief");
		TestChatBuilder.Assembled assembled = builder.assemble();

		ArgumentCaptor<Function<Object, String>> captor = ArgumentCaptor.forClass(Function.class);
		verify(assembled.aiServices()).systemMessageProvider(captor.capture());
		assertEquals("be brief", captor.getValue().apply(new Object()));
	}

	@Test
	@DisplayName("a registered tool function is exposed to the assistant")
	void registeredToolsExposed()
	{
		builder.createTool(mock(org.mozilla.javascript.Function.class), "ping", "Ping").build();
		assertTrue(builder.registeredTools().keySet().stream().anyMatch(spec -> spec.name().equals("ping")));
	}
}
