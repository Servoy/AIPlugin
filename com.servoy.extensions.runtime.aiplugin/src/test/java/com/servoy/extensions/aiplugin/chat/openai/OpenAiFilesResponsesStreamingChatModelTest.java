package com.servoy.extensions.aiplugin.chat.openai;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.openai.client.OpenAIClient;
import com.openai.core.JsonMissing;
import com.openai.core.http.StreamResponse;
import com.openai.models.ReasoningEffort;
import com.openai.models.responses.ResponseCompletedEvent;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseCreatedEvent;
import com.openai.models.responses.ResponseError;
import com.openai.models.responses.ResponseErrorEvent;
import com.openai.models.responses.ResponseFailedEvent;
import com.openai.models.responses.ResponseFunctionCallArgumentsDeltaEvent;
import com.openai.models.responses.ResponseFunctionCallArgumentsDoneEvent;
import com.openai.models.responses.ResponseFunctionToolCall;
import com.openai.models.responses.ResponseIncompleteEvent;
import com.openai.models.responses.ResponseInputContent;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputItemAddedEvent;
import com.openai.models.responses.ResponseOutputMessage;
import com.openai.models.responses.ResponseOutputRefusal;
import com.openai.models.responses.ResponseOutputText;
import com.openai.models.responses.ResponseReasoningItem;
import com.openai.models.responses.ResponseReasoningSummaryTextDeltaEvent;
import com.openai.models.responses.ResponseReasoningTextDeltaEvent;
import com.openai.models.responses.ResponseStatus;
import com.openai.models.responses.ResponseStreamEvent;
import com.openai.models.responses.ResponseTextDeltaEvent;
import com.openai.models.responses.ResponseUsage;
import com.openai.services.blocking.ResponseService;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.PdfFileContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.pdf.PdfFile;
import dev.langchain4j.exception.ContentFilteredException;
import dev.langchain4j.exception.UnsupportedFeatureException;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.DefaultChatRequestParameters;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.CompleteToolCall;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.PartialToolCall;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openaiofficial.OpenAiOfficialResponsesChatRequestParameters;
import dev.langchain4j.model.openaiofficial.OpenAiOfficialTokenUsage;
import dev.langchain4j.model.output.FinishReason;

@DisplayName("OpenAiFilesResponsesStreamingChatModel")
class OpenAiFilesResponsesStreamingChatModelTest
{
	// ---------------------------------------------------------------- helpers

	/** Records every callback of a streaming handler; the complete/error callbacks also complete a future. */
	static class RecordingHandler implements StreamingChatResponseHandler
	{
		final StringBuilder text = new StringBuilder();
		final List<String> thinking = new ArrayList<>();
		final List<PartialToolCall> partialToolCalls = new ArrayList<>();
		final List<CompleteToolCall> completeToolCalls = new ArrayList<>();
		final CompletableFuture<ChatResponse> response = new CompletableFuture<>();
		final CompletableFuture<Throwable> error = new CompletableFuture<>();

		@Override
		public void onPartialResponse(String partialResponse)
		{
			text.append(partialResponse);
		}

		@Override
		public void onPartialThinking(PartialThinking partialThinking)
		{
			thinking.add(partialThinking.text());
		}

		@Override
		public void onPartialToolCall(PartialToolCall partialToolCall)
		{
			partialToolCalls.add(partialToolCall);
		}

		@Override
		public void onCompleteToolCall(CompleteToolCall completeToolCall)
		{
			completeToolCalls.add(completeToolCall);
		}

		@Override
		public void onCompleteResponse(ChatResponse completeResponse)
		{
			response.complete(completeResponse);
		}

		@Override
		public void onError(Throwable t)
		{
			error.complete(t);
		}
	}

	private static OpenAiOfficialResponsesChatRequestParameters.Builder paramsBuilder()
	{
		return OpenAiOfficialResponsesChatRequestParameters.builder().modelName("gpt-5");
	}

	private static OpenAiOfficialResponsesChatRequestParameters params()
	{
		return paramsBuilder().build();
	}

	private static ChatRequest request(OpenAiOfficialResponsesChatRequestParameters parameters, ChatMessage... messages)
	{
		return ChatRequest.builder().messages(messages).parameters(parameters).build();
	}

	private static List<ResponseInputItem> inputItems(ResponseCreateParams p)
	{
		return p.input().orElseThrow().asResponse();
	}

	private static List<ResponseInputContent> userContents(ResponseCreateParams p)
	{
		return inputItems(p).get(0).asEasyInputMessage().content().asResponseInputMessageContentList();
	}

	private static ResponseStreamEvent textDelta(String delta)
	{
		ResponseTextDeltaEvent e = mock(ResponseTextDeltaEvent.class);
		when(e.delta()).thenReturn(delta);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isOutputTextDelta()).thenReturn(true);
		when(ev.asOutputTextDelta()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent created(String id)
	{
		com.openai.models.responses.Response r = mock(com.openai.models.responses.Response.class);
		when(r.id()).thenReturn(id);
		ResponseCreatedEvent e = mock(ResponseCreatedEvent.class);
		when(e.response()).thenReturn(r);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isCreated()).thenReturn(true);
		when(ev.asCreated()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent reasoningTextDelta(String delta)
	{
		ResponseReasoningTextDeltaEvent e = mock(ResponseReasoningTextDeltaEvent.class);
		when(e.delta()).thenReturn(delta);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isReasoningTextDelta()).thenReturn(true);
		when(ev.asReasoningTextDelta()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent reasoningSummaryDelta(String delta)
	{
		ResponseReasoningSummaryTextDeltaEvent e = mock(ResponseReasoningSummaryTextDeltaEvent.class);
		when(e.delta()).thenReturn(delta);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isReasoningSummaryTextDelta()).thenReturn(true);
		when(ev.asReasoningSummaryTextDelta()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent functionCallAdded(String itemId, String callId, String name)
	{
		ResponseFunctionToolCall call = ResponseFunctionToolCall.builder().id(itemId).callId(callId).name(name).arguments("").build();
		ResponseOutputItemAddedEvent e = mock(ResponseOutputItemAddedEvent.class);
		when(e.item()).thenReturn(ResponseOutputItem.ofFunctionCall(call));
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isOutputItemAdded()).thenReturn(true);
		when(ev.asOutputItemAdded()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent functionCallArgsDelta(String itemId, String delta)
	{
		ResponseFunctionCallArgumentsDeltaEvent e = mock(ResponseFunctionCallArgumentsDeltaEvent.class);
		when(e.itemId()).thenReturn(itemId);
		when(e.delta()).thenReturn(delta);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isFunctionCallArgumentsDelta()).thenReturn(true);
		when(ev.asFunctionCallArgumentsDelta()).thenReturn(e);
		return ev;
	}

	private static ResponseStreamEvent functionCallArgsDone(String itemId, String arguments)
	{
		ResponseFunctionCallArgumentsDoneEvent e = mock(ResponseFunctionCallArgumentsDoneEvent.class);
		when(e.itemId()).thenReturn(itemId);
		when(e.arguments()).thenReturn(arguments);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isFunctionCallArgumentsDone()).thenReturn(true);
		when(ev.asFunctionCallArgumentsDone()).thenReturn(e);
		return ev;
	}

	private static com.openai.models.responses.Response response(ResponseStatus status, ResponseUsage usage)
	{
		com.openai.models.responses.Response r = mock(com.openai.models.responses.Response.class);
		when(r.status()).thenReturn(Optional.ofNullable(status));
		when(r.usage()).thenReturn(Optional.ofNullable(usage));
		return r;
	}

	private static ResponseUsage usage(long in, long out, long total, long cached, long reasoning)
	{
		ResponseUsage u = mock(ResponseUsage.class);
		ResponseUsage.InputTokensDetails inDetails = mock(ResponseUsage.InputTokensDetails.class);
		ResponseUsage.OutputTokensDetails outDetails = mock(ResponseUsage.OutputTokensDetails.class);
		when(inDetails.cachedTokens()).thenReturn(cached);
		when(inDetails._cacheWriteTokens()).thenReturn(JsonMissing.of());
		when(outDetails.reasoningTokens()).thenReturn(reasoning);
		when(u.inputTokens()).thenReturn(in);
		when(u.outputTokens()).thenReturn(out);
		when(u.totalTokens()).thenReturn(total);
		when(u.inputTokensDetails()).thenReturn(inDetails);
		when(u.outputTokensDetails()).thenReturn(outDetails);
		return u;
	}

	private static ResponseStreamEvent completed(com.openai.models.responses.Response response)
	{
		ResponseCompletedEvent e = mock(ResponseCompletedEvent.class);
		when(e.response()).thenReturn(response);
		ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
		when(ev.isCompleted()).thenReturn(true);
		when(ev.asCompleted()).thenReturn(e);
		return ev;
	}

	private static ResponseOutputItem messageItem(String text)
	{
		return ResponseOutputItem.ofMessage(ResponseOutputMessage.builder()
			.id("msg_1")
			.addContent(ResponseOutputText.builder().text(text).annotations(List.of()).build())
			.status(ResponseOutputMessage.Status.COMPLETED)
			.build());
	}

	private static ResponseOutputItem reasoningItem(String summaryText, String encrypted)
	{
		ResponseReasoningItem.Builder b = ResponseReasoningItem.builder()
			.id("rs_1")
			.summary(List.of(ResponseReasoningItem.Summary.builder().text(summaryText).build()));
		if (encrypted != null)
		{
			b.encryptedContent(encrypted);
		}
		return ResponseOutputItem.ofReasoning(b.build());
	}

	// ---------------------------------------------------------------- builder / configuration

	@Nested
	@DisplayName("Builder and configuration")
	class BuilderTests
	{
		private final OpenAIClient client = mock(OpenAIClient.class);

		@Test
		@DisplayName("requires a model name")
		void requiresModelName()
		{
			assertThrows(IllegalArgumentException.class,
				() -> OpenAiFilesResponsesStreamingChatModel.builder().client(client).build());
		}

		@Test
		@DisplayName("store defaults to false")
		void storeDefaultsToFalse()
		{
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").build();
			assertEquals(Boolean.FALSE, ((OpenAiOfficialResponsesChatRequestParameters)model.defaultRequestParameters()).store());
		}

		@Test
		@DisplayName("builder options end up in the default request parameters")
		void builderOptionsAreCopied()
		{
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder()
				.client(client)
				.modelName("gpt-5")
				.temperature(0.3)
				.topP(0.9)
				.maxOutputTokens(123)
				.store(true)
				.previousResponseId("resp_1")
				.reasoningEffort(ReasoningEffort.HIGH)
				.textVerbosity("low")
				.strictTools(true)
				.build();

			OpenAiOfficialResponsesChatRequestParameters p = (OpenAiOfficialResponsesChatRequestParameters)model.defaultRequestParameters();
			assertEquals("gpt-5", p.modelName());
			assertEquals(0.3, p.temperature());
			assertEquals(0.9, p.topP());
			assertEquals(123, p.maxOutputTokens());
			assertEquals(Boolean.TRUE, p.store());
			assertEquals("resp_1", p.previousResponseId());
			assertEquals(ReasoningEffort.HIGH, p.reasoningEffort());
			assertEquals("low", p.textVerbosity());
			assertEquals(Boolean.TRUE, p.strictTools());
		}

		@Test
		@DisplayName("builder options win over defaultRequestParameters")
		void builderWinsOverDefaultRequestParameters()
		{
			OpenAiOfficialResponsesChatRequestParameters defaults = paramsBuilder().temperature(0.1).previousResponseId("old").build();
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder()
				.client(client)
				.defaultRequestParameters(defaults)
				.temperature(0.7)
				.build();

			OpenAiOfficialResponsesChatRequestParameters p = (OpenAiOfficialResponsesChatRequestParameters)model.defaultRequestParameters();
			assertEquals("gpt-5", p.modelName());
			assertEquals(0.7, p.temperature());
			assertEquals("old", p.previousResponseId());
		}

		@Test
		@DisplayName("plain (non OpenAI) default request parameters are accepted")
		void plainDefaultParametersAccepted()
		{
			ChatRequestParameters plain = DefaultChatRequestParameters.builder().modelName("gpt-5-mini").temperature(0.4).build();
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).defaultRequestParameters(plain).build();
			assertEquals("gpt-5-mini", model.defaultRequestParameters().modelName());
			assertEquals(0.4, model.defaultRequestParameters().temperature());
		}

		@Test
		@DisplayName("unsupported default request parameters are rejected at build time")
		void unsupportedDefaultParametersRejected()
		{
			ChatRequestParameters bad = DefaultChatRequestParameters.builder().modelName("gpt-5").topK(5).build();
			assertThrows(UnsupportedFeatureException.class,
				() -> OpenAiFilesResponsesStreamingChatModel.builder().client(client).defaultRequestParameters(bad).build());
		}

		@Test
		@DisplayName("deprecated strict(...) sets both strict flags")
		@SuppressWarnings("deprecation")
		void deprecatedStrict()
		{
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").strict(true).build();
			OpenAiOfficialResponsesChatRequestParameters p = (OpenAiOfficialResponsesChatRequestParameters)model.defaultRequestParameters();
			assertEquals(Boolean.TRUE, p.strictTools());
			assertEquals(Boolean.TRUE, p.strictJsonSchema());
		}

		@Test
		@DisplayName("deprecated string reasoningEffort is mapped and null is accepted")
		@SuppressWarnings("deprecation")
		void deprecatedReasoningEffort()
		{
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").reasoningEffort("low").build();
			assertEquals(ReasoningEffort.LOW, ((OpenAiOfficialResponsesChatRequestParameters)model.defaultRequestParameters()).reasoningEffort());
			assertDoesNotThrow(() -> OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").reasoningEffort((String)null).build());
		}

		@Test
		@DisplayName("listeners are copied, variadic form works")
		void listeners()
		{
			dev.langchain4j.model.chat.listener.ChatModelListener l = mock(dev.langchain4j.model.chat.listener.ChatModelListener.class);
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").listeners(l).build();
			assertEquals(List.of(l), model.listeners());
		}

		@Test
		@DisplayName("provider and capabilities")
		void providerAndCapabilities()
		{
			OpenAiFilesResponsesStreamingChatModel model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").build();
			assertEquals(dev.langchain4j.model.ModelProvider.OPEN_AI, model.provider());
			assertTrue(model.supportedCapabilities().contains(dev.langchain4j.model.chat.Capability.RESPONSE_FORMAT_JSON_SCHEMA));
		}
	}

	// ---------------------------------------------------------------- doChat

	@Nested
	@DisplayName("doChat")
	class DoChatTests
	{
		private OpenAIClient client;
		private ResponseService responses;
		private ExecutorService executor;
		private OpenAiFilesResponsesStreamingChatModel model;

		@SuppressWarnings("unchecked")
		private final StreamResponse<ResponseStreamEvent> stream = mock(StreamResponse.class);

		@BeforeEach
		void setUp()
		{
			client = mock(OpenAIClient.class);
			responses = mock(ResponseService.class);
			when(client.responses()).thenReturn(responses);
			executor = Executors.newSingleThreadExecutor();
			model = OpenAiFilesResponsesStreamingChatModel.builder().client(client).modelName("gpt-5").executorService(executor).build();
		}

		@AfterEach
		void tearDown()
		{
			executor.shutdownNow();
		}

		private ChatRequest chatRequest()
		{
			return ChatRequest.builder().messages(UserMessage.from("hi")).parameters((ChatRequestParameters)model.defaultRequestParameters()).build();
		}

		@Test
		@DisplayName("streams events from the client to the handler and closes the stream")
		void streamsEvents() throws Exception
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			List<ResponseStreamEvent> events = List.of(created("resp_1"), textDelta("Hi"),
				completed(response(ResponseStatus.COMPLETED, usage(1, 1, 2, 0, 0))));
			when(stream.stream()).thenReturn(events.stream());

			RecordingHandler handler = new RecordingHandler();
			model.doChat(chatRequest(), handler);

			ChatResponse r = handler.response.get(5, TimeUnit.SECONDS);
			assertEquals("Hi", r.aiMessage().text());
			assertEquals("Hi", handler.text.toString());
			verify(stream, org.mockito.Mockito.timeout(5000)).close();
		}

		@Test
		@DisplayName("the request sent to the client carries the configured model and input")
		void sendsRequest() throws Exception
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			ResponseStreamEvent done = completed(response(ResponseStatus.COMPLETED, null));
			when(stream.stream()).thenReturn(Stream.of(done));

			RecordingHandler handler = new RecordingHandler();
			model.doChat(chatRequest(), handler);
			handler.response.get(5, TimeUnit.SECONDS);

			var captor = org.mockito.ArgumentCaptor.forClass(ResponseCreateParams.class);
			verify(responses).createStreaming(captor.capture());
			assertEquals("gpt-5", captor.getValue().model().orElseThrow().asChat().asString());
			assertEquals(1, inputItems(captor.getValue()).size());
		}

		@Test
		@DisplayName("an exception while reading the stream is mapped and reported")
		void streamFailure() throws Exception
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			when(stream.stream()).thenThrow(new IllegalStateException("connection lost"));

			RecordingHandler handler = new RecordingHandler();
			model.doChat(chatRequest(), handler);

			assertNotNull(handler.error.get(5, TimeUnit.SECONDS));
			assertFalse(handler.response.isDone());
		}

		@Test
		@DisplayName("an exception while starting the request is reported to the handler")
		void startFailure() throws Exception
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenThrow(new IllegalStateException("no network"));

			RecordingHandler handler = new RecordingHandler();
			model.doChat(chatRequest(), handler);

			assertNotNull(handler.error.get(5, TimeUnit.SECONDS));
		}

		@Test
		@DisplayName("unsupported request parameters throw before anything is sent")
		void invalidParameters()
		{
			ChatRequest bad = ChatRequest.builder().messages(UserMessage.from("hi"))
				.parameters(DefaultChatRequestParameters.builder().modelName("gpt-5").topK(3).build()).build();
			assertThrows(UnsupportedFeatureException.class, () -> model.doChat(bad, new RecordingHandler()));
		}

		// ---- the events of the Responses API stream, delivered through doChat

		/** Streams the given events through doChat and waits until the stream is closed (all events handled). */
		private void streamEvents(StreamingChatResponseHandler handler, ResponseStreamEvent... events)
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			when(stream.stream()).thenReturn(Stream.of(events));
			model.doChat(chatRequest(), handler);
			verify(stream, org.mockito.Mockito.timeout(5000).atLeastOnce()).close();
		}

		/** A handler that cancels the request as soon as it receives the first text. */
		private static class CancellingHandler extends RecordingHandler
		{
			@Override
			public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context)
			{
				super.onPartialResponse(partialResponse.text());
				context.streamingHandle().cancel();
			}
		}

		private static ResponseStreamEvent failedEvent(com.openai.models.responses.Response failedResponse)
		{
			ResponseFailedEvent e = mock(ResponseFailedEvent.class);
			when(e.response()).thenReturn(failedResponse);
			ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
			when(ev.isFailed()).thenReturn(true);
			when(ev.asFailed()).thenReturn(e);
			return ev;
		}

		@Test
		@DisplayName("text deltas are streamed and accumulated into the final message")
		void textStreaming()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, created("resp_1"), textDelta("Hel"), textDelta(""), textDelta("lo"),
				completed(response(ResponseStatus.COMPLETED, usage(1, 2, 3, 0, 0))));

			assertEquals("Hello", recorder.text.toString());
			ChatResponse r = recorder.response.getNow(null);
			assertNotNull(r);
			assertEquals("Hello", r.aiMessage().text());
			assertEquals(FinishReason.STOP, r.finishReason());
			assertEquals("resp_1", r.metadata().id());
			assertEquals("gpt-5", r.metadata().modelName());
			assertEquals(3, r.tokenUsage().totalTokenCount());
		}

		@Test
		@DisplayName("reasoning deltas are reported as partial thinking")
		void reasoningStreaming()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, reasoningTextDelta("a"), reasoningSummaryDelta("b"), reasoningTextDelta(""));
			assertEquals(List.of("a", "b"), recorder.thinking);
		}

		@Test
		@DisplayName("function calls are assembled from added/delta/done events")
		void functionCallStreaming()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, functionCallAdded("item_1", "call_1", "lookup"), functionCallArgsDelta("item_1", "{\"q\":"),
				functionCallArgsDelta("item_1", ""), functionCallArgsDelta("item_1", "1}"), functionCallArgsDone("item_1", "{\"q\":1}"),
				completed(response(ResponseStatus.COMPLETED, null)));

			assertEquals(2, recorder.partialToolCalls.size());
			assertEquals("call_1", recorder.partialToolCalls.get(0).id());
			assertEquals("lookup", recorder.partialToolCalls.get(0).name());
			assertEquals(1, recorder.completeToolCalls.size());
			assertEquals(0, recorder.completeToolCalls.get(0).index());
			assertEquals("{\"q\":1}", recorder.completeToolCalls.get(0).toolExecutionRequest().arguments());

			ChatResponse r = recorder.response.getNow(null);
			assertNotNull(r);
			assertEquals(FinishReason.TOOL_EXECUTION, r.finishReason());
			assertEquals(1, r.aiMessage().toolExecutionRequests().size());
		}

		@Test
		@DisplayName("two function calls get increasing indices")
		void twoFunctionCalls()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, functionCallAdded("item_1", "call_1", "a"), functionCallAdded("item_2", "call_2", "b"),
				functionCallArgsDone("item_2", "{}"), functionCallArgsDone("item_1", "{}"));
			assertEquals(1, recorder.completeToolCalls.get(0).index());
			assertEquals(0, recorder.completeToolCalls.get(1).index());
		}

		@Test
		@DisplayName("deltas/done for an unknown item id are ignored")
		void unknownItemIgnored()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, functionCallArgsDelta("nope", "x"), functionCallArgsDone("nope", "{}"));
			assertTrue(recorder.partialToolCalls.isEmpty());
			assertTrue(recorder.completeToolCalls.isEmpty());
			assertFalse(recorder.error.isDone());
		}

		@Test
		@DisplayName("incomplete response completes normally with finish reason LENGTH")
		void incomplete()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, textDelta("partial"), incompleteEvent(response(ResponseStatus.INCOMPLETE, null)));

			ChatResponse r = recorder.response.getNow(null);
			assertNotNull(r);
			assertEquals(FinishReason.LENGTH, r.finishReason());
			assertEquals("partial", r.aiMessage().text());
		}

		@Test
		@DisplayName("error event reports a RuntimeException")
		void errorEvent() throws Exception
		{
			ResponseErrorEvent e = mock(ResponseErrorEvent.class);
			when(e.message()).thenReturn("boom");
			ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
			when(ev.isError()).thenReturn(true);
			when(ev.asError()).thenReturn(e);

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, ev);

			assertTrue(recorder.error.get(5, TimeUnit.SECONDS).getMessage().contains("boom"));
		}

		@Test
		@DisplayName("failed event reports the error message")
		void failedEvent() throws Exception
		{
			ResponseError error = mock(ResponseError.class);
			when(error.message()).thenReturn("quota exceeded");
			com.openai.models.responses.Response failed = mock(com.openai.models.responses.Response.class);
			when(failed.error()).thenReturn(Optional.of(error));

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, failedEvent(failed));

			assertTrue(recorder.error.get(5, TimeUnit.SECONDS).getMessage().contains("quota exceeded"));
		}

		@Test
		@DisplayName("failed event without an error reports a default message")
		void failedEventWithoutError() throws Exception
		{
			com.openai.models.responses.Response failed = mock(com.openai.models.responses.Response.class);

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, failedEvent(failed));

			assertTrue(recorder.error.get(5, TimeUnit.SECONDS).getMessage().contains("Response failed"));
		}

		@Test
		@DisplayName("failed event with a blank message falls back to the error's toString")
		void failedBlankMessage() throws Exception
		{
			ResponseError error = mock(ResponseError.class);
			when(error.message()).thenReturn(" ");
			when(error.toString()).thenReturn("ERR-OBJECT");
			com.openai.models.responses.Response failed = mock(com.openai.models.responses.Response.class);
			when(failed.error()).thenReturn(Optional.of(error));

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, failedEvent(failed));

			assertTrue(recorder.error.get(5, TimeUnit.SECONDS).getMessage().contains("ERR-OBJECT"));
		}

		@Test
		@DisplayName("cancelling during the stream stops later events and reports a CancellationException")
		void cancelled() throws Exception
		{
			CancellingHandler recorder = new CancellingHandler();
			streamEvents(recorder, textDelta("a"), textDelta("b"));

			assertInstanceOf(CancellationException.class, recorder.error.get(5, TimeUnit.SECONDS));
			assertEquals("a", recorder.text.toString());
		}

		@Test
		@DisplayName("no completion is delivered after cancellation")
		void noCompletionWhenCancelled() throws Exception
		{
			CancellingHandler recorder = new CancellingHandler();
			streamEvents(recorder, textDelta("x"), completed(response(ResponseStatus.COMPLETED, null)));

			assertInstanceOf(CancellationException.class, recorder.error.get(5, TimeUnit.SECONDS));
			assertFalse(recorder.response.isDone());
		}

		@Test
		@DisplayName("a failing user handler on completion is reported through onError")
		void completionHandlerThrows() throws Exception
		{
			RecordingHandler failing = new RecordingHandler()
			{
				@Override
				public void onCompleteResponse(ChatResponse completeResponse)
				{
					throw new IllegalStateException("handler broke");
				}
			};
			streamEvents(failing, completed(response(ResponseStatus.COMPLETED, null)));

			assertInstanceOf(IllegalStateException.class, failing.error.get(5, TimeUnit.SECONDS));
		}

		@Test
		@DisplayName("unknown events are tolerated")
		void unknownEvent()
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, mock(ResponseStreamEvent.class));

			assertFalse(recorder.error.isDone());
			assertFalse(recorder.response.isDone());
		}

		// ---- request validation (before anything is sent)

		private void assertRejected(ChatRequestParameters parameters)
		{
			ChatRequest bad = ChatRequest.builder().messages(UserMessage.from("hi")).parameters(parameters).build();
			assertThrows(UnsupportedFeatureException.class, () -> model.doChat(bad, new RecordingHandler()));
			verify(responses, never()).createStreaming(any(ResponseCreateParams.class));
		}

		@Test
		@DisplayName("frequencyPenalty is rejected")
		void frequencyPenaltyRejected()
		{
			assertRejected(DefaultChatRequestParameters.builder().modelName("gpt-5").frequencyPenalty(0.1).build());
		}

		@Test
		@DisplayName("presencePenalty is rejected")
		void presencePenaltyRejected()
		{
			assertRejected(DefaultChatRequestParameters.builder().modelName("gpt-5").presencePenalty(0.1).build());
		}

		@Test
		@DisplayName("stop sequences are rejected")
		void stopSequencesRejected()
		{
			assertRejected(DefaultChatRequestParameters.builder().modelName("gpt-5").stopSequences(List.of("x")).build());
		}

		@Test
		@DisplayName("an empty list of stop sequences is accepted")
		void emptyStopSequencesAccepted()
		{
			ChatRequest request = ChatRequest.builder().messages(UserMessage.from("hi"))
				.parameters(paramsBuilder().stopSequences(List.of()).build()).build();
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			when(stream.stream()).thenAnswer(i -> Stream.empty());

			assertDoesNotThrow(() -> model.doChat(request, new RecordingHandler()));
			verify(responses).createStreaming(any(ResponseCreateParams.class));
		}

		// ---- what the final response is turned into

		/** Streams a single completed event and returns what the handler got as the complete response. */
		private ChatResponse complete(com.openai.models.responses.Response response)
		{
			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, completed(response));
			return recorder.response.getNow(null);
		}

		private ChatResponse completeWithOutput(ResponseOutputItem... items)
		{
			com.openai.models.responses.Response r = response(ResponseStatus.COMPLETED, null);
			when(r.output()).thenReturn(List.of(items));
			return complete(r);
		}

		private static ResponseStreamEvent incompleteEvent(com.openai.models.responses.Response incompleteResponse)
		{
			ResponseIncompleteEvent e = mock(ResponseIncompleteEvent.class);
			when(e.response()).thenReturn(incompleteResponse);
			ResponseStreamEvent ev = mock(ResponseStreamEvent.class);
			when(ev.isIncomplete()).thenReturn(true);
			when(ev.asIncomplete()).thenReturn(e);
			return ev;
		}

		@Test
		@DisplayName("a failed status ends with finish reason OTHER")
		void failedStatusIsOther()
		{
			assertEquals(FinishReason.OTHER, complete(response(ResponseStatus.FAILED, null)).finishReason());
		}

		@Test
		@DisplayName("an unknown status ends with finish reason OTHER")
		void unknownStatusIsOther()
		{
			assertEquals(FinishReason.OTHER, complete(response(ResponseStatus.of("whatever"), null)).finishReason());
		}

		@Test
		@DisplayName("a response without a status has no finish reason")
		void noStatusNoFinishReason()
		{
			assertNull(complete(response(null, null)).finishReason());
		}

		@Test
		@DisplayName("an incomplete response because of the content filter ends with finish reason CONTENT_FILTER")
		void incompleteByContentFilter()
		{
			com.openai.models.responses.Response filtered = response(ResponseStatus.INCOMPLETE, null);
			when(filtered.incompleteDetails()).thenReturn(Optional.of(com.openai.models.responses.Response.IncompleteDetails.builder()
				.reason(com.openai.models.responses.Response.IncompleteDetails.Reason.CONTENT_FILTER).build()));

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, incompleteEvent(filtered));

			assertEquals(FinishReason.CONTENT_FILTER, recorder.response.getNow(null).finishReason());
		}

		@Test
		@DisplayName("the reasoning summary becomes the thinking of the message")
		void reasoningSummaryBecomesThinking()
		{
			assertEquals("thought", completeWithOutput(reasoningItem("thought", null)).aiMessage().thinking());
		}

		// the attribute key is persisted by callers with the chat history: it is part of the contract, not an internal name
		@Test
		@DisplayName("encrypted reasoning is kept as an attribute of the message")
		void encryptedReasoningIsKept()
		{
			assertEquals("enc", completeWithOutput(reasoningItem("t", "enc")).aiMessage().attribute("encrypted_reasoning", String.class));
		}

		@Test
		@DisplayName("without encrypted reasoning the message has no such attribute")
		void noEncryptedReasoning()
		{
			assertNull(completeWithOutput(reasoningItem("t", null)).aiMessage().attribute("encrypted_reasoning", String.class));
		}

		@Test
		@DisplayName("an empty encrypted reasoning is dropped")
		void emptyEncryptedReasoningIsDropped()
		{
			assertNull(completeWithOutput(reasoningItem("t", "")).aiMessage().attribute("encrypted_reasoning", String.class));
		}

		@Test
		@DisplayName("a refusal in the response is reported as ContentFilteredException and no response is completed")
		void refusalIsReported() throws Exception
		{
			ResponseOutputItem refusal = ResponseOutputItem.ofMessage(ResponseOutputMessage.builder()
				.id("msg_2")
				.addContent(ResponseOutputRefusal.builder().refusal("I cannot help with that").build())
				.status(ResponseOutputMessage.Status.COMPLETED)
				.build());
			com.openai.models.responses.Response r = response(ResponseStatus.COMPLETED, null);
			when(r.output()).thenReturn(List.of(refusal));

			RecordingHandler recorder = new RecordingHandler();
			streamEvents(recorder, completed(r));

			assertInstanceOf(ContentFilteredException.class, recorder.error.get(5, TimeUnit.SECONDS));
			assertFalse(recorder.response.isDone());
		}

		@Test
		@DisplayName("token usage of the response is mapped with its input and output details")
		void tokenUsageIsMapped()
		{
			ChatResponse r = complete(response(ResponseStatus.COMPLETED, usage(10, 20, 30, 4, 5)));

			OpenAiOfficialTokenUsage tokenUsage = assertInstanceOf(OpenAiOfficialTokenUsage.class, r.tokenUsage());
			assertEquals(10, tokenUsage.inputTokenCount());
			assertEquals(20, tokenUsage.outputTokenCount());
			assertEquals(30, tokenUsage.totalTokenCount());
			assertEquals(4, tokenUsage.inputTokensDetails().cachedTokens());
			assertEquals(5, tokenUsage.outputTokensDetails().reasoningTokens());
		}

		@Test
		@DisplayName("a response without usage has no token usage")
		void noUsageNoTokenUsage()
		{
			assertNull(complete(response(ResponseStatus.COMPLETED, null)).tokenUsage());
		}

		// ---- the request that is sent to the client

		/** Runs doChat with the given parameters and messages and returns the request that reached the client. */
		private ResponseCreateParams build(OpenAiOfficialResponsesChatRequestParameters parameters, ChatMessage... messages)
		{
			when(responses.createStreaming(any(ResponseCreateParams.class))).thenReturn(stream);
			when(stream.stream()).thenAnswer(i -> Stream.empty());
			model.doChat(request(parameters, messages), new RecordingHandler());
			var captor = org.mockito.ArgumentCaptor.forClass(ResponseCreateParams.class);
			verify(responses, org.mockito.Mockito.atLeastOnce()).createStreaming(captor.capture());
			return captor.getValue();
		}

		/** Runs doChat with parameters or messages that cannot be turned into a request and returns the error the handler got. */
		private Throwable requestError(OpenAiOfficialResponsesChatRequestParameters parameters, ChatMessage... messages)
		{
			RecordingHandler recorder = new RecordingHandler();
			model.doChat(request(parameters, messages), recorder);
			return recorder.error.getNow(null);
		}

		@Nested
		@DisplayName("request sent to the client")
		class RequestParamsTests
		{
			@Test
			@DisplayName("maps model, store and sampling options")
			void basicOptions()
			{
				ResponseCreateParams p = build(paramsBuilder().store(true).temperature(0.2).topP(0.8).maxOutputTokens(500).maxToolCalls(3)
					.parallelToolCalls(false).previousResponseId("resp_0").topLogprobs(2).truncation("auto").serviceTier("priority")
					.safetyIdentifier("user-1").promptCacheKey("key").build(), UserMessage.from("hi"));

				assertEquals("gpt-5", p.model().orElseThrow().asChat().asString());
				assertEquals(Optional.of(true), p.store());
				assertEquals(Optional.of(0.2), p.temperature());
				assertEquals(Optional.of(0.8), p.topP());
				assertEquals(Optional.of(500L), p.maxOutputTokens());
				assertEquals(Optional.of(3L), p.maxToolCalls());
				assertEquals(Optional.of(false), p.parallelToolCalls());
				assertEquals(Optional.of("resp_0"), p.previousResponseId());
				assertEquals(Optional.of(2L), p.topLogprobs());
				assertTrue(p.truncation().isPresent());
				assertTrue(p.serviceTier().isPresent());
				assertEquals(Optional.of("user-1"), p.safetyIdentifier());
				assertEquals(Optional.of("key"), p.promptCacheKey());
			}

			@Test
			@DisplayName("optional fields stay unset when not configured")
			void optionalFieldsUnset()
			{
				ResponseCreateParams p = build(params(), UserMessage.from("hi"));
				assertTrue(p.temperature().isEmpty());
				assertTrue(p.topP().isEmpty());
				assertTrue(p.maxOutputTokens().isEmpty());
				assertTrue(p.reasoning().isEmpty());
				assertTrue(p.text().isEmpty());
				assertTrue(p.tools().isEmpty() || p.tools().get().isEmpty());
			}

			@Test
			@DisplayName("include, reasoning, stream options and prompt cache retention")
			void includeReasoningAndStreamOptions()
			{
				ResponseCreateParams p = build(paramsBuilder().include(List.of("reasoning.encrypted_content")).reasoningEffort(ReasoningEffort.LOW)
					.streamIncludeObfuscation(false).promptCacheRetention("24h").build(), UserMessage.from("hi"));

				assertEquals(1, p.include().orElseThrow().size());
				assertEquals("reasoning.encrypted_content", p.include().get().get(0).asString());
				assertEquals(ReasoningEffort.LOW, p.reasoning().orElseThrow().effort().orElseThrow());
				assertEquals(Optional.of(false), p.streamOptions().orElseThrow().includeObfuscation());
				assertNotNull(p._additionalBodyProperties().get("prompt_cache_retention"));
			}

			@Test
			@DisplayName("empty include list is ignored")
			void emptyIncludeIgnored()
			{
				ResponseCreateParams p = build(paramsBuilder().include(List.of()).build(), UserMessage.from("hi"));
				assertTrue(p.include().isEmpty());
			}

			@Test
			@DisplayName("text verbosity creates a text config")
			void textVerbosity()
			{
				ResponseCreateParams p = build(paramsBuilder().textVerbosity("low").build(), UserMessage.from("hi"));
				assertTrue(p.text().orElseThrow().verbosity().isPresent());
			}

			@Test
			@DisplayName("system, user and assistant messages become easy input messages")
			void textMessages()
			{
				ResponseCreateParams p = build(params(), SystemMessage.from("be nice"), UserMessage.from("hi"), AiMessage.from("hello"));
				List<ResponseInputItem> items = inputItems(p);
				assertEquals(3, items.size());
				assertEquals("be nice", items.get(0).asEasyInputMessage().content().asTextInput());
				assertEquals(com.openai.models.responses.EasyInputMessage.Role.SYSTEM, items.get(0).asEasyInputMessage().role());
				assertEquals(com.openai.models.responses.EasyInputMessage.Role.USER, items.get(1).asEasyInputMessage().role());
				assertEquals("hello", items.get(2).asEasyInputMessage().content().asTextInput());
				assertEquals(com.openai.models.responses.EasyInputMessage.Role.ASSISTANT, items.get(2).asEasyInputMessage().role());
			}

			@Test
			@DisplayName("assistant message with tool calls becomes function call items")
			void assistantToolCalls()
			{
				AiMessage ai = AiMessage.from(ToolExecutionRequest.builder().id("call_1").name("lookup").arguments("{}").build());
				List<ResponseInputItem> items = inputItems(build(params(), ai));
				assertEquals(1, items.size());
				assertEquals("call_1", items.get(0).asFunctionCall().callId());
				assertEquals("lookup", items.get(0).asFunctionCall().name());
			}

			@Test
			@DisplayName("assistant message with encrypted reasoning is preceded by a reasoning item")
			void assistantWithEncryptedReasoning()
			{
				AiMessage ai = AiMessage.builder().text("answer").thinking("why")
					.attributes(Map.of("encrypted_reasoning", "enc")).build();
				List<ResponseInputItem> items = inputItems(build(params(), ai));
				assertEquals(2, items.size());
				assertTrue(items.get(0).isReasoning());
				assertEquals("enc", items.get(0).asReasoning().encryptedContent().orElseThrow());
				assertEquals("answer", items.get(1).asEasyInputMessage().content().asTextInput());
			}

			@Test
			@DisplayName("empty assistant message is sent as an empty text message")
			void emptyAssistantMessage()
			{
				List<ResponseInputItem> items = inputItems(build(params(), AiMessage.builder().build()));
				assertEquals(1, items.size());
				assertEquals("", items.get(0).asEasyInputMessage().content().asTextInput());
			}

			@Test
			@DisplayName("tool result with text becomes a function call output")
			void toolResultText()
			{
				ToolExecutionResultMessage m = ToolExecutionResultMessage.from("call_1", "lookup", "42");
				List<ResponseInputItem> items = inputItems(build(params(), m));
				assertEquals("call_1", items.get(0).asFunctionCallOutput().callId().orElse(null));
				assertEquals("42", items.get(0).asFunctionCallOutput().output().asString());
			}

			@Test
			@DisplayName("tool result with text and image becomes an output item list")
			void toolResultMultiContent()
			{
				ToolExecutionResultMessage m = ToolExecutionResultMessage.builder().id("call_1").toolName("lookup")
					.contents(TextContent.from("caption"), ImageContent.from("https://example.com/a.png")).build();
				List<ResponseInputItem> items = inputItems(build(params(), m));
				assertEquals(2, items.get(0).asFunctionCallOutput().output().asResponseFunctionCallOutputItemList().size());
			}

			@Test
			@DisplayName("tool result with a pdf is rejected")
			void toolResultUnsupportedContent()
			{
				ToolExecutionResultMessage m = ToolExecutionResultMessage.builder().id("call_1").toolName("lookup")
					.contents(TextContent.from("caption"), PdfFileContent.from(URI.create("https://example.com/a.pdf"))).build();
				assertInstanceOf(UnsupportedFeatureException.class, requestError(params(), m));
			}

			@Test
			@DisplayName("user image by url and by base64")
			void userImages()
			{
				ResponseCreateParams byUrl = build(params(), UserMessage.from(ImageContent.from("https://example.com/a.png")));
				assertEquals("https://example.com/a.png", userContents(byUrl).get(0).asInputImage().imageUrl().orElseThrow());

				Image base64 = Image.builder().base64Data("QUJD").mimeType("image/png").build();
				ResponseCreateParams byData = build(params(), UserMessage.from(ImageContent.from(base64)));
				assertEquals("data:image/png;base64,QUJD", userContents(byData).get(0).asInputImage().imageUrl().orElseThrow());
			}

			@Test
			@DisplayName("user image without mime type defaults to image/jpeg")
			void userImageDefaultMime()
			{
				Image base64 = Image.builder().base64Data("QUJD").build();
				ResponseCreateParams p = build(params(), UserMessage.from(ImageContent.from(base64)));
				assertEquals("data:image/jpeg;base64,QUJD", userContents(p).get(0).asInputImage().imageUrl().orElseThrow());
			}

			@ParameterizedTest
			@CsvSource({ "LOW", "HIGH", "AUTO" })
			@DisplayName("image detail levels are mapped")
			void imageDetail(String level)
			{
				ResponseCreateParams p = build(params(),
					UserMessage.from(ImageContent.from("https://example.com/a.png", ImageContent.DetailLevel.valueOf(level))));
				assertEquals(level, userContents(p).get(0).asInputImage().detail().asString().toUpperCase());
			}

			@Test
			@DisplayName("PDF with an openai-file:// marker is sent as file_id (the vendored patch)")
			void pdfFileId()
			{
				ResponseCreateParams p = build(params(), UserMessage.from(PdfFileContent.from(URI.create("openai-file://file-abc123"))));
				var file = userContents(p).get(0).asInputFile();
				assertEquals(Optional.of("file-abc123"), file.fileId());
				assertTrue(file.fileUrl().isEmpty());
				assertTrue(file.fileData().isEmpty());
			}

			@Test
			@DisplayName("PDF with a normal url is sent as file_url")
			void pdfUrl()
			{
				ResponseCreateParams p = build(params(), UserMessage.from(PdfFileContent.from(URI.create("https://example.com/a.pdf"))));
				var file = userContents(p).get(0).asInputFile();
				assertEquals(Optional.of("https://example.com/a.pdf"), file.fileUrl());
				assertTrue(file.fileId().isEmpty());
			}

			@Test
			@DisplayName("PDF with base64 data is inlined as file_data")
			void pdfBase64()
			{
				PdfFile pdf = PdfFile.builder().base64Data("QUJD").mimeType("application/pdf").build();
				ResponseCreateParams p = build(params(), UserMessage.from(PdfFileContent.from(pdf)));
				var file = userContents(p).get(0).asInputFile();
				assertEquals(Optional.of("data:application/pdf;base64,QUJD"), file.fileData());
				assertEquals(Optional.of("document.pdf"), file.filename());
				assertTrue(file.fileId().isEmpty());
			}

			@Test
			@DisplayName("tool specifications become function tools; tool choice only with tools")
			void tools()
			{
				ToolSpecification spec = ToolSpecification.builder().name("lookup").description("Look something up")
					.parameters(JsonObjectSchema.builder().addStringProperty("q").required("q").build()).build();

				ResponseCreateParams withTools = build(paramsBuilder().toolSpecifications(List.of(spec))
					.toolChoice(dev.langchain4j.model.chat.request.ToolChoice.REQUIRED).build(), UserMessage.from("hi"));
				assertEquals(1, withTools.tools().orElseThrow().size());
				var fn = withTools.tools().get().get(0).asFunction();
				assertEquals("lookup", fn.name());
				assertEquals(Optional.of(false), fn.strict());
				assertTrue(withTools.toolChoice().isPresent());

				ResponseCreateParams noTools = build(paramsBuilder().toolChoice(dev.langchain4j.model.chat.request.ToolChoice.REQUIRED).build(),
					UserMessage.from("hi"));
				assertTrue(noTools.toolChoice().isEmpty());
			}

			@Test
			@DisplayName("strict tools are marked strict, also without parameters")
			void strictTools()
			{
				ToolSpecification noParams = ToolSpecification.builder().name("ping").description("ping").build();
				ResponseCreateParams p = build(paramsBuilder().toolSpecifications(List.of(noParams)).strictTools(true).build(), UserMessage.from("hi"));
				var fn = p.tools().orElseThrow().get(0).asFunction();
				assertEquals(Optional.of(true), fn.strict());
				assertTrue(fn.parameters().isPresent());
			}

			@Test
			@DisplayName("JSON response format without schema is a json_object config")
			void jsonObjectFormat()
			{
				ResponseCreateParams p = build(paramsBuilder().responseFormat(ResponseFormat.JSON).build(), UserMessage.from("hi"));
				assertTrue(p.text().orElseThrow().format().orElseThrow().isJsonObject());
			}

			@Test
			@DisplayName("JSON response format with schema is a json_schema config")
			void jsonSchemaFormat()
			{
				JsonSchema schema = JsonSchema.builder().name("Person")
					.rootElement(JsonObjectSchema.builder().addStringProperty("name").required("name").build()).build();
				ResponseFormat format = ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(schema).build();
				ResponseCreateParams p = build(paramsBuilder().responseFormat(format).strictJsonSchema(true).build(), UserMessage.from("hi"));
				var config = p.text().orElseThrow().format().orElseThrow().asJsonSchema();
				assertEquals("Person", config.name());
				assertEquals(Optional.of(true), config.strict());
			}

			@Test
			@DisplayName("JSON schema with a non-object root is rejected")
			void jsonSchemaBadRoot()
			{
				JsonSchema schema = JsonSchema.builder().name("Bad").rootElement(JsonStringSchema.builder().build()).build();
				ResponseFormat format = ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(schema).build();
				assertInstanceOf(IllegalArgumentException.class, requestError(paramsBuilder().responseFormat(format).build(), UserMessage.from("hi")));
			}

			@Test
			@DisplayName("TEXT response format adds no text config")
			void textFormat()
			{
				ResponseCreateParams p = build(paramsBuilder().responseFormat(ResponseFormat.TEXT).build(), UserMessage.from("hi"));
				assertTrue(p.text().isEmpty());
			}
		}
	}
}
