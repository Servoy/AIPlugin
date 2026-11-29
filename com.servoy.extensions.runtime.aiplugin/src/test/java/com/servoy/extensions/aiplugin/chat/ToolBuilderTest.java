package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Function;

import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;

@DisplayName("ToolBuilder")
class ToolBuilderTest
{
	private TestChatBuilder chatBuilder;
	private Function toolFunction;

	@BeforeEach
	void setUp()
	{
		chatBuilder = new TestChatBuilder(mock(IClientPluginAccess.class));
		toolFunction = mock(Function.class);
	}

	private ToolSpecification onlyTool()
	{
		Map<ToolSpecification, ?> tools = chatBuilder.registeredTools();
		assertEquals(1, tools.size());
		return tools.keySet().iterator().next();
	}

	@Test
	@DisplayName("createTool() returns a ToolBuilder and build() returns the chat builder")
	void buildReturnsChatBuilder()
	{
		ToolBuilder<TestChatBuilder> tool = chatBuilder.createTool(toolFunction, "ping", "Ping the server");
		assertNotNull(tool);
		assertSame(chatBuilder, tool.build());
	}

	@Test
	@DisplayName("a tool without parameters is registered without a parameter schema")
	void toolWithoutParameters()
	{
		chatBuilder.createTool(toolFunction, "ping", "Ping the server").build();

		ToolSpecification spec = onlyTool();
		assertEquals("ping", spec.name());
		assertEquals("Ping the server", spec.description());
		assertNull(spec.parameters());
	}

	@Test
	@DisplayName("string, number and boolean parameters are added with their descriptions")
	void parameterTypes()
	{
		chatBuilder.createTool(toolFunction, "search", "Search things")
			.addStringParameter("query", "What to look for", true)
			.addNumberParameter("limit", "Max results", false)
			.addBooleanParameter("exact", "Exact match", false)
			.build();

		ToolSpecification spec = onlyTool();
		var properties = spec.parameters().properties();
		assertEquals(3, properties.size());
		assertTrue(properties.get("query") instanceof JsonStringSchema);
		assertEquals("What to look for", ((JsonStringSchema)properties.get("query")).description());
		assertTrue(properties.get("limit") instanceof JsonNumberSchema);
		assertTrue(properties.get("exact") instanceof JsonBooleanSchema);
	}

	@Test
	@DisplayName("only parameters flagged as required are listed as required")
	void requiredParameters()
	{
		chatBuilder.createTool(toolFunction, "search", "Search things")
			.addStringParameter("query", "What to look for", true)
			.addNumberParameter("limit", "Max results", false)
			.addBooleanParameter("exact", "Exact match", true)
			.build();

		assertEquals(List.of("query", "exact"), onlyTool().parameters().required());
	}

	@Test
	@DisplayName("each registered tool gets an executor")
	void toolGetsExecutor()
	{
		chatBuilder.createTool(toolFunction, "ping", "Ping").build();
		assertNotNull(chatBuilder.registeredTools().values().iterator().next());
	}
}
