package com.servoy.extensions.aiplugin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.servoy.extensions.aiplugin.chat.ChatClient;
import com.servoy.extensions.aiplugin.chat.OpenAiChatBuilder;
import com.servoy.j2db.plugins.IClientPluginAccess;

@ExtendWith(MockitoExtension.class)
@DisplayName("AIProvider - OpenAI Responses API support")
class AIProviderOpenAITest
{
	@Mock
	private IClientPluginAccess access;

	private AIProvider provider;

	@BeforeEach
	void setUp()
	{
		provider = new AIProvider(access);
	}

	@Nested
	@DisplayName("createOpenAIClient()")
	class CreateOpenAIClient
	{
		@Test
		@DisplayName("returns a non-null ChatClient")
		void returnsNonNullChatClient()
		{
			ChatClient result = provider.createOpenAIClient("test-api-key", "gpt-5");
			assertNotNull(result);
		}

		@Test
		@DisplayName("returns a distinct instance each call")
		void returnsDistinctInstanceEachCall()
		{
			ChatClient first = provider.createOpenAIClient("test-api-key", "gpt-5");
			ChatClient second = provider.createOpenAIClient("test-api-key", "gpt-5");
			assertNotSame(first, second);
		}
	}

	@Nested
	@DisplayName("createOpenAiChatBuilder()")
	class CreateOpenAiChatBuilder
	{
		@Test
		@DisplayName("returns an OpenAiChatBuilder instance")
		void returnsOpenAiChatBuilder()
		{
			Object result = provider.createOpenAiChatBuilder();
			assertInstanceOf(OpenAiChatBuilder.class, result);
		}

		@Test
		@DisplayName("returns a new instance each time")
		void returnsNewInstanceEachTime()
		{
			OpenAiChatBuilder first = provider.createOpenAiChatBuilder();
			OpenAiChatBuilder second = provider.createOpenAiChatBuilder();
			assertNotSame(first, second);
		}
	}

	@Nested
	@DisplayName("getAllReturnedTypes()")
	class GetAllReturnedTypes
	{
		@Test
		@DisplayName("includes OpenAiChatBuilder in returned types")
		void includesOpenAiChatBuilder()
		{
			Class< ? >[] types = provider.getAllReturnedTypes();
			boolean found = false;
			for (Class< ? > type : types)
			{
				if (type == OpenAiChatBuilder.class)
				{
					found = true;
					break;
				}
			}
			assertTrue(found);
		}
	}
}
