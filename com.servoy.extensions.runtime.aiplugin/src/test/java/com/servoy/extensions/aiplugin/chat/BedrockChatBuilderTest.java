package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mozilla.javascript.Function;

import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.bedrock.BedrockStreamingChatModel;
import dev.langchain4j.service.AiServices;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;

@ExtendWith(MockitoExtension.class)
@DisplayName("BedrockChatBuilder")
class BedrockChatBuilderTest
{
	@Mock
	private IClientPluginAccess access;

	private AiServices<Assistant> aiServices;

	private BedrockChatBuilder builder;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp()
	{
		aiServices = mock(AiServices.class, RETURNS_SELF);
		lenient().when(aiServices.build()).thenReturn(mock(Assistant.class));
		// the AiServices lookup is the seam of BaseChatBuilder: only that lookup is replaced
		builder = new BedrockChatBuilder(access)
		{
			@Override
			AiServices<Assistant> newAiServices()
			{
				return aiServices;
			}
		};
	}

	/**
	 * Builds the client (with the region set) and returns the model that the builder handed to the assistant.
	 */
	private BedrockStreamingChatModel builtModel() throws Exception
	{
		builder.region("us-east-1");
		ChatClient client = builder.build();
		try
		{
			ArgumentCaptor<StreamingChatModel> model = ArgumentCaptor.forClass(StreamingChatModel.class);
			verify(aiServices).streamingChatModel(model.capture());
			return assertInstanceOf(BedrockStreamingChatModel.class, model.getValue());
		}
		finally
		{
			// releases the Bedrock client that build() created
			client.close();
		}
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
		@DisplayName("default modelId is us.anthropic.claude-sonnet-4-20250514-v1:0 and there is no temperature")
		void defaultModelIdAndTemperature() throws Exception
		{
			ChatRequestParameters parameters = builtModel().defaultRequestParameters();
			assertEquals("us.anthropic.claude-sonnet-4-20250514-v1:0", parameters.modelName());
			assertNull(parameters.temperature());
		}

		@Test
		@DisplayName("without a region build() fails")
		void defaultRegionIsNull()
		{
			assertThrows(RuntimeException.class, () -> builder.build());
		}
	}

	@Nested
	@DisplayName("Configured values")
	class ConfiguredValues
	{
		@Test
		@DisplayName("modelId() sets the model id of the model")
		void modelIdIsUsed() throws Exception
		{
			builder.modelId("us.meta.llama3-70b-instruct-v1:0");
			assertEquals("us.meta.llama3-70b-instruct-v1:0", builtModel().defaultRequestParameters().modelName());
		}

		@Test
		@DisplayName("temperature() sets the temperature of the model")
		void temperatureIsUsed() throws Exception
		{
			builder.temperature(0.9);
			assertEquals(Double.valueOf(0.9), builtModel().defaultRequestParameters().temperature());
		}

		@Test
		@DisplayName("temperature() accepts null")
		void temperatureAcceptsNull() throws Exception
		{
			builder.temperature(0.5).temperature(null);
			assertNull(builtModel().defaultRequestParameters().temperature());
		}

		@Test
		@DisplayName("both keys give static credentials with these keys")
		void bothKeysGiveStaticCredentials()
		{
			AwsCredentialsProvider provider = BedrockChatDelegate.credentialsProvider("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");
			assertInstanceOf(StaticCredentialsProvider.class, provider);
			assertEquals("AKIAIOSFODNN7EXAMPLE", provider.resolveCredentials().accessKeyId());
			assertEquals("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", provider.resolveCredentials().secretAccessKey());
		}

		@Test
		@DisplayName("no keys give the default credentials chain")
		void noKeysGiveDefaultCredentials()
		{
			assertInstanceOf(DefaultCredentialsProvider.class, BedrockChatDelegate.credentialsProvider(null, null));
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

		@Test
		@DisplayName("build() returns a non-null ChatClient with the model and without memory")
		void buildReturnsNonNullChatClient() throws Exception
		{
			builder.region("us-east-1").modelId("us.anthropic.claude-sonnet-4-20250514-v1:0");
			ChatClient result = builder.build();
			try
			{
				assertNotNull(result);
				verify(aiServices).streamingChatModel(any(BedrockStreamingChatModel.class));
				verify(aiServices, never()).chatMemory(any(ChatMemory.class));
			}
			finally
			{
				result.close();
			}
		}

		@Test
		@DisplayName("build() with maxMemoryTokens configures a token window memory")
		void buildWithMaxMemoryTokensWiresTokenMemory() throws Exception
		{
			builder.region("us-east-1").maxMemoryTokens(4096);
			ChatClient result = builder.build();
			try
			{
				assertNotNull(result);
				verify(aiServices).chatMemory(any(TokenWindowChatMemory.class));
			}
			finally
			{
				result.close();
			}
		}
	}
}
