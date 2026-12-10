package com.example.returnpath.rag.document;

import com.example.returnpath.rag.service.RagBadRequestException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extracts and cleans text from PDF, DOCX, and TXT files while preserving page numbers for PDFs.
 */
@Component
public class DocumentTextExtractor {

    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("pdf", "docx", "txt");

    public boolean isSupportedFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return false;
        }
        String ext = getExtension(filename);
        return SUPPORTED_EXTENSIONS.contains(ext);
    }

    public String extractText(Path filePath) throws IOException {
        ExtractedDocument doc = extract(filePath);
        StringBuilder combined = new StringBuilder();
        for (ExtractedPage page : doc.pages()) {
            if (!combined.isEmpty()) {
                combined.append("\n\n");
            }
            combined.append(page.text());
        }
        return combined.toString();
    }

    public ExtractedDocument extract(Path filePath) throws IOException {
        if (filePath == null || !Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new RagBadRequestException("Document file does not exist.");
        }
        String filename = filePath.getFileName().toString();
        byte[] bytes = Files.readAllBytes(filePath);
        return extract(filename, bytes);
    }

    public ExtractedDocument extract(String filename, byte[] bytes) throws IOException {
        if (filename == null || filename.isBlank()) {
            throw new RagBadRequestException("Filename is required.");
        }
        if (bytes == null || bytes.length == 0) {
            throw new RagBadRequestException("Uploaded document is empty: " + filename);
        }

        String extension = getExtension(filename);
        if (!SUPPORTED_EXTENSIONS.contains(extension)) {
            throw new RagBadRequestException(
                    "Unsupported file type '" + extension + "'. Only PDF, DOCX, and TXT files are supported."
            );
        }

        return switch (extension) {
            case "pdf" -> extractPdf(filename, bytes);
            case "docx" -> extractDocx(filename, bytes);
            case "txt" -> extractTxt(filename, bytes);
            default -> throw new RagBadRequestException("Unsupported file type: " + extension);
        };
    }

    private ExtractedDocument extractPdf(String filename, byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            int totalPages = document.getNumberOfPages();
            if (totalPages == 0) {
                throw new RagBadRequestException("PDF document contains no pages: " + filename);
            }

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);

            List<ExtractedPage> pages = new ArrayList<>();
            for (int pageNum = 1; pageNum <= totalPages; pageNum++) {
                stripper.setStartPage(pageNum);
                stripper.setEndPage(pageNum);
                String cleaned = TextCleaner.clean(stripper.getText(document));
                if (!cleaned.isBlank()) {
                    pages.add(new ExtractedPage(pageNum, cleaned));
                }
            }

            if (pages.isEmpty()) {
                throw new RagBadRequestException(
                        "PDF document contains no extractable text (it may be empty or scanned images): " + filename
                );
            }

            return new ExtractedDocument(filename, "PDF", totalPages, pages);
        } catch (RagBadRequestException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new RagBadRequestException("Unable to read PDF file '" + filename + "': " + ex.getMessage());
        }
    }

    private ExtractedDocument extractDocx(String filename, byte[] bytes) throws IOException {
        try (InputStream input = new ByteArrayInputStream(bytes);
             XWPFDocument document = new XWPFDocument(input);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {

            String cleaned = TextCleaner.clean(extractor.getText());
            if (cleaned.isBlank()) {
                throw new RagBadRequestException("DOCX document contains no extractable text: " + filename);
            }
            return new ExtractedDocument(filename, "DOCX", null, List.of(new ExtractedPage(null, cleaned)));
        } catch (RagBadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RagBadRequestException("Unable to read DOCX file '" + filename + "': " + ex.getMessage());
        }
    }

    private ExtractedDocument extractTxt(String filename, byte[] bytes) {
        String raw = new String(bytes, StandardCharsets.UTF_8);
        String cleaned = TextCleaner.clean(raw);
        if (cleaned.isBlank()) {
            throw new RagBadRequestException("Text document is empty: " + filename);
        }
        return new ExtractedDocument(filename, "TXT", null, List.of(new ExtractedPage(null, cleaned)));
    }

    private String getExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT).trim();
    }
}
