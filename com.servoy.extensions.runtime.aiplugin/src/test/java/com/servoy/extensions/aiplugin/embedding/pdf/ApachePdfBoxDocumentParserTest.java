package com.servoy.extensions.aiplugin.embedding.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.plugins.IFile;

import dev.langchain4j.data.document.BlankDocumentException;
import dev.langchain4j.data.document.Document;

@DisplayName("ApachePdfBoxDocumentParser")
class ApachePdfBoxDocumentParserTest
{
	private static final byte[] PDF = TestPdfs.withText("Hello PDF world", "My title");

	private final ApachePdfBoxDocumentParser parser = new ApachePdfBoxDocumentParser(true);

	@Test
	@DisplayName("parses an input stream and bytes")
	void streamAndBytes()
	{
		assertTrue(parser.parse(new ByteArrayInputStream(PDF)).text().contains("Hello PDF world"));
		assertTrue(parser.parse((Object)PDF).text().contains("Hello PDF world"));
		assertTrue(parser.parse((Object)new ByteArrayInputStream(PDF)).text().contains("Hello PDF world"));
	}

	@Test
	@DisplayName("includes the PDF information as metadata")
	void includesMetadata()
	{
		Document document = parser.parse((Object)PDF);
		assertEquals("My title", document.metadata().getString("Title"));
	}

	@Test
	@DisplayName("leaves the metadata out when disabled")
	void withoutMetadata()
	{
		Document document = new ApachePdfBoxDocumentParser(false).parse((Object)PDF);
		assertTrue(document.text().contains("Hello PDF world"));
		assertNull(document.metadata().getString("Title"));
	}

	@Test
	@DisplayName("a file path and a File add the file name as metadata")
	void pathAndFile(@TempDir Path dir) throws IOException
	{
		Path file = dir.resolve("report.pdf");
		Files.write(file, PDF);

		Document byPath = parser.parse((Object)file.toString());
		assertEquals(file.toString(), byPath.metadata().getString("filename"));

		Document byFile = parser.parse((Object)file.toFile());
		assertEquals("report.pdf", byFile.metadata().getString("filename"));
		assertTrue(byFile.text().contains("Hello PDF world"));
	}

	@Test
	@DisplayName("a missing file is reported as RuntimeException")
	void missingFile(@TempDir Path dir)
	{
		assertThrows(RuntimeException.class, () -> parser.parse((Object)dir.resolve("nope.pdf").toString()));
	}

	@Test
	@DisplayName("an IFile adds its file name as metadata, and works without a backing file")
	void iFile() throws IOException
	{
		IFile named = mock(IFile.class);
		when(named.getInputStream()).thenAnswer(i -> new ByteArrayInputStream(PDF));
		when(named.getFile()).thenReturn(new File("invoice.pdf"));
		assertEquals("invoice.pdf", parser.parse((Object)named).metadata().getString("filename"));

		IFile unnamed = mock(IFile.class);
		when(unnamed.getInputStream()).thenAnswer(i -> new ByteArrayInputStream(PDF));
		Document document = parser.parse((Object)unnamed);
		assertNull(document.metadata().getString("filename"));
		assertTrue(document.text().contains("Hello PDF world"));
	}

	@Test
	@DisplayName("an unsupported source type is rejected")
	void unsupportedSource()
	{
		assertThrows(IllegalArgumentException.class, () -> parser.parse((Object)Integer.valueOf(1)));
	}

	@Test
	@DisplayName("a PDF without text is rejected as blank")
	void blankPdf()
	{
		assertThrows(BlankDocumentException.class, () -> parser.parse(new ByteArrayInputStream(TestPdfs.blank())));
	}

	@Test
	@DisplayName("bytes that are not a PDF are reported as RuntimeException")
	void notAPdf()
	{
		assertThrows(RuntimeException.class, () -> parser.parse(new ByteArrayInputStream("not a pdf".getBytes())));
	}
}
