package com.servoy.extensions.aiplugin.embedding;

import static com.servoy.extensions.aiplugin.AiPluginService.AIPLUGIN_SERVICE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.extensions.aiplugin.AIProvider;
import com.servoy.extensions.aiplugin.AiPluginService;
import com.servoy.j2db.dataprocessing.IDatabaseManager;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.query.ColumnType;

@DisplayName("ServoyEmbeddingStoreBuilder")
class ServoyEmbeddingStoreBuilderTest
{
	private AIProvider provider;
	private IDatabaseManager databaseManager;
	private ServoyEmbeddingStoreFactory factory;
	private ServoyEmbeddingStoreBuilder builder;

	@BeforeEach
	void setUp() throws Exception
	{
		provider = mock(AIProvider.class);
		databaseManager = mock(IDatabaseManager.class);
		AiPluginService service = mock(AiPluginService.class);
		factory = mock(ServoyEmbeddingStoreFactory.class);
		when(provider.getDatabaseManager()).thenReturn(databaseManager);
		when(provider.getAiPluginService()).thenReturn(service);
		when(service.servoyEmbeddingStoreFactory()).thenReturn(factory);
		when(databaseManager.getSwitchedToServerName(anyString())).thenAnswer(i -> i.getArgument(0));
		when(factory.create(anyString(), any(), anyString(), anyBoolean(), anyBoolean(), anyInt(), anyBoolean()))
			.thenReturn(mock(ServoyEmbeddingStoreServer.class));
		builder = new ServoyEmbeddingStoreBuilder(provider, new FakeEmbeddingModel());
	}

	@SuppressWarnings("unchecked")
	private List<MetaDataKey> keysSentToServer(String server, String table, boolean recreate, boolean addText) throws Exception
	{
		ArgumentCaptor<List<MetaDataKey>> keys = ArgumentCaptor.forClass(List.class);
		verify(factory).create(eq(server), keys.capture(), eq(table), eq(recreate), eq(true), eq(2), eq(addText));
		return keys.getValue();
	}

	@Test
	@DisplayName("setters return the builder")
	void fluent()
	{
		assertSame(builder, builder.recreate(true));
		assertSame(builder, builder.addText(true));
		assertSame(builder, builder.dataSource("db:/server/source"));
		assertSame(builder, builder.tableName("embeddings"));
		assertSame(builder, builder.serverName("server"));
		assertSame(builder, builder.metaDataColumn("extra"));
	}

	@Test
	@DisplayName("with a server name and meta data columns the store table is created")
	void serverNameWithColumns() throws Exception
	{
		EmbeddingStore store = builder.serverName("server").tableName("embeddings").recreate(true).addText(true)
			.metaDataColumn("source").metaDataColumn().name("page").columnType(IColumnTypes.INTEGER).allowNull(true).add().build();

		assertNotNull(store);
		List<MetaDataKey> keys = keysSentToServer("server", "embeddings", true, true);
		assertEquals(2, keys.size());
		assertEquals("source", keys.get(0).name());
		assertEquals(ColumnType.getColumnType(IColumnTypes.TEXT), keys.get(0).columnType());
		assertEquals(false, keys.get(0).allowNull());
		assertEquals("page", keys.get(1).name());
		assertEquals(ColumnType.getColumnType(IColumnTypes.INTEGER), keys.get(1).columnType());
		assertEquals(true, keys.get(1).allowNull());
	}

	@Test
	@DisplayName("a flag set on a meta data column is kept")
	void columnFlags() throws Exception
	{
		builder.serverName("server").tableName("embeddings").addText(false)
			.metaDataColumn().name("tenant").flag(IBaseColumn.TENANT_COLUMN).add().build();

		MetaDataKey key = keysSentToServer("server", "embeddings", false, false).get(0);
		assertTrue((key.flags() & IBaseColumn.TENANT_COLUMN) != 0);
	}

	@Test
	@DisplayName("a meta data column needs a name")
	void columnNeedsName()
	{
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> builder.metaDataColumn().add());
	}

	@Test
	@DisplayName("with a data source the primary key columns of that table become meta data columns")
	void dataSourceUsesPrimaryKey() throws Exception
	{
		Column pk = mock(Column.class);
		when(pk.getSQLName()).thenReturn("order_id");
		when(pk.getColumnType()).thenReturn(ColumnType.getColumnType(IColumnTypes.INTEGER));
		when(pk.getFlags()).thenReturn(IBaseColumn.PK_COLUMN | IBaseColumn.USER_ROWID_COLUMN);
		ITable source = mock(ITable.class);
		when(source.getRowIdentColumns()).thenReturn(List.of(pk));
		when(databaseManager.getTable("db:/shop/orders")).thenReturn(source);

		EmbeddingStore store = builder.dataSource("db:/shop/orders").tableName("order_embeddings").addText(true).build();

		assertNotNull(store);
		List<MetaDataKey> keys = keysSentToServer("shop", "order_embeddings", false, true);
		assertEquals(1, keys.size());
		assertEquals("order_id", keys.get(0).name());
		assertEquals(0, keys.get(0).flags() & (IBaseColumn.PK_COLUMN | IBaseColumn.USER_ROWID_COLUMN), "the primary key flags are not copied");
	}

	@Test
	@DisplayName("an existing store table supplies the meta data columns and the text option")
	void existingTableIsDerived() throws Exception
	{
		Column id = mock(Column.class);
		when(id.getName()).thenReturn(ServoyEmbeddingStoreServer.EMBEDDING_ID_COLUMN);
		Column embedding = mock(Column.class);
		when(embedding.getName()).thenReturn(ServoyEmbeddingStoreServer.EMBEDDING_COLUMN);
		Column text = mock(Column.class);
		when(text.getName()).thenReturn(ServoyEmbeddingStoreServer.TEXT_COLUMN);
		Column custom = mock(Column.class);
		when(custom.getName()).thenReturn("source");
		when(custom.getSQLName()).thenReturn("source");
		when(custom.getColumnType()).thenReturn(ColumnType.getColumnType(IColumnTypes.TEXT));
		when(custom.getFlags()).thenReturn(IBaseColumn.NORMAL_COLUMN);
		when(custom.getAllowNull()).thenReturn(true);
		ITable existing = mock(ITable.class);
		when(existing.getColumns()).thenReturn(List.of(id, embedding, text, custom));
		when(databaseManager.getTable("db:/server/embeddings")).thenReturn(existing);

		builder.serverName("server").tableName("embeddings").build();

		List<MetaDataKey> keys = keysSentToServer("server", "embeddings", false, true);
		assertEquals(1, keys.size());
		assertEquals("source", keys.get(0).name());
		assertEquals(true, keys.get(0).allowNull());
	}

	@Test
	@DisplayName("without a data source or server name no store is built")
	void missingConfiguration()
	{
		assertNull(builder.tableName("embeddings").build());
	}

	@Test
	@DisplayName("a data source without primary key columns gives no store")
	void dataSourceWithoutPrimaryKey() throws Exception
	{
		ITable source = mock(ITable.class);
		when(source.getRowIdentColumns()).thenReturn(List.of());
		when(databaseManager.getTable("db:/shop/orders")).thenReturn(source);

		assertNull(builder.dataSource("db:/shop/orders").tableName("order_embeddings").build());
	}

	@Test
	@DisplayName("a failing server call gives no store instead of an exception")
	void serverFailure() throws Exception
	{
		when(factory.create(anyString(), any(), anyString(), anyBoolean(), anyBoolean(), anyInt(), anyBoolean()))
			.thenThrow(new IllegalStateException("server down"));
		assertNull(builder.serverName("server").tableName("embeddings").addText(true).metaDataColumn("source").build());
	}
}
