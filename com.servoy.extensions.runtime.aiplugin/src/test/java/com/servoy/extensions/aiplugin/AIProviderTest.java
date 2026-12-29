package com.servoy.extensions.aiplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.servoy.extensions.aiplugin.chat.AnthropicChatBuilder;
import com.servoy.extensions.aiplugin.chat.BedrockChatBuilder;
import com.servoy.extensions.aiplugin.chat.ChatClient;
import com.servoy.extensions.aiplugin.chat.GeminiChatBuilder;
import com.servoy.extensions.aiplugin.chat.MCPClientBuilder;
import com.servoy.extensions.aiplugin.chat.OpenAiChatBuilder;
import com.servoy.extensions.aiplugin.chat.ToolBuilder;
import com.servoy.extensions.aiplugin.embedding.EmbeddingModel;
import com.servoy.extensions.aiplugin.embedding.EmbeddingStore;
import com.servoy.extensions.aiplugin.embedding.GeminiEmbeddingModelBuilder;
import com.servoy.extensions.aiplugin.embedding.OpenAiEmbeddingModelBuilder;
import com.servoy.j2db.dataprocessing.IDatabaseManager;
import com.servoy.j2db.plugins.IClientPluginAccess;

@DisplayName("AIProvider")
class AIProviderTest
{
	private IClientPluginAccess access;
	private AIProvider provider;

	@BeforeEach
	void setUp()
	{
		access = mock(IClientPluginAccess.class);
		provider = new AIProvider(access);
	}

	@Nested
	@DisplayName("builders")
	class Builders
	{
		@Test
		@DisplayName("every chat builder factory returns its own builder type")
		void chatBuilders()
		{
			assertInstanceOf(GeminiChatBuilder.class, provider.createGeminiChatBuilder());
			assertInstanceOf(OpenAiChatBuilder.class, provider.createOpenAiChatBuilder());
			assertInstanceOf(AnthropicChatBuilder.class, provider.createAnthropicChatBuilder());
			assertInstanceOf(BedrockChatBuilder.class, provider.createBedrockChatBuilder());
		}

		@Test
		@DisplayName("every embedding builder factory returns its own builder type")
		void embeddingBuilders()
		{
			assertInstanceOf(GeminiEmbeddingModelBuilder.class, provider.createGeminiEmbeddingModelBuilder());
			assertInstanceOf(OpenAiEmbeddingModelBuilder.class, provider.createOpenAiEmbeddingModelBuilder());
		}

		@Test
		@DisplayName("each call returns a new builder")
		void newInstanceEachCall()
		{
			assertNotSame(provider.createGeminiChatBuilder(), provider.createGeminiChatBuilder());
		}
	}

	@Nested
	@DisplayName("access delegation")
	class Access
	{
		@Test
		void clientIdAndDatabaseManager()
		{
			IDatabaseManager databaseManager = mock(IDatabaseManager.class);
			when(access.getClientID()).thenReturn("client-1");
			when(access.getDatabaseManager()).thenReturn(databaseManager);

			assertEquals("client-1", provider.getClientID());
			assertSame(databaseManager, provider.getDatabaseManager());
		}

		@Test
		@DisplayName("the remote AI service is looked up once and then cached")
		void aiPluginServiceCached() throws Exception
		{
			AiPluginService service = mock(AiPluginService.class);
			when(access.getRemoteService(AiPluginService.AIPLUGIN_SERVICE)).thenReturn(service);

			assertSame(service, provider.getAiPluginService());
			assertSame(service, provider.getAiPluginService());
			org.mockito.Mockito.verify(access, org.mockito.Mockito.times(1)).getRemoteService(AiPluginService.AIPLUGIN_SERVICE);
		}
	}

	@Test
	@DisplayName("getAllReturnedTypes() lists the scripting types")
	void returnedTypes()
	{
		var types = Arrays.asList(provider.getAllReturnedTypes());
		assertTrue(types.containsAll(Arrays.asList(ChatClient.class, GeminiChatBuilder.class, OpenAiChatBuilder.class, AnthropicChatBuilder.class,
			BedrockChatBuilder.class, GeminiEmbeddingModelBuilder.class, OpenAiEmbeddingModelBuilder.class, EmbeddingStore.class,
			EmbeddingModel.class, ToolBuilder.class, MCPClientBuilder.class)));
	}

	@Nested
	@DisplayName("TOON conversion")
	class Toon
	{
		private static final String JSON = "{\"user\":{\"id\":123,\"name\":\"Ada\"}}";

		@Test
		@DisplayName("JSON survives an encode and decode round trip")
		void roundTrip()
		{
			String toon = provider.encodeToonFromJson(JSON);
			assertNotNull(toon);
			assertTrue(toon.contains("Ada"));

			String json = provider.decodeToonToJson(toon);
			assertNotNull(json);
			assertTrue(json.contains("\"name\"") && json.contains("Ada") && json.contains("123"));
		}

		@Test
		@DisplayName("null or blank input returns null")
		void blankInput()
		{
			assertNull(provider.encodeToonFromJson(null));
			assertNull(provider.encodeToonFromJson("   "));
			assertNull(provider.decodeToonToJson(null));
			assertNull(provider.decodeToonToJson(""));
		}

		@Test
		@DisplayName("invalid JSON returns null instead of throwing")
		void invalidJson()
		{
			assertNull(provider.encodeToonFromJson("{not json"));
		}
	}
}
