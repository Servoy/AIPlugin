package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
	@DisplayName("Gemini: setters return the builder and build() creates a model")
	void gemini()
	{
		GeminiEmbeddingModelBuilder builder = new GeminiEmbeddingModelBuilder(provider);
		assertSame(builder, builder.apiKey("key"));
		assertSame(builder, builder.modelName("gemini-embedding-001"));
		assertNotNull(builder.build());
	}

	@Test
	@DisplayName("Gemini: a model name is required")
	void geminiRequiresModelName()
	{
		GeminiEmbeddingModelBuilder builder = new GeminiEmbeddingModelBuilder(provider).apiKey("key");
		assertThrows(IllegalArgumentException.class, builder::build);
	}

	@Test
	@DisplayName("OpenAI: setters return the builder and build() creates a model")
	void openAi()
	{
		OpenAiEmbeddingModelBuilder builder = new OpenAiEmbeddingModelBuilder(provider);
		assertSame(builder, builder.apiKey("key"));
		assertSame(builder, builder.modelName("text-embedding-3-small"));
		assertSame(builder, builder.baseUrl("https://api.example.com/v1"));
		assertNotNull(builder.build());
	}

	@Test
	@DisplayName("OpenAI: base url and model name are optional")
	void openAiDefaults()
	{
		assertNotNull(new OpenAiEmbeddingModelBuilder(provider).apiKey("key").build());
	}
}
