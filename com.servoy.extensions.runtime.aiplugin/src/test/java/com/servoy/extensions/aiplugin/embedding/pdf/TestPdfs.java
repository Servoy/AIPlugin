package com.servoy.extensions.aiplugin.embedding.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Builds small PDFs for tests, so no binary fixtures are needed. */
public final class TestPdfs
{
	private TestPdfs()
	{
	}

	/** A one page PDF with the given text and optional title (null for none). */
	public static byte[] withText(String text, String title)
	{
		try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream())
		{
			PDPage page = new PDPage();
			document.addPage(page);
			try (PDPageContentStream content = new PDPageContentStream(document, page))
			{
				content.beginText();
				content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
				content.newLineAtOffset(50, 700);
				content.showText(text);
				content.endText();
			}
			if (title != null)
			{
				document.getDocumentInformation().setTitle(title);
			}
			document.save(out);
			return out.toByteArray();
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/** A PDF with one page that has no text at all. */
	public static byte[] blank()
	{
		try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream())
		{
			document.addPage(new PDPage());
			document.save(out);
			return out.toByteArray();
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}
}
