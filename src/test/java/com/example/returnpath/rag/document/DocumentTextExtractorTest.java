package com.example.returnpath.rag.document;

import com.example.returnpath.rag.service.RagBadRequestException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class DocumentTextExtractorTest {

    private final DocumentTextExtractor extractor = new DocumentTextExtractor();

    @Test
    void extractsPdfWithPageNumbersAndCleansWhitespace() throws IOException {
        byte[] pdfBytes = createSamplePdf(
                "ReturnPath   Policy   Page   One\nCustomers have 30 days to return items.",
                "Page Two Inspection Rules\nDamaged electronics undergo Level-2 testing."
        );

        ExtractedDocument doc = extractor.extract("policy.pdf", pdfBytes);

        assertEquals("PDF", doc.fileType());
        assertEquals(2, doc.pageCount());
        assertEquals(2, doc.pages().size());
        assertEquals(1, doc.pages().get(0).pageNumber());
        assertTrue(doc.pages().get(0).text().contains("ReturnPath Policy Page One"));
        assertEquals(2, doc.pages().get(1).pageNumber());
        assertTrue(doc.pages().get(1).text().contains("Damaged electronics undergo Level-2 testing."));
    }

    @Test
    void extractsDocxText() throws IOException {
        byte[] docxBytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("ReturnPath DOCX Return Guidelines");
            doc.createParagraph().createRun().setText("Items must include original packaging.");
            doc.write(out);
            docxBytes = out.toByteArray();
        }

        ExtractedDocument extracted = extractor.extract("guidelines.docx", docxBytes);

        assertEquals("DOCX", extracted.fileType());
        assertNull(extracted.pageCount());
        assertEquals(1, extracted.pages().size());
        assertTrue(extracted.pages().get(0).text().contains("ReturnPath DOCX Return Guidelines"));
        assertTrue(extracted.pages().get(0).text().contains("original packaging"));
    }

    @Test
    void extractsTxtAndCleansExtraWhitespace() throws IOException {
        byte[] txtBytes = "\uFEFFReturnPath\t\tTXT\r\n\r\n\r\nPickup occurs within 48 hours.   "
                .getBytes(StandardCharsets.UTF_8);

        ExtractedDocument extracted = extractor.extract("notes.txt", txtBytes);

        assertEquals("TXT", extracted.fileType());
        assertEquals(1, extracted.pages().size());
        assertEquals("ReturnPath TXT\n\nPickup occurs within 48 hours.", extracted.pages().get(0).text());
    }

    @Test
    void rejectsUnsupportedFileTypes() {
        byte[] data = "hello".getBytes(StandardCharsets.UTF_8);

        RagBadRequestException ex = assertThrows(
                RagBadRequestException.class,
                () -> extractor.extract("archive.zip", data)
        );
        assertTrue(ex.getMessage().contains("Only PDF, DOCX, and TXT"));
    }

    @Test
    void rejectsEmptyDocuments() {
        assertThrows(
                RagBadRequestException.class,
                () -> extractor.extract("empty.txt", new byte[0])
        );
        assertThrows(
                RagBadRequestException.class,
                () -> extractor.extract("blank.txt", "   \n\t  ".getBytes(StandardCharsets.UTF_8))
        );
    }

    private byte[] createSamplePdf(String page1Text, String page2Text) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            addPage(doc, font, page1Text);
            addPage(doc, font, page2Text);
            doc.save(out);
            return out.toByteArray();
        }
    }

    private void addPage(PDDocument doc, PDType1Font font, String text) throws IOException {
        PDPage page = new PDPage();
        doc.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
            cs.beginText();
            cs.setFont(font, 12);
            cs.newLineAtOffset(50, 700);
            for (String line : text.split("\n")) {
                cs.showText(line);
                cs.newLineAtOffset(0, -18);
            }
            cs.endText();
        }
    }
}
