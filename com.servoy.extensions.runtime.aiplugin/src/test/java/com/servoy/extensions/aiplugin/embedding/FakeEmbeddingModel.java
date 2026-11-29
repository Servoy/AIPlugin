package com.servoy.extensions.aiplugin.embedding;

import java.util.ArrayList;
import java.util.List;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.output.Response;

/** Deterministic 2 dimensional embeddings: "cat" texts point one way, "dog" texts the other, the rest in between. */
class FakeEmbeddingModel extends DimensionAwareEmbeddingModel
{
	static float[] vectorFor(String text)
	{
		String lower = text.toLowerCase();
		if (lower.contains("cat")) return new float[] { 1f, 0f };
		if (lower.contains("dog")) return new float[] { 0f, 1f };
		return new float[] { 1f, 1f };
	}

	@Override
	public Response<List<Embedding>> embedAll(List<TextSegment> segments)
	{
		List<Embedding> embeddings = new ArrayList<>();
		for (TextSegment segment : segments)
		{
			embeddings.add(Embedding.from(vectorFor(segment.text())));
		}
		return Response.from(embeddings);
	}
}
