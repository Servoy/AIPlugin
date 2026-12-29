package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;

import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import dev.langchain4j.service.AiServices;

@DisplayName("GeminiChatBuilder")
class GeminiChatBuilderTest
{
	private AiServices<Assistant> aiServices;

	private GeminiChatBuilder builder;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp()
	{
		aiServices = mock(AiServices.class, RETURNS_SELF);
		when(aiServices.build()).thenReturn(mock(Assistant.class));
		// the AiServices lookup is the seam of BaseChatBuilder: only that lookup is replaced
		builder = new GeminiChatBuilder(mock(IClientPluginAccess.class))
		{
			@Override
			AiServices<Assistant> newAiServices()
			{
				return aiServices;
			}
		};
	}

	@Nested
	@DisplayName("Fluent API")
	class FluentApi
	{
		@Test
		@DisplayName("all setters return the builder")
		void settersReturnSelf()
		{
			assertSame(builder, builder.apiKey("key"));
			assertSame(builder, builder.modelName("gemini-2.5-pro"));
			assertSame(builder, builder.temperature(0.3));
			assertSame(builder, builder.useGoogleSearch(true));
		}
	}

	@Nested
	@DisplayName("build()")
	class Build
	{
		@Test
		@DisplayName("wires the Gemini model with the configured options")
		void wiresModel()
		{
			ChatClient client = builder.apiKey("key").modelName("gemini-2.5-pro").temperature(0.3).useGoogleSearch(true).build();

			assertNotNull(client);
			ArgumentCaptor<StreamingChatModel> model = ArgumentCaptor.forClass(StreamingChatModel.class);
			verify(aiServices).streamingChatModel(model.capture());
			GoogleAiGeminiStreamingChatModel gemini = assertInstanceOf(GoogleAiGeminiStreamingChatModel.class, model.getValue());
			assertEquals("gemini-2.5-pro", gemini.defaultRequestParameters().modelName());
			assertEquals(Double.valueOf(0.3), gemini.defaultRequestParameters().temperature());
			verify(aiServices, never()).chatMemory(any(ChatMemory.class));
		}

		@Test
		@DisplayName("with maxMemoryTokens a token window memory is configured")
		void wiresMemory()
		{
			ChatClient client = builder.apiKey("key").maxMemoryTokens(4096).build();

			assertNotNull(client);
			verify(aiServices).chatMemory(any(TokenWindowChatMemory.class));
		}
	}
}
