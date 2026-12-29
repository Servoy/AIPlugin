package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.servoy.j2db.plugins.IClientPluginAccess;


import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.service.AiServices;
import org.mozilla.javascript.Function;

@ExtendWith(MockitoExtension.class)
@DisplayName("AnthropicChatBuilder")
class AnthropicChatBuilderTest
{
	@Mock
	private IClientPluginAccess access;

	private AiServices<Assistant> aiServices;

	private AnthropicChatBuilder builder;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp()
	{
		aiServices = mock(AiServices.class, RETURNS_SELF);
		lenient().when(aiServices.build()).thenReturn(mock(Assistant.class));
		// the AiServices lookup is the seam of BaseChatBuilder: only that lookup is replaced
		builder = new AnthropicChatBuilder(access)
		{
			@Override
			AiServices<Assistant> newAiServices()
			{
				return aiServices;
			}
		};
	}

	/**
	 * Builds the client and returns the model that the builder handed to the assistant.
	 */
	private AnthropicStreamingChatModel builtModel()
	{
		builder.build();
		ArgumentCaptor<StreamingChatModel> model = ArgumentCaptor.forClass(StreamingChatModel.class);
		verify(aiServices).streamingChatModel(model.capture());
		return assertInstanceOf(AnthropicStreamingChatModel.class, model.getValue());
	}

	@Nested
	@DisplayName("Fluent API")
	class FluentApi
	{
		@Test
		@DisplayName("apiKey() returns this builder instance")
		void apiKeyReturnsSelf()
		{
			AnthropicChatBuilder result = builder.apiKey("test-key");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("modelName() returns this builder instance")
		void modelNameReturnsSelf()
		{
			AnthropicChatBuilder result = builder.modelName("claude-opus-4");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("temperature() returns this builder instance")
		void temperatureReturnsSelf()
		{
			AnthropicChatBuilder result = builder.temperature(0.7);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("fluent chaining works across all setters")
		void fluentChainingWorks()
		{
			AnthropicChatBuilder result = builder
				.apiKey("key")
				.modelName("claude-sonnet-5")
				.temperature(0.5);
			assertSame(builder, result);
		}
	}

	@Nested
	@DisplayName("Default values")
	class DefaultValues
	{
		@Test
		@DisplayName("the model has the default name claude-sonnet-5 and no temperature")
		void defaultModelNameAndTemperature()
		{
			builder.apiKey("key");
			ChatRequestParameters parameters = builtModel().defaultRequestParameters();
			assertEquals("claude-sonnet-5", parameters.modelName());
			assertNull(parameters.temperature());
		}
	}

	@Nested
	@DisplayName("Configured values")
	class ConfiguredValues
	{
		@Test
		@DisplayName("apiKey() is used to build the model")
		void apiKeyIsUsed()
		{
			builder.apiKey("my-secret-key");
			assertDoesNotThrow(() -> builtModel());
		}

		@Test
		@DisplayName("modelName() sets the name of the model")
		void modelNameIsUsed()
		{
			builder.apiKey("key").modelName("claude-opus-4");
			assertEquals("claude-opus-4", builtModel().defaultRequestParameters().modelName());
		}

		@Test
		@DisplayName("temperature() sets the temperature of the model")
		void temperatureIsUsed()
		{
			builder.apiKey("key").temperature(0.9);
			assertEquals(Double.valueOf(0.9), builtModel().defaultRequestParameters().temperature());
		}

		@Test
		@DisplayName("temperature() accepts null")
		void temperatureAcceptsNull()
		{
			builder.apiKey("key").temperature(0.5).temperature(null);
			assertNull(builtModel().defaultRequestParameters().temperature());
		}
	}

	@Nested
	@DisplayName("Inheritance")
	class Inheritance
	{
		@Test
		@DisplayName("extends BaseChatBuilder")
		void extendsBaseChatBuilder()
		{
			assertInstanceOf(BaseChatBuilder.class, builder);
		}

		@Test
		@DisplayName("maxMemoryTokens() is inherited and returns correct type")
		void maxMemoryTokensInherited()
		{
			AnthropicChatBuilder result = builder.maxMemoryTokens(4096);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("useBuiltInTools() is inherited and returns correct type")
		void useBuiltInToolsInherited()
		{
			AnthropicChatBuilder result = builder.useBuiltInTools(true);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("addSystemMessage() is inherited and returns correct type")
		void addSystemMessageInherited()
		{
			AnthropicChatBuilder result = builder.addSystemMessage("You are a helpful assistant.");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("maxMemoryTokens sets tokens field in base class")
		void maxMemoryTokensSetsField()
		{
			builder.maxMemoryTokens(8192);
			assertEquals(Integer.valueOf(8192), builder.tokens);
		}

		@Test
		@DisplayName("createTool() is inherited and returns correct type")
		void createToolInherited()
		{
			Function mockFunction = mock(Function.class);
			ToolBuilder<AnthropicChatBuilder> result = builder.createTool(mockFunction, "testTool", "A test tool");
			assertNotNull(result);
			assertInstanceOf(ToolBuilder.class, result);
		}

		@Test
		@DisplayName("createMCPClient() is inherited and returns correct type")
		void createMCPClientInherited()
		{
			MCPClientBuilder<AnthropicChatBuilder> result = builder.createMCPClient();
			assertNotNull(result);
			assertInstanceOf(MCPClientBuilder.class, result);
		}
	}

	@Nested
	@DisplayName("build()")
	class Build
	{
		@Test
		@DisplayName("throws when apiKey is null")
		void throwsWhenApiKeyIsNull()
		{
			builder.modelName("claude-sonnet-5");
			assertThrows(Exception.class, () -> builder.build());
		}

		@Test
		@DisplayName("build() returns a non-null ChatClient with the model and without memory")
		void buildReturnsNonNullChatClient()
		{
			ChatClient result = builder.apiKey("sk-ant-test-key-1234567890").modelName("claude-sonnet-5").build();

			assertNotNull(result);
			verify(aiServices).streamingChatModel(any(AnthropicStreamingChatModel.class));
			verify(aiServices, never()).chatMemory(any(ChatMemory.class));
		}

		@Test
		@DisplayName("build() with maxMemoryTokens configures a token window memory")
		void buildWithMaxMemoryTokensWiresTokenMemory()
		{
			ChatClient result = builder.apiKey("sk-ant-test-key-1234567890").modelName("claude-sonnet-5").maxMemoryTokens(4096).build();

			assertNotNull(result);
			verify(aiServices).chatMemory(any(TokenWindowChatMemory.class));
		}
	}
}
