package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.extensions.aiplugin.AIProvider;
import com.servoy.extensions.aiplugin.embedding.pdf.TestPdfs;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;

@DisplayName("EmbeddingStore")
class EmbeddingStoreTest
{
	private EmbeddingStore store;

	@BeforeEach
	void setUp()
	{
		AIProvider provider = mock(AIProvider.class);
		when(provider.async(any())).thenAnswer(invocation -> {
			Callable< ? > callable = invocation.getArgument(0);
			callable.call();
			return null;
		});
		store = new EmbeddingStore(provider, new InMemoryEmbeddingStore<TextSegment>(), new FakeEmbeddingModel());
	}

	@SuppressWarnings("unchecked")
	private void embedTexts()
	{
		store.embed(new String[] { "the cat sleeps", "the dog barks", "nothing special" },
			new Map[] { Map.of("kind", "animal"), null, Map.of("kind", "other") });
	}

	@Test
	@DisplayName("embedded texts are found by similarity, best match first")
	void searchFindsBestMatch()
	{
		embedTexts();

		SearchResult[] results = store.search("cat", 3);

		assertEquals(3, results.length);
		assertEquals("the cat sleeps", results[0].getText());
		assertTrue(results[0].getScore() > results[2].getScore());
	}

	@Test
	@DisplayName("search(text) returns at most the default of 3 results, and maxResults limits it")
	void searchLimits()
	{
		embedTexts();
		store.embed(new String[] { "another dog", "yet another cat" }, null);

		assertEquals(3, store.search("cat").length);
		assertEquals(1, store.search("cat", 1).length);
	}

	@Test
	@DisplayName("metadata is stored with the text and returned with the result")
	void metadataIsKept()
	{
		embedTexts();

		SearchResult result = store.search("cat", 1)[0];

		assertEquals("animal", result.getMetadata().get("kind"));
	}

	@Test
	@DisplayName("embedding without data stores nothing")
	void embedNothing()
	{
		store.embed(new String[0], null);
		store.embed((String[])null, null);
		assertEquals(0, store.search("cat").length);
	}

	@Test
	@DisplayName("a PDF is split into segments that can be searched, with the extra metadata")
	void embedPdf()
	{
		byte[] pdf = TestPdfs.withText("Cats like warm places", "Pets");

		store.embed(pdf, 200, 20, Map.of("source", "handbook"));

		SearchResult[] results = store.search("cat", 5);
		assertTrue(results.length >= 1);
		assertTrue(results[0].getText().contains("Cats like warm places"));
		assertEquals("handbook", results[0].getMetadata().get("source"));
		assertEquals("Pets", results[0].getMetadata().get("Title"));
	}

	@Test
	@DisplayName("the PDF overload without metadata works as well")
	void embedPdfWithoutMetadata()
	{
		store.embed(TestPdfs.withText("Dogs bark loudly", null), 200, 20);
		assertTrue(store.search("dog", 5)[0].getText().contains("Dogs bark loudly"));
	}
}
