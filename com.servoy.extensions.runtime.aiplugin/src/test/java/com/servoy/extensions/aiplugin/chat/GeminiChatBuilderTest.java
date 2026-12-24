package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.plugins.IClientPluginAccess;
import com.servoy.j2db.util.Pair;

import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiTokenCountEstimator;
import dev.langchain4j.service.AiServices;

@DisplayName("GeminiChatBuilder")
class GeminiChatBuilderTest
{
	private GeminiChatBuilder builder;

	@BeforeEach
	void setUp()
	{
		builder = new GeminiChatBuilder(mock(IClientPluginAccess.class));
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
		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("wires the Gemini model with the configured options")
		void wiresModel()
		{
			GoogleAiGeminiStreamingChatModel.GoogleAiGeminiStreamingChatModelBuilder modelBuilder = mock(
				GoogleAiGeminiStreamingChatModel.GoogleAiGeminiStreamingChatModelBuilder.class, RETURNS_SELF);
			GoogleAiGeminiStreamingChatModel model = mock(GoogleAiGeminiStreamingChatModel.class);
			when(modelBuilder.build()).thenReturn(model);

			AiServices<Assistant> aiServices = mock(AiServices.class, RETURNS_SELF);
			when(aiServices.build()).thenReturn(mock(Assistant.class));

			GeminiChatBuilder spiedBuilder = spy(builder);
			doReturn(new Pair<>(aiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			try (MockedStatic<GoogleAiGeminiStreamingChatModel> modelStatic = mockStatic(GoogleAiGeminiStreamingChatModel.class))
			{
				modelStatic.when(GoogleAiGeminiStreamingChatModel::builder).thenReturn(modelBuilder);

				ChatClient client = spiedBuilder.apiKey("key").modelName("gemini-2.5-pro").temperature(0.3).useGoogleSearch(true).build();

				assertNotNull(client);
				assertInstanceOf(ChatClient.class, client);
				verify(modelBuilder).apiKey("key");
				verify(modelBuilder).modelName("gemini-2.5-pro");
				verify(modelBuilder).temperature(0.3);
				verify(modelBuilder).allowGoogleSearch(true);
				verify(aiServices).streamingChatModel(model);
				verify(aiServices, never()).chatMemory(any(ChatMemory.class));
			}
		}

		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("with maxMemoryTokens a token window memory is configured")
		void wiresMemory()
		{
			GoogleAiGeminiStreamingChatModel.GoogleAiGeminiStreamingChatModelBuilder modelBuilder = mock(
				GoogleAiGeminiStreamingChatModel.GoogleAiGeminiStreamingChatModelBuilder.class, RETURNS_SELF);
			when(modelBuilder.build()).thenReturn(mock(GoogleAiGeminiStreamingChatModel.class));

			AiServices<Assistant> aiServices = mock(AiServices.class, RETURNS_SELF);
			when(aiServices.build()).thenReturn(mock(Assistant.class));

			GeminiChatBuilder spiedBuilder = spy(builder);
			doReturn(new Pair<>(aiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			try (MockedStatic<GoogleAiGeminiStreamingChatModel> modelStatic = mockStatic(GoogleAiGeminiStreamingChatModel.class);
				MockedStatic<GoogleAiGeminiTokenCountEstimator> estimatorStatic = mockStatic(GoogleAiGeminiTokenCountEstimator.class, RETURNS_DEEP_STUBS);
				MockedStatic<TokenWindowChatMemory> memoryStatic = mockStatic(TokenWindowChatMemory.class, RETURNS_DEEP_STUBS))
			{
				modelStatic.when(GoogleAiGeminiStreamingChatModel::builder).thenReturn(modelBuilder);

				ChatClient client = spiedBuilder.apiKey("key").maxMemoryTokens(4096).build();

				assertNotNull(client);
				estimatorStatic.verify(GoogleAiGeminiTokenCountEstimator::builder);
				memoryStatic.verify(TokenWindowChatMemory::builder);
			}
		}
	}
}
