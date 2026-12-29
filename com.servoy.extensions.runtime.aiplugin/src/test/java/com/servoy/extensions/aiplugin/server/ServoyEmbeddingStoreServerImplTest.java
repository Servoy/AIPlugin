package com.servoy.extensions.aiplugin.server;

import static com.servoy.extensions.aiplugin.embedding.ServoyEmbeddingStoreServer.EMBEDDING_COLUMN;
import static com.servoy.extensions.aiplugin.embedding.ServoyEmbeddingStoreServer.EMBEDDING_ID_COLUMN;
import static com.servoy.extensions.aiplugin.embedding.ServoyEmbeddingStoreServer.TEXT_COLUMN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.DatabaseMetaData;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.extensions.aiplugin.embedding.MetaDataKey;
import com.servoy.extensions.aiplugin.embedding.ServoyEmbeddingStoreServer;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServerInternal;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.plugins.IServerAccess;
import com.servoy.j2db.query.ColumnType;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;

@DisplayName("ServoyEmbeddingStoreServerImpl")
class ServoyEmbeddingStoreServerImplTest
{
	private static final ColumnType TEXT_TYPE = ColumnType.getColumnType(IColumnTypes.TEXT);
	private static final ColumnType INTEGER_TYPE = ColumnType.getColumnType(IColumnTypes.INTEGER);
	private static final ColumnType NUMBER_TYPE = ColumnType.getColumnType(IColumnTypes.NUMBER);

	private IServerAccess serverAccess;
	private IServerInternal server;

	@BeforeEach
	void setUp() throws Exception
	{
		serverAccess = mock(IServerAccess.class);
		server = mock(IServerInternal.class, org.mockito.Mockito.withSettings().extraInterfaces(com.servoy.j2db.persistence.IServer.class));
		org.mockito.Mockito.doReturn(server).when(serverAccess).getDBServer("server", true, true);
		when(serverAccess.getSettings()).thenReturn(new Properties());
	}

	private static Column column(String name, ColumnType type)
	{
		Column column = mock(Column.class);
		when(column.getName()).thenReturn(name);
		when(column.getColumnType()).thenReturn(type);
		return column;
	}

	/** An existing, valid embeddings table with a source id meta data column and optionally a text column. */
	private ITable validTable(boolean withText, ColumnType metaType)
	{
		ITable table = mock(ITable.class);
		when(table.getServerName()).thenReturn("server");
		when(table.getName()).thenReturn("embeddings");

		Column pk = column(EMBEDDING_ID_COLUMN, ColumnType.getInstance(IColumnTypes.MEDIA, 16, 0));
		when(pk.isDatabasePK()).thenReturn(true);
		when(pk.hasFlag(IBaseColumn.UUID_COLUMN)).thenReturn(true);
		when(table.getColumn(EMBEDDING_ID_COLUMN)).thenReturn(pk);

		Column source = column("source_id", metaType);
		when(table.getColumn("source_id")).thenReturn(source);

		Column embedding = column(EMBEDDING_COLUMN, ColumnType.getInstance(IColumnTypes.MEDIA, 2, 0));
		when(embedding.hasFlag(IBaseColumn.VECTOR_COLUMN)).thenReturn(true);
		when(table.getColumn(EMBEDDING_COLUMN)).thenReturn(embedding);

		if (withText)
		{
			Column text = column(TEXT_COLUMN, TEXT_TYPE);
			when(text.getDataProviderType()).thenReturn(IColumnTypes.TEXT);
			when(table.getColumn(TEXT_COLUMN)).thenReturn(text);
		}
		return table;
	}

	private static List<MetaDataKey> keys(ColumnType type)
	{
		return List.of(new MetaDataKey("source_id", type, IBaseColumn.NORMAL_COLUMN, false));
	}

	private ServoyEmbeddingStoreServer open(ITable existing, ColumnType metaType, boolean addText) throws Exception
	{
		when(server.getTable("embeddings")).thenReturn(existing);
		return ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(metaType), "embeddings", false, false, 2, addText);
	}

	@Nested
	@DisplayName("createStore() arguments")
	class Arguments
	{
		@Test
		void requiresServerNameKeysAndTableName()
		{
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, null, keys(TEXT_TYPE), "embeddings", false, true, 2, false));
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", null, "embeddings", false, true, 2, false));
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE), null, false, true, 2, false));
		}

		@Test
		@DisplayName("a table to create needs a dimension")
		void dimensionRequiredWhenCreating()
		{
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE), "embeddings", false, true, 0, false));
		}

		@Test
		@DisplayName("an unknown server is rejected")
		void unknownServer() throws Exception
		{
			org.mockito.Mockito.doReturn(null).when(serverAccess).getDBServer("other", true, true);
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "other", keys(TEXT_TYPE), "embeddings", false, true, 2, false));
		}

		@Test
		@DisplayName("a missing table is an error when it may not be created")
		void missingTable() throws Exception
		{
			when(server.getTable("embeddings")).thenReturn(null);
			assertThrows(IllegalArgumentException.class,
				() -> ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE), "embeddings", false, false, 2, false));
		}
	}

	@Nested
	@DisplayName("using an existing table")
	class ExistingTable
	{
		@Test
		void validTableIsAccepted() throws Exception
		{
			assertNotNull(open(validTable(true, TEXT_TYPE), TEXT_TYPE, true));
			verify(server, never()).createNewTable(any(), anyString());
		}

		@Test
		@DisplayName("a table without the text column is fine when text is not stored")
		void withoutText() throws Exception
		{
			assertNotNull(open(validTable(false, TEXT_TYPE), TEXT_TYPE, false));
		}

		@Test
		void missingPrimaryKeyColumn() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			when(table.getColumn(EMBEDDING_ID_COLUMN)).thenReturn(null);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void primaryKeyColumnNotPk() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			Column pk = table.getColumn(EMBEDDING_ID_COLUMN);
			when(pk.isDatabasePK()).thenReturn(false);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void primaryKeyColumnNotUuid() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			Column pk = table.getColumn(EMBEDDING_ID_COLUMN);
			when(pk.hasFlag(IBaseColumn.UUID_COLUMN)).thenReturn(false);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void missingMetaDataColumn() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			when(table.getColumn("source_id")).thenReturn(null);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void embeddingColumnNotAVector() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			Column embedding = table.getColumn(EMBEDDING_COLUMN);
			when(embedding.hasFlag(IBaseColumn.VECTOR_COLUMN)).thenReturn(false);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void missingEmbeddingColumn() throws Exception
		{
			ITable table = validTable(false, TEXT_TYPE);
			when(table.getColumn(EMBEDDING_COLUMN)).thenReturn(null);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, false));
		}

		@Test
		void missingTextColumnWhenTextIsStored() throws Exception
		{
			assertThrows(IllegalArgumentException.class, () -> open(validTable(false, TEXT_TYPE), TEXT_TYPE, true));
		}

		@Test
		void textColumnOfWrongType() throws Exception
		{
			ITable table = validTable(true, TEXT_TYPE);
			Column text = table.getColumn(TEXT_COLUMN);
			when(text.getDataProviderType()).thenReturn(IColumnTypes.INTEGER);
			assertThrows(IllegalArgumentException.class, () -> open(table, TEXT_TYPE, true));
		}

		@Test
		@DisplayName("recreate drops the old table and creates a new one")
		void dropAndRecreate() throws Exception
		{
			ITable old = validTable(true, TEXT_TYPE);
			ITable created = validTable(true, TEXT_TYPE);
			when(server.getTable("embeddings")).thenReturn(old);
			when(server.createNewTable(any(), eq("embeddings"))).thenReturn(created);
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean(), anyBoolean()))
				.thenAnswer(i -> mock(Column.class));
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean())).thenAnswer(i -> mock(Column.class));

			ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE), "embeddings", true, true, 2, true);

			verify(server).removeTable(old);
			verify(server).createNewTable(any(), eq("embeddings"));
		}
	}

	@Nested
	@DisplayName("creating a table")
	class CreateTable
	{
		@Test
		@DisplayName("creates the columns and indexes, and falls back to a Servoy index without native support")
		void createsTableAndIndexes() throws Exception
		{
			ITable created = validTable(true, TEXT_TYPE);
			when(server.getTable("embeddings")).thenReturn(null);
			when(server.createNewTable(any(), eq("embeddings"))).thenReturn(created);
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean(), anyBoolean()))
				.thenAnswer(i -> mock(Column.class));
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean())).thenAnswer(i -> mock(Column.class));
			com.servoy.j2db.util.ITransactionConnection connection = mock(com.servoy.j2db.util.ITransactionConnection.class);
			DatabaseMetaData metaData = mock(DatabaseMetaData.class);
			when(connection.getMetaData()).thenReturn(metaData);
			when(metaData.getDatabaseProductName()).thenReturn("SomethingElse");
			when(server.getConnection()).thenReturn(connection);

			ServoyEmbeddingStoreServer store = ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE),
				"embeddings", false, true, 2, true);

			assertNotNull(store);
			verify(server).syncTableObjWithDB(created, false, false);
			verify(server).createIndex(eq(created), eq("_sv_embedding_meta_embeddings"), any(Column[].class), eq(false));
			verify(server).createIndex(eq(created), eq("_sv_embedding_embeddings"), any(Column[].class), eq(false));
		}

		@Test
		@DisplayName("a failing index on the embedding column does not fail the creation")
		void indexFailureIsIgnored() throws Exception
		{
			ITable created = validTable(false, TEXT_TYPE);
			when(server.getTable("embeddings")).thenReturn(null);
			when(server.createNewTable(any(), eq("embeddings"))).thenReturn(created);
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean(), anyBoolean()))
				.thenAnswer(i -> mock(Column.class));
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean())).thenAnswer(i -> mock(Column.class));
			when(server.getConnection()).thenThrow(new IllegalStateException("no connection"));

			assertNotNull(ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE), "embeddings", false, true, 2, false));
		}
	}

	@Nested
	@DisplayName("addEmbeddings()")
	class AddEmbeddings
	{
		private static Embedding embedding()
		{
			return Embedding.from(new float[] { 0.1f, 0.2f });
		}

		private IDataSet inserted() throws Exception
		{
			ArgumentCaptor<IDataSet> captor = ArgumentCaptor.forClass(IDataSet.class);
			verify(serverAccess).insertDataSet(eq("client"), eq("server"), eq("embeddings"), eq("tx"), captor.capture());
			return captor.getValue();
		}

		@Test
		@DisplayName("existing table: old rows of the same source are deleted before the new rows are inserted")
		void deletesOldRowsFirst() throws Exception
		{
			ServoyEmbeddingStoreServer store = open(validTable(true, TEXT_TYPE), TEXT_TYPE, true);
			TextSegment segment = TextSegment.from("hello", Metadata.from(Map.of("source_id", "doc-1")));

			store.addEmbeddings("client", "tx", List.of("id-1"), List.of(embedding()), List.of(segment));

			ArgumentCaptor<IDataSet> deleted = ArgumentCaptor.forClass(IDataSet.class);
			verify(serverAccess).deleteFromDataSet(eq("client"), eq("server"), eq("embeddings"), eq("tx"), deleted.capture());
			assertEquals("doc-1", deleted.getValue().getRow(0)[0]);

			IDataSet rows = inserted();
			assertArrayEquals(new String[] { EMBEDDING_ID_COLUMN, EMBEDDING_COLUMN, "source_id", TEXT_COLUMN }, rows.getColumnNames());
			Object[] row = rows.getRow(0);
			assertEquals("id-1", row[0]);
			assertArrayEquals(new float[] { 0.1f, 0.2f }, (float[])row[1]);
			assertEquals("doc-1", row[2]);
			assertEquals("hello", row[3]);
		}

		@Test
		@DisplayName("a table that was just created has nothing to delete")
		void newTableHasNothingToDelete() throws Exception
		{
			ITable created = validTable(false, TEXT_TYPE);
			when(server.getTable("embeddings")).thenReturn(null);
			when(server.createNewTable(any(), eq("embeddings"))).thenReturn(created);
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean(), anyBoolean()))
				.thenAnswer(i -> mock(Column.class));
			when(created.createNewColumn(any(), anyString(), any(ColumnType.class), anyBoolean())).thenAnswer(i -> mock(Column.class));
			when(server.getConnection()).thenThrow(new IllegalStateException("skip index"));
			ServoyEmbeddingStoreServer store = ServoyEmbeddingStoreServerImpl.createStore(serverAccess, "server", keys(TEXT_TYPE),
				"embeddings", false, true, 2, false);

			store.addEmbeddings("client", "tx", List.of("id-1"), List.of(embedding()), null);

			verify(serverAccess, never()).deleteFromDataSet(any(), any(), any(), any(), any());
			assertEquals(1, inserted().getRowCount());
		}

		@Test
		@DisplayName("without text segments the meta data and text values are null")
		void withoutSegments() throws Exception
		{
			ServoyEmbeddingStoreServer store = open(validTable(true, TEXT_TYPE), TEXT_TYPE, true);

			store.addEmbeddings("client", "tx", List.of("id-1", "id-2"), List.of(embedding(), embedding()), null);

			IDataSet rows = inserted();
			assertEquals(2, rows.getRowCount());
			assertNull(rows.getRow(0)[2]);
			assertNull(rows.getRow(0)[3]);
		}

		@Test
		@DisplayName("a segment without the meta data key gives a null value")
		void missingMetaDataKey() throws Exception
		{
			ServoyEmbeddingStoreServer store = open(validTable(false, TEXT_TYPE), TEXT_TYPE, false);

			store.addEmbeddings("client", "tx", List.of("id-1"), List.of(embedding()), List.of(TextSegment.from("x")));

			assertNull(inserted().getRow(0)[2]);
		}

		@Test
		@DisplayName("meta data values are converted to the type of the column")
		void metaDataTypes() throws Exception
		{
			ServoyEmbeddingStoreServer integerStore = open(validTable(false, INTEGER_TYPE), INTEGER_TYPE, false);
			integerStore.addEmbeddings("client", "tx", List.of("id-1"), List.of(embedding()),
				List.of(TextSegment.from("x", Metadata.from(Map.of("source_id", 42)))));
			assertEquals(42L, inserted().getRow(0)[2]);
		}

		@Test
		@DisplayName("number columns get a double")
		void numberMetaData() throws Exception
		{
			ServoyEmbeddingStoreServer store = open(validTable(false, NUMBER_TYPE), NUMBER_TYPE, false);
			store.addEmbeddings("client", "tx", List.of("id-1"), List.of(embedding()),
				List.of(TextSegment.from("x", Metadata.from(Map.of("source_id", 1.5)))));
			assertEquals(1.5d, inserted().getRow(0)[2]);
		}
	}

	@Nested
	@DisplayName("server plugin and service")
	class PluginAndService
	{
		@Test
		void serviceCreatesTheStoreFactory()
		{
			assertNotNull(new AiPluginServiceImpl(serverAccess).servoyEmbeddingStoreFactory());
		}

		@Test
		void pluginRegistersTheRemoteService() throws Exception
		{
			AiServerPlugin plugin = new AiServerPlugin();
			plugin.initialize(serverAccess);
			verify(serverAccess).registerRemoteService(eq(com.servoy.extensions.aiplugin.AiPluginService.AIPLUGIN_SERVICE), isA(AiPluginServiceImpl.class));
		}

		@Test
		void pluginWrapsRegistrationFailures() throws Exception
		{
			org.mockito.Mockito.doThrow(new IllegalStateException("no")).when(serverAccess).registerRemoteService(anyString(), any());
			assertThrows(com.servoy.j2db.plugins.PluginException.class, () -> new AiServerPlugin().initialize(serverAccess));
		}
	}
}
