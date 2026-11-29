package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;

@DisplayName("ChatResponse")
class ChatResponseTest
{
	@Test
	@DisplayName("exposes the prompt, the full response and the values of the wrapped response")
	void exposesValues()
	{
		TokenUsage usage = new TokenUsage(10, 20);
		dev.langchain4j.model.chat.response.ChatResponse wrapped = dev.langchain4j.model.chat.response.ChatResponse.builder()
			.id("resp-1")
			.aiMessage(AiMessage.builder().text("answer").thinking("reasoning").build())
			.finishReason(FinishReason.STOP)
			.tokenUsage(usage)
			.build();

		ChatResponse response = new ChatResponse("question", wrapped, "answer");

		assertEquals("question", response.getPrompt());
		assertEquals("answer", response.getResponse());
		assertEquals("resp-1", response.getId());
		assertEquals("reasoning", response.getThinking());
		assertEquals(FinishReason.STOP, response.getFinishReason());
		assertSame(usage, response.getTokenUsage());
	}

	@Test
	@DisplayName("optional values are null when the model did not provide them")
	void optionalValuesNull()
	{
		dev.langchain4j.model.chat.response.ChatResponse wrapped = dev.langchain4j.model.chat.response.ChatResponse.builder()
			.aiMessage(AiMessage.from("answer"))
			.build();

		ChatResponse response = new ChatResponse("question", wrapped, "answer");

		assertNull(response.getId());
		assertNull(response.getThinking());
		assertNull(response.getFinishReason());
		assertNull(response.getTokenUsage());
	}
}
