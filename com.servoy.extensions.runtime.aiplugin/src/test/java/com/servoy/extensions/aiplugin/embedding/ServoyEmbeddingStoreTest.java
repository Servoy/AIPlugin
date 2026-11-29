package com.servoy.extensions.aiplugin.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.extensions.aiplugin.AIProvider;
import com.servoy.j2db.dataprocessing.IDatabaseManager;
import com.servoy.j2db.util.ServoyException;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;

@DisplayName("ServoyEmbeddingStore")
class ServoyEmbeddingStoreTest
{
	private ServoyEmbeddingStoreServer server;
	private ServoyEmbeddingStore store;

	@BeforeEach
	void setUp() throws Exception
	{
		AIProvider provider = mock(AIProvider.class);
		IDatabaseManager databaseManager = mock(IDatabaseManager.class);
		when(provider.getDatabaseManager()).thenReturn(databaseManager);
		when(provider.getClientID()).thenReturn("client-1");
		when(databaseManager.getTransactionID("server")).thenReturn("tx-1");
		server = mock(ServoyEmbeddingStoreServer.class);
		store = new ServoyEmbeddingStore(provider, "db:/server/embeddings", server);
	}

	private static Embedding embedding()
	{
		return Embedding.from(new float[] { 1f, 0f });
	}

	@Test
	@DisplayName("add(embedding) sends it to the server with a generated id and returns that id")
	void addGeneratesId() throws Exception
	{
		String id = store.add(embedding());

		assertNotNull(id);
		verify(server).addEmbeddings(eq("client-1"), eq("tx-1"), eq(List.of(id)), any(), isNull());
	}

	@Test
	@DisplayName("add(id, embedding) uses the given id")
	void addWithId() throws Exception
	{
		store.add("my-id", embedding());
		verify(server).addEmbeddings(eq("client-1"), eq("tx-1"), eq(List.of("my-id")), any(), isNull());
	}

	@Test
	@DisplayName("add(embedding, segment) sends the text along")
	void addWithText() throws Exception
	{
		String id = store.add(embedding(), TextSegment.from("hello"));

		ArgumentCaptor<List<TextSegment>> embedded = ArgumentCaptor.forClass(List.class);
		verify(server).addEmbeddings(eq("client-1"), eq("tx-1"), eq(List.of(id)), any(), embedded.capture());
		assertEquals("hello", embedded.getValue().get(0).text());
	}

	@Test
	@DisplayName("addAll(embeddings) returns one generated id per embedding")
	void addAllGeneratesIds() throws Exception
	{
		List<String> ids = store.addAll(List.of(embedding(), embedding(), embedding()));

		assertEquals(3, ids.size());
		assertEquals(3, ids.stream().distinct().count());
		verify(server).addEmbeddings(eq("client-1"), eq("tx-1"), eq(ids), any(), isNull());
	}

	@Test
	@DisplayName("addAll with nothing to add does not call the server")
	void addAllEmpty() throws Exception
	{
		store.addAll(List.of(), List.of(), null);
		verify(server, never()).addEmbeddings(any(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("ids, embeddings and texts must have the same size")
	void sizeMismatch()
	{
		assertThrows(IllegalArgumentException.class, () -> store.addAll(List.of("a", "b"), List.of(embedding()), null));
		assertThrows(IllegalArgumentException.class,
			() -> store.addAll(List.of("a"), List.of(embedding()), List.of(TextSegment.from("x"), TextSegment.from("y"))));
	}

	@Test
	@DisplayName("a ServoyException from the server is rethrown as RuntimeException")
	void serverException() throws Exception
	{
		doThrow(new ServoyException(1)).when(server).addEmbeddings(any(), any(), any(), any(), any());
		assertThrows(RuntimeException.class, () -> store.add(embedding()));
	}
}
