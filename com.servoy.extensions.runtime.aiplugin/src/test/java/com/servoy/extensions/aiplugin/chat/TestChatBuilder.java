package com.servoy.extensions.aiplugin.chat;

import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;

import org.mockito.ArgumentCaptor;

import com.servoy.j2db.plugins.IClientPluginAccess;
import com.servoy.j2db.util.Pair;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.tool.ToolExecutor;

/**
 * Minimal concrete {@link BaseChatBuilder} for tests, plus helpers to look at what the base builder
 * hands to {@link AiServices} without needing a real model.
 */
class TestChatBuilder extends BaseChatBuilder<TestChatBuilder>
{
	private AiServices<Assistant> aiServices;

	TestChatBuilder(IClientPluginAccess access)
	{
		super(access);
	}

	/** The AiServices lookup is the seam of BaseChatBuilder: a test gets a mock instead of a real assistant builder. */
	@Override
	AiServices<Assistant> newAiServices()
	{
		return aiServices;
	}

	@Override
	public ChatClient build()
	{
		return null;
	}

	/** The mocked AiServices builder and the result of createAssistantBuilder(). */
	record Assembled(AiServices<Assistant> aiServices, Pair<AiServices<Assistant>, List< ? extends AutoCloseable>> result)
	{
	}

	@SuppressWarnings("unchecked")
	Assembled assemble()
	{
		aiServices = mock(AiServices.class, RETURNS_SELF);
		return new Assembled(aiServices, createAssistantBuilder());
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	Map<ToolSpecification, ToolExecutor> registeredTools()
	{
		Assembled assembled = assemble();
		ArgumentCaptor<Map> captor = ArgumentCaptor.forClass(Map.class);
		verify(assembled.aiServices()).tools(captor.capture());
		return captor.getValue();
	}
}
