package com.servoy.extensions.aiplugin.chat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.plugins.IClientPluginAccess;

import dev.langchain4j.data.message.AudioContent;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.PdfFileContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.message.VideoContent;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.TokenStream;

@DisplayName("ChatClient")
class ChatClientTest
{
	private static final byte[] BYTES = new byte[] { 1, 2, 3, 4 };

	private final IClientPluginAccess access = mock(IClientPluginAccess.class);
	private final Assistant assistant = mock(Assistant.class);
	private ChatClient client;

	@BeforeEach
	void setUp()
	{
		client = new ChatClient(assistant, access, null);
	}

	private static <T extends Content> T first(UserMessage msg, Class<T> type)
	{
		return msg.contents().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
	}

	@Nested
	@DisplayName("getUserMessage()")
	class UserMessages
	{
		@Test
		@DisplayName("without files the message is the plain text")
		void plainText()
		{
			UserMessage msg = client.getUserMessage("hello");
			assertEquals("hello", msg.singleText());
		}

		@Test
		@DisplayName("files come before the prompt text")
		void filesBeforeText()
		{
			client.addBytes(BYTES, "image/png");
			List<Content> contents = client.getUserMessage("what is this?").contents();
			assertEquals(2, contents.size());
			assertInstanceOf(ImageContent.class, contents.get(0));
			assertEquals("what is this?", ((TextContent)contents.get(1)).text());
		}

		@Test
		@DisplayName("content types are mapped to the matching langchain4j content")
		void contentTypes()
		{
			client.addBytes(BYTES, "image/png");
			client.addBytes(BYTES, "video/mp4");
			client.addBytes(BYTES, "audio/mpeg");
			client.addBytes(BYTES, "application/pdf");
			UserMessage msg = client.getUserMessage("x");

			assertEquals("image/png", first(msg, ImageContent.class).image().mimeType());
			assertEquals("video/mp4", first(msg, VideoContent.class).video().mimeType());
			assertEquals("audio/mpeg", first(msg, AudioContent.class).audio().mimeType());
			assertEquals("application/pdf", first(msg, PdfFileContent.class).pdfFile().mimeType());
		}

		@Test
		@DisplayName("text files are inlined as text")
		void textFile()
		{
			client.addBytes("some notes".getBytes(StandardCharsets.UTF_8), "text/plain");
			UserMessage msg = client.getUserMessage("summarize");
			assertEquals("some notes", first(msg, TextContent.class).text());
		}

		@Test
		@DisplayName("a file path string is read from disk")
		void filePath(@TempDir Path dir) throws IOException
		{
			Path file = dir.resolve("picture.png");
			Files.write(file, BYTES);
			client.addFile(file.toString(), "image/png");
			assertEquals("image/png", first(client.getUserMessage("x"), ImageContent.class).image().mimeType());
		}

		@Test
		@DisplayName("a text IFile is inlined as text")
		void textIFile() throws IOException
		{
			com.servoy.j2db.plugins.IFile file = mock(com.servoy.j2db.plugins.IFile.class);
			when(file.getContentType()).thenReturn("text/plain");
			when(file.getInputStream()).thenReturn(new java.io.ByteArrayInputStream("from file".getBytes(StandardCharsets.UTF_8)));
			client.addFile(file);
			assertEquals("from file", first(client.getUserMessage("x"), TextContent.class).text());
		}

		@Test
		@DisplayName("an unsupported content type is rejected")
		void unsupportedType()
		{
			client.addBytes(BYTES, "application/zip");
			assertThrows(IllegalArgumentException.class, () -> client.getUserMessage("x"));
		}

		@Test
		@DisplayName("files are kept for later turns and each file is resolved once")
		void filesResolvedOnce()
		{
			client.addBytes(BYTES, "image/png");
			UserMessage first = client.getUserMessage("one");
			client.addBytes(BYTES, "image/jpeg");
			UserMessage second = client.getUserMessage("two");

			assertEquals(2, first.contents().size());
			assertEquals(3, second.contents().size());
			assertSame(first.contents().get(0), second.contents().get(0));
		}

		@Test
		@DisplayName("fluent add methods return the client")
		void fluent()
		{
			assertSame(client, client.addBytes(BYTES));
			assertSame(client, client.addBytes(BYTES, "image/png"));
			assertSame(client, client.addFile("missing.txt", "text/plain"));
		}
	}

	@Nested
	@DisplayName("chatSync()")
	class ChatSync
	{
		private TokenStream stream;
		private final AtomicReference<Consumer<String>> onPartial = new AtomicReference<>();
		private final AtomicReference<Consumer<ChatResponse>> onComplete = new AtomicReference<>();
		private final AtomicReference<Consumer<Throwable>> onError = new AtomicReference<>();

		@SuppressWarnings("unchecked")
		@BeforeEach
		void setUpStream()
		{
			stream = mock(TokenStream.class, RETURNS_SELF);
			when(assistant.chat(any(UserMessage.class))).thenReturn(stream);
			doAnswer(i -> {
				onPartial.set(i.getArgument(0));
				return stream;
			}).when(stream).onPartialResponse(any());
			doAnswer(i -> {
				onComplete.set(i.getArgument(0));
				return stream;
			}).when(stream).onCompleteResponse(any());
			doAnswer(i -> {
				onError.set(i.getArgument(0));
				return stream;
			}).when(stream).onError(any());
		}

		@Test
		@DisplayName("returns the streamed text together with the langchain4j response")
		void returnsResponse()
		{
			ChatResponse complete = ChatResponse.builder().aiMessage(dev.langchain4j.data.message.AiMessage.from("Hello world")).build();
			doAnswer(i -> {
				onPartial.get().accept("Hello ");
				onPartial.get().accept("world");
				onComplete.get().accept(complete);
				return null;
			}).when(stream).start();

			com.servoy.extensions.aiplugin.chat.ChatResponse response = client.chatSync("hi");

			assertEquals("hi", response.getPrompt());
			assertEquals("Hello world", response.getResponse());
		}

		@Test
		@DisplayName("an error from the model is thrown as RuntimeException")
		void errorIsThrown()
		{
			doAnswer(i -> {
				onError.get().accept(new IllegalStateException("model down"));
				return null;
			}).when(stream).start();

			RuntimeException e = assertThrows(RuntimeException.class, () -> client.chatSync("hi"));
			// chatSync wraps the ExecutionException of the future, whose cause is the model error
			assertInstanceOf(IllegalStateException.class, e.getCause().getCause());
		}
	}

	@Nested
	@DisplayName("chat() with callbacks")
	class ChatCallbacks
	{
		@Test
		@DisplayName("starts the stream and tolerates missing callbacks")
		void startsStream()
		{
			TokenStream stream = mock(TokenStream.class, RETURNS_SELF);
			when(assistant.chat(any(UserMessage.class))).thenReturn(stream);

			assertDoesNotThrow(() -> client.chat("hi", null, null, null));

			verify(stream).start();
		}
	}

	@Nested
	@DisplayName("close()")
	class Close
	{
		@Test
		@DisplayName("without closeables it does nothing")
		void noCloseables()
		{
			assertDoesNotThrow(() -> client.close());
		}

		@Test
		@DisplayName("closes every closeable")
		void closesAll() throws Exception
		{
			AutoCloseable a = mock(AutoCloseable.class);
			AutoCloseable b = mock(AutoCloseable.class);
			new ChatClient(assistant, access, List.of(a, b)).close();
			verify(a, times(1)).close();
			verify(b, times(1)).close();
		}

		@Test
		@DisplayName("one failing closeable does not stop the others, and the failure is rethrown")
		void failureDoesNotStopOthers() throws Exception
		{
			AutoCloseable failing = mock(AutoCloseable.class);
			doThrow(new IllegalStateException("cannot close")).when(failing).close();
			AutoCloseable other = mock(AutoCloseable.class);

			ChatClient withFailure = new ChatClient(assistant, access, List.of(failing, other));
			assertThrows(RuntimeException.class, withFailure::close);
			verify(other).close();
		}
	}
}
