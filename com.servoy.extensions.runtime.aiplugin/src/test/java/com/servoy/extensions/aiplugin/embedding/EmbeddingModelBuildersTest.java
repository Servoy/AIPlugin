package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.extensions.aiplugin.AIProvider;

@DisplayName("Embedding model builders")
class EmbeddingModelBuildersTest
{
	private final AIProvider provider = mock(AIProvider.class);

	@Test
	@DisplayName("Gemini: a model name is required")
	void geminiRequiresModelName()
	{
		GeminiEmbeddingModelBuilder builder = new GeminiEmbeddingModelBuilder(provider).apiKey("key");
		assertThrows(IllegalArgumentException.class, builder::build);
	}

	@Test
	@DisplayName("Gemini: build() creates a model from the api key and model name")
	void gemini()
	{
		assertDoesNotThrow(() -> new GeminiEmbeddingModelBuilder(provider).apiKey("key").modelName("gemini-embedding-001").build());
	}

	@Test
	@DisplayName("OpenAI: build() creates a model with api key, model name and base url")
	void openAi()
	{
		assertDoesNotThrow(() -> new OpenAiEmbeddingModelBuilder(provider).apiKey("key").modelName("text-embedding-3-small")
			.baseUrl("https://api.example.com/v1").build());
	}

	@Test
	@DisplayName("OpenAI: base url and model name are optional")
	void openAiDefaults()
	{
		assertDoesNotThrow(() -> new OpenAiEmbeddingModelBuilder(provider).apiKey("key").build());
	}
}
