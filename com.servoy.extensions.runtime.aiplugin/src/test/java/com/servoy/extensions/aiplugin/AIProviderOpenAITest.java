package com.servoy.extensions.aiplugin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
	@DisplayName("createOpenAiChatBuilder()")
	class CreateOpenAiChatBuilder
	{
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
			assertTrue(Arrays.asList(provider.getAllReturnedTypes()).contains(OpenAiChatBuilder.class));
		}
	}
}
