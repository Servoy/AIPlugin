package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.langchain4j.data.document.Metadata;

@DisplayName("SearchResult")
class SearchResultTest
{
	@Test
	void exposesValues()
	{
		SearchResult result = new SearchResult(0.87, "some text", Metadata.from(Map.of("id", 12)));

		assertEquals(0.87, result.getScore());
		assertEquals("some text", result.getText());
		assertEquals(12, ((Number)result.getMetadata().get("id")).intValue());
	}

	@Test
	void toStringContainsTheValues()
	{
		String text = new SearchResult(0.5, "hello", new Metadata()).toString();
		assertTrue(text.contains("0.5") && text.contains("hello"));
	}
}
