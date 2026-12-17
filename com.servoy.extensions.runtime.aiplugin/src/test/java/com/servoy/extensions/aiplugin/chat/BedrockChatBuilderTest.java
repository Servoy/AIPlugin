package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mozilla.javascript.Function;

import com.servoy.j2db.plugins.IClientPluginAccess;
import com.servoy.j2db.util.Pair;

import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.bedrock.BedrockStreamingChatModel;
import dev.langchain4j.service.AiServices;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeAsyncClient;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeAsyncClientBuilder;

@ExtendWith(MockitoExtension.class)
@DisplayName("BedrockChatBuilder")
class BedrockChatBuilderTest
{
	@Mock
	private IClientPluginAccess access;

	private BedrockChatBuilder builder;

	@BeforeEach
	void setUp()
	{
		builder = new BedrockChatBuilder(access);
	}

	@Nested
	@DisplayName("Fluent API")
	class FluentApi
	{
		@Test
		@DisplayName("region() returns this builder instance")
		void regionReturnsSelf()
		{
			BedrockChatBuilder result = builder.region("us-east-1");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("modelId() returns this builder instance")
		void modelIdReturnsSelf()
		{
			BedrockChatBuilder result = builder.modelId("us.anthropic.claude-sonnet-4-20250514-v1:0");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("accessKeyId() returns this builder instance")
		void accessKeyIdReturnsSelf()
		{
			BedrockChatBuilder result = builder.accessKeyId("AKIAIOSFODNN7EXAMPLE");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("secretAccessKey() returns this builder instance")
		void secretAccessKeyReturnsSelf()
		{
			BedrockChatBuilder result = builder.secretAccessKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("temperature() returns this builder instance")
		void temperatureReturnsSelf()
		{
			BedrockChatBuilder result = builder.temperature(0.7);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("fluent chaining works across all setters")
		void fluentChainingWorks()
		{
			BedrockChatBuilder result = builder
				.region("us-east-1")
				.modelId("us.anthropic.claude-sonnet-4-20250514-v1:0")
				.accessKeyId("AKIAIOSFODNN7EXAMPLE")
				.secretAccessKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY")
				.temperature(0.5);
			assertSame(builder, result);
		}
	}

	@Nested
	@DisplayName("Default values")
	class DefaultValues
	{
		@Test
		@DisplayName("default modelId is us.anthropic.claude-sonnet-4-20250514-v1:0")
		void defaultModelId()
		{
			assertEquals("us.anthropic.claude-sonnet-4-20250514-v1:0", builder.modelId);
		}

		@Test
		@DisplayName("default region is null")
		void defaultRegionIsNull()
		{
			assertNull(builder.region);
		}

		@Test
		@DisplayName("default accessKeyId is null")
		void defaultAccessKeyIdIsNull()
		{
			assertNull(builder.accessKeyId);
		}

		@Test
		@DisplayName("default secretAccessKey is null")
		void defaultSecretAccessKeyIsNull()
		{
			assertNull(builder.secretAccessKey);
		}

		@Test
		@DisplayName("default temperature is null")
		void defaultTemperatureIsNull()
		{
			assertNull(builder.temperature);
		}
	}

	@Nested
	@DisplayName("Field assignment")
	class FieldAssignment
	{
		@Test
		@DisplayName("region() sets the region field")
		void regionSetsField()
		{
			builder.region("eu-west-1");
			assertEquals("eu-west-1", builder.region);
		}

		@Test
		@DisplayName("modelId() sets the modelId field")
		void modelIdSetsField()
		{
			builder.modelId("us.meta.llama3-70b-instruct-v1:0");
			assertEquals("us.meta.llama3-70b-instruct-v1:0", builder.modelId);
		}

		@Test
		@DisplayName("accessKeyId() sets the accessKeyId field")
		void accessKeyIdSetsField()
		{
			builder.accessKeyId("AKIAIOSFODNN7EXAMPLE");
			assertEquals("AKIAIOSFODNN7EXAMPLE", builder.accessKeyId);
		}

		@Test
		@DisplayName("secretAccessKey() sets the secretAccessKey field")
		void secretAccessKeySetsField()
		{
			builder.secretAccessKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");
			assertEquals("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", builder.secretAccessKey);
		}

		@Test
		@DisplayName("temperature() sets the temperature field")
		void temperatureSetsField()
		{
			builder.temperature(0.9);
			assertEquals(Double.valueOf(0.9), builder.temperature);
		}

		@Test
		@DisplayName("temperature() accepts null")
		void temperatureAcceptsNull()
		{
			builder.temperature(0.5).temperature(null);
			assertNull(builder.temperature);
		}
	}

	@Nested
	@DisplayName("Inheritance")
	class Inheritance
	{
		@Test
		@DisplayName("extends BaseChatBuilder")
		void extendsBaseChatBuilder()
		{
			assertInstanceOf(BaseChatBuilder.class, builder);
		}

		@Test
		@DisplayName("maxMemoryTokens() is inherited and returns correct type")
		void maxMemoryTokensInherited()
		{
			BedrockChatBuilder result = builder.maxMemoryTokens(4096);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("useBuiltInTools() is inherited and returns correct type")
		void useBuiltInToolsInherited()
		{
			BedrockChatBuilder result = builder.useBuiltInTools(true);
			assertSame(builder, result);
		}

		@Test
		@DisplayName("addSystemMessage() is inherited and returns correct type")
		void addSystemMessageInherited()
		{
			BedrockChatBuilder result = builder.addSystemMessage("You are a helpful assistant.");
			assertSame(builder, result);
		}

		@Test
		@DisplayName("maxMemoryTokens sets tokens field in base class")
		void maxMemoryTokensSetsField()
		{
			builder.maxMemoryTokens(8192);
			assertEquals(Integer.valueOf(8192), builder.tokens);
		}

		@Test
		@DisplayName("createTool() is inherited and returns correct type")
		void createToolInherited()
		{
			Function mockFunction = mock(Function.class);
			ToolBuilder<BedrockChatBuilder> result = builder.createTool(mockFunction, "testTool", "A test tool");
			assertNotNull(result);
			assertInstanceOf(ToolBuilder.class, result);
		}

		@Test
		@DisplayName("createMCPClient() is inherited and returns correct type")
		void createMCPClientInherited()
		{
			MCPClientBuilder<BedrockChatBuilder> result = builder.createMCPClient();
			assertNotNull(result);
			assertInstanceOf(MCPClientBuilder.class, result);
		}
	}

	@Nested
	@DisplayName("build()")
	class Build
	{
		@Test
		@DisplayName("throws when region is null")
		void throwsWhenRegionIsNull()
		{
			builder.modelId("us.anthropic.claude-sonnet-4-20250514-v1:0");
			RuntimeException ex = assertThrows(RuntimeException.class, () -> builder.build());
			assertTrue(ex.getMessage().contains("Region is required"));
		}

		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("build() uses StaticCredentialsProvider when both keys are set")
		void buildUsesStaticCredentialsWhenBothKeysSet()
		{
			BedrockChatBuilder spiedBuilder = spy(new BedrockChatBuilder(access));

			AiServices<Assistant> mockAiServices = mock(AiServices.class, RETURNS_SELF);
			Assistant mockAssistant = mock(Assistant.class);
			when(mockAiServices.build()).thenReturn(mockAssistant);
			doReturn(new Pair<>(mockAiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			BedrockRuntimeAsyncClientBuilder clientBuilder = mock(BedrockRuntimeAsyncClientBuilder.class, RETURNS_SELF);
			BedrockRuntimeAsyncClient mockClient = mock(BedrockRuntimeAsyncClient.class);
			when(clientBuilder.build()).thenReturn(mockClient);

			BedrockStreamingChatModel.Builder modelBuilder = mock(BedrockStreamingChatModel.Builder.class, RETURNS_SELF);
			BedrockStreamingChatModel mockModel = mock(BedrockStreamingChatModel.class);
			when(modelBuilder.build()).thenReturn(mockModel);

			try (MockedStatic<BedrockRuntimeAsyncClient> clientStatic = mockStatic(BedrockRuntimeAsyncClient.class);
				MockedStatic<BedrockStreamingChatModel> modelStatic = mockStatic(BedrockStreamingChatModel.class);
				MockedStatic<StaticCredentialsProvider> staticCredStatic = mockStatic(StaticCredentialsProvider.class);
				MockedStatic<AwsBasicCredentials> basicCredStatic = mockStatic(AwsBasicCredentials.class))
			{
				AwsBasicCredentials mockCreds = mock(AwsBasicCredentials.class);
				basicCredStatic.when(() -> AwsBasicCredentials.create("AKID", "SECRET")).thenReturn(mockCreds);
				StaticCredentialsProvider mockStaticProvider = mock(StaticCredentialsProvider.class);
				staticCredStatic.when(() -> StaticCredentialsProvider.create(mockCreds)).thenReturn(mockStaticProvider);

				clientStatic.when(BedrockRuntimeAsyncClient::builder).thenReturn(clientBuilder);
				modelStatic.when(BedrockStreamingChatModel::builder).thenReturn(modelBuilder);

				spiedBuilder.region("us-east-1").accessKeyId("AKID").secretAccessKey("SECRET");
				ChatClient result = spiedBuilder.build();

				assertNotNull(result);
				basicCredStatic.verify(() -> AwsBasicCredentials.create("AKID", "SECRET"));
				staticCredStatic.verify(() -> StaticCredentialsProvider.create(mockCreds));
			}
		}

		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("build() uses DefaultCredentialsProvider when no keys are set")
		void buildUsesDefaultCredentialsWhenNoKeysSet()
		{
			BedrockChatBuilder spiedBuilder = spy(new BedrockChatBuilder(access));

			AiServices<Assistant> mockAiServices = mock(AiServices.class, RETURNS_SELF);
			Assistant mockAssistant = mock(Assistant.class);
			when(mockAiServices.build()).thenReturn(mockAssistant);
			doReturn(new Pair<>(mockAiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			BedrockRuntimeAsyncClientBuilder clientBuilder = mock(BedrockRuntimeAsyncClientBuilder.class, RETURNS_SELF);
			BedrockRuntimeAsyncClient mockClient = mock(BedrockRuntimeAsyncClient.class);
			when(clientBuilder.build()).thenReturn(mockClient);

			BedrockStreamingChatModel.Builder modelBuilder = mock(BedrockStreamingChatModel.Builder.class, RETURNS_SELF);
			BedrockStreamingChatModel mockModel = mock(BedrockStreamingChatModel.class);
			when(modelBuilder.build()).thenReturn(mockModel);

			try (MockedStatic<BedrockRuntimeAsyncClient> clientStatic = mockStatic(BedrockRuntimeAsyncClient.class);
				MockedStatic<BedrockStreamingChatModel> modelStatic = mockStatic(BedrockStreamingChatModel.class);
				MockedStatic<DefaultCredentialsProvider> defaultCredStatic = mockStatic(DefaultCredentialsProvider.class))
			{
				DefaultCredentialsProvider mockDefaultProvider = mock(DefaultCredentialsProvider.class);
				defaultCredStatic.when(DefaultCredentialsProvider::create).thenReturn(mockDefaultProvider);

				clientStatic.when(BedrockRuntimeAsyncClient::builder).thenReturn(clientBuilder);
				modelStatic.when(BedrockStreamingChatModel::builder).thenReturn(modelBuilder);

				spiedBuilder.region("us-east-1");
				ChatClient result = spiedBuilder.build();

				assertNotNull(result);
				defaultCredStatic.verify(DefaultCredentialsProvider::create);
			}
		}

		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("build() returns a non-null ChatClient")
		void buildReturnsNonNullChatClient()
		{
			BedrockChatBuilder spiedBuilder = spy(new BedrockChatBuilder(access));

			AiServices<Assistant> mockAiServices = mock(AiServices.class, RETURNS_SELF);
			Assistant mockAssistant = mock(Assistant.class);
			when(mockAiServices.build()).thenReturn(mockAssistant);
			doReturn(new Pair<>(mockAiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			BedrockRuntimeAsyncClientBuilder clientBuilder = mock(BedrockRuntimeAsyncClientBuilder.class, RETURNS_SELF);
			BedrockRuntimeAsyncClient mockClient = mock(BedrockRuntimeAsyncClient.class);
			when(clientBuilder.build()).thenReturn(mockClient);

			BedrockStreamingChatModel.Builder modelBuilder = mock(BedrockStreamingChatModel.Builder.class, RETURNS_SELF);
			BedrockStreamingChatModel mockModel = mock(BedrockStreamingChatModel.class);
			when(modelBuilder.build()).thenReturn(mockModel);

			try (MockedStatic<BedrockRuntimeAsyncClient> clientStatic = mockStatic(BedrockRuntimeAsyncClient.class);
				MockedStatic<BedrockStreamingChatModel> modelStatic = mockStatic(BedrockStreamingChatModel.class);
				MockedStatic<DefaultCredentialsProvider> defaultCredStatic = mockStatic(DefaultCredentialsProvider.class))
			{
				DefaultCredentialsProvider mockDefaultProvider = mock(DefaultCredentialsProvider.class);
				defaultCredStatic.when(DefaultCredentialsProvider::create).thenReturn(mockDefaultProvider);

				clientStatic.when(BedrockRuntimeAsyncClient::builder).thenReturn(clientBuilder);
				modelStatic.when(BedrockStreamingChatModel::builder).thenReturn(modelBuilder);

				spiedBuilder.region("us-east-1").modelId("us.anthropic.claude-sonnet-4-20250514-v1:0");
				ChatClient result = spiedBuilder.build();

				assertNotNull(result);
				assertInstanceOf(ChatClient.class, result);
			}
		}

		@SuppressWarnings("unchecked")
		@Test
		@DisplayName("build() with maxMemoryTokens wires TokenWindowChatMemory")
		void buildWithMaxMemoryTokensWiresTokenMemory()
		{
			BedrockChatBuilder spiedBuilder = spy(new BedrockChatBuilder(access));

			AiServices<Assistant> mockAiServices = mock(AiServices.class, RETURNS_SELF);
			Assistant mockAssistant = mock(Assistant.class);
			when(mockAiServices.build()).thenReturn(mockAssistant);
			doReturn(new Pair<>(mockAiServices, Collections.emptyList())).when(spiedBuilder).createAssistantBuilder();

			BedrockRuntimeAsyncClientBuilder clientBuilder = mock(BedrockRuntimeAsyncClientBuilder.class, RETURNS_SELF);
			BedrockRuntimeAsyncClient mockClient = mock(BedrockRuntimeAsyncClient.class);
			when(clientBuilder.build()).thenReturn(mockClient);

			BedrockStreamingChatModel.Builder modelBuilder = mock(BedrockStreamingChatModel.Builder.class, RETURNS_SELF);
			BedrockStreamingChatModel mockModel = mock(BedrockStreamingChatModel.class);
			when(modelBuilder.build()).thenReturn(mockModel);

			try (MockedStatic<BedrockRuntimeAsyncClient> clientStatic = mockStatic(BedrockRuntimeAsyncClient.class);
				MockedStatic<BedrockStreamingChatModel> modelStatic = mockStatic(BedrockStreamingChatModel.class);
				MockedStatic<DefaultCredentialsProvider> defaultCredStatic = mockStatic(DefaultCredentialsProvider.class);
				MockedStatic<TokenWindowChatMemory> memoryStatic = mockStatic(TokenWindowChatMemory.class, RETURNS_DEEP_STUBS))
			{
				DefaultCredentialsProvider mockDefaultProvider = mock(DefaultCredentialsProvider.class);
				defaultCredStatic.when(DefaultCredentialsProvider::create).thenReturn(mockDefaultProvider);

				clientStatic.when(BedrockRuntimeAsyncClient::builder).thenReturn(clientBuilder);
				modelStatic.when(BedrockStreamingChatModel::builder).thenReturn(modelBuilder);

				spiedBuilder.region("us-east-1").maxMemoryTokens(4096);
				ChatClient result = spiedBuilder.build();

				assertNotNull(result);
				memoryStatic.verify(TokenWindowChatMemory::builder);
			}
		}
	}
}
