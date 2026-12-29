package com.servoy.extensions.aiplugin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.servoy.extensions.aiplugin.chat.AnthropicChatBuilder;
import com.servoy.j2db.plugins.IClientPluginAccess;

@ExtendWith(MockitoExtension.class)
@DisplayName("AIProvider - Anthropic support")
class AIProviderAnthropicTest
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
	@DisplayName("createAnthropicChatBuilder()")
	class CreateAnthropicChatBuilder
	{
		@Test
		@DisplayName("returns a new instance each time")
		void returnsNewInstanceEachTime()
		{
			AnthropicChatBuilder first = provider.createAnthropicChatBuilder();
			AnthropicChatBuilder second = provider.createAnthropicChatBuilder();
			assertNotSame(first, second);
		}
	}

	@Nested
	@DisplayName("getAllReturnedTypes()")
	class GetAllReturnedTypes
	{
		@Test
		@DisplayName("includes AnthropicChatBuilder in returned types")
		void includesAnthropicChatBuilder()
		{
			Class< ? >[] types = provider.getAllReturnedTypes();
			List<Class< ? >> typeList = Arrays.asList(types);
			assertTrue(typeList.contains(AnthropicChatBuilder.class));
		}
	}
}
