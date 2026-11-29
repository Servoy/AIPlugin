package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.extensions.aiplugin.AIProvider;

@DisplayName("EmbeddingModel")
class EmbeddingModelTest
{
	private AIProvider provider;
	private final AtomicReference<Object> asyncResult = new AtomicReference<>();
	private EmbeddingModel model;

	@BeforeEach
	void setUp()
	{
		provider = mock(AIProvider.class);
		when(provider.async(any())).thenAnswer(invocation -> {
			Callable< ? > callable = invocation.getArgument(0);
			asyncResult.set(callable == null ? null : callable.call());
			return null;
		});
		model = new EmbeddingModel(new FakeEmbeddingModel(), provider);
	}

	@Test
	@DisplayName("getDimension() is the dimension of the wrapped model")
	void dimension()
	{
		assertEquals(2, model.getDimension());
	}

	@Test
	@DisplayName("embedding(String) returns the vector, or null for empty text")
	void embeddingOfText()
	{
		assertArrayEquals(new float[] { 1f, 0f }, model.embedding("a cat"));
		assertNull(model.embedding((String)null));
		assertNull(model.embedding("   "));
	}

	@Test
	@DisplayName("embedding(String[]) embeds all texts asynchronously")
	void embeddingOfTexts()
	{
		model.embedding(new String[] { "a cat", "a dog" });

		float[][] vectors = (float[][])asyncResult.get();
		assertEquals(2, vectors.length);
		assertArrayEquals(new float[] { 1f, 0f }, vectors[0]);
		assertArrayEquals(new float[] { 0f, 1f }, vectors[1]);
	}

	@Test
	@DisplayName("embedding(String[]) without texts hands no work to the async runner")
	void embeddingOfNoTexts()
	{
		model.embedding(new String[0]);
		assertNull(asyncResult.get());
		model.embedding((String[])null);
		assertNull(asyncResult.get());
	}

	@Test
	@DisplayName("creates an in-memory store and a Servoy store builder")
	void createsStores()
	{
		assertNotNull(model.createInMemoryStore());
		assertNotNull(model.createServoyEmbeddingStoreBuilder());
	}
}
