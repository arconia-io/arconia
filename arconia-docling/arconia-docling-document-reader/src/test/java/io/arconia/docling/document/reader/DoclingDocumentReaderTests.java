package io.arconia.docling.document.reader;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;

import ai.docling.serve.api.DoclingServeApi;
import ai.docling.serve.api.chunk.request.HierarchicalChunkDocumentRequest;
import ai.docling.serve.api.chunk.request.options.HierarchicalChunkerOptions;
import ai.docling.serve.api.chunk.request.options.HybridChunkerOptions;
import ai.docling.serve.api.chunk.response.Chunk;
import ai.docling.serve.api.chunk.response.ChunkDocumentResponse;
import ai.docling.serve.api.chunk.response.ExportDocumentResponse;
import ai.docling.serve.api.convert.request.options.ConvertDocumentOptions;
import ai.docling.serve.api.convert.response.ErrorItem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.Resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link DoclingDocumentReader}.
 */
class DoclingDocumentReaderTests {

    private final DoclingServeApi doclingServeApi = mock(DoclingServeApi.class);
    private final DoclingDocumentParser documentParser = mock(DoclingDocumentParser.class);

    @Test
    void builderWhenDoclingServeApiIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("doclingServeApi cannot be null");
    }

    @Test
    void builderWhenConvertOptionsIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .convertOptions(null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("convertOptions cannot be null");
    }

    @Test
    void builderWhenDocumentParserIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .documentParser(null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("documentParser cannot be null");
    }

    @Test
    void builderWhenChunkerOptionsIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .chunkerOptions(null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("chunkerOptions cannot be null");
    }

    @Test
    void builderWhenMetadataIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .metadata(null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("metadata cannot be null");
    }

    @Test
    void builderWhenFilesIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files((List<Resource>) null)
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("files cannot be null");
    }

    @Test
    void builderWhenFilesContainsNullThenThrow() {
        List<Resource> files = new ArrayList<>();
        files.add(null);
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(files)
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("files cannot contain null elements");
    }

    @Test
    void builderWhenUrlsIsNullThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .urls((List<URI>) null)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("urls cannot be null");
    }

    @Test
    void builderWhenUrlsContainsNullThenThrow() {
        List<URI> urls = new ArrayList<>();
        urls.add(null);
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .urls(urls)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("urls cannot contain null elements");
    }

    @Test
    void builderWhenMetadataHasNullKeyThenThrow() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(null, "value");
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .metadata(metadata)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("metadata cannot contain null keys");
    }

    @Test
    void builderWhenMetadataHasNullValueThenThrow() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("key", null);
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .metadata(metadata)
                .files(createMockResource())
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("metadata cannot contain null values");
    }

    @Test
    void builderWhenNoFilesAndNoUrlsThenThrow() {
        assertThatThrownBy(() -> DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one file or url must be provided");
    }

    @Test
    void builderWithValidFile() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithValidUrl() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .urls("https://example.com/file.pdf")
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithValidFileAndUrl() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .urls("https://example.com/file.pdf")
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithMultipleFiles() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource(), createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithMultipleUrls() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .urls("https://example.com/file1.pdf", "https://example.com/file2.pdf")
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithCustomMetadata() {
        Map<String, Object> metadata = Map.of("source", "test", "version", "1.0");
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .metadata(metadata)
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithCustomConvertOptions() {
        ConvertDocumentOptions options = ConvertDocumentOptions.builder().build();
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .convertOptions(options)
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithHierarchicalChunkerOptions() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .chunkerOptions(HierarchicalChunkerOptions.builder().build())
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithHybridChunkerOptions() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .chunkerOptions(HybridChunkerOptions.builder().build())
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void builderWithCustomDocumentParser() {
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .documentParser(documentParser)
                .files(createMockResource())
                .build();

        assertThat(reader).isNotNull();
    }

    @Test
    void whenHierarchicalChunkerThenHierarchicalChunkerMethod() {
        Chunk chunk = createMockChunk();
        List<Chunk> chunks = List.of(chunk);
        ChunkDocumentResponse response = mock(ChunkDocumentResponse.class);
        when(response.getChunks()).thenReturn(chunks);
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(response));

        List<Document> mockDocuments = List.of(createMockDocument());
        when(documentParser.parse(chunks, Map.of())).thenReturn(mockDocuments);

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .chunkerOptions(HierarchicalChunkerOptions.builder().build())
                .documentParser(documentParser)
                .files(createMockResource())
                .build();

        List<Document> documents = reader.get();

        assertThat(documents).isEqualTo(mockDocuments);
    }

    @Test
    void whenHybridChunkerThenHybridChunkerMethod() {
        Chunk chunk = createMockChunk();
        List<Chunk> chunks = List.of(chunk);
        ChunkDocumentResponse response = mock(ChunkDocumentResponse.class);
        when(response.getChunks()).thenReturn(chunks);
        when(doclingServeApi.chunkSourceWithHybridChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(response));

        List<Document> mockDocuments = List.of(createMockDocument());
        when(documentParser.parse(chunks, Map.of())).thenReturn(mockDocuments);

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .chunkerOptions(HybridChunkerOptions.builder().build())
                .documentParser(documentParser)
                .files(createMockResource())
                .build();

        List<Document> documents = reader.get();

        assertThat(documents).isEqualTo(mockDocuments);
    }

    @Test
    void whenNoChunkerOptionsThenHierarchicalChunker() {
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(ChunkDocumentResponse.builder().build()));

        DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build()
                .get();

        verify(doclingServeApi).chunkSourceWithHierarchicalChunkerAsync(any());
        verify(doclingServeApi, never()).chunkSourceWithHybridChunkerAsync(any());
    }

    @Test
    void builderCopiesTheListsItIsGiven() {
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(ChunkDocumentResponse.builder().build()));
        List<URI> urls = new ArrayList<>(List.of(URI.create("https://example.com/file1.pdf")));

        DoclingDocumentReader.Builder builder = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(List.of(createMockResource()))
                .files(createMockResource())
                .urls(urls);
        DoclingDocumentReader reader = builder.build();
        urls.add(URI.create("https://example.com/file2.pdf"));
        builder.urls("https://example.com/file3.pdf");

        reader.get();

        ArgumentCaptor<HierarchicalChunkDocumentRequest> request = ArgumentCaptor.forClass(HierarchicalChunkDocumentRequest.class);
        verify(doclingServeApi).chunkSourceWithHierarchicalChunkerAsync(request.capture());
        assertThat(request.getValue().getSources()).hasSize(3);
        assertThat(request.getValue().isIncludeConvertedDoc()).isFalse();
    }

    @Test
    void whenConversionFailsThenThrow() {
        ChunkDocumentResponse response = ChunkDocumentResponse.builder()
                .document(ai.docling.serve.api.chunk.response.Document.builder()
                        .content(ExportDocumentResponse.builder().filename("broken.pdf").build())
                        .status("failure")
                        .error(ErrorItem.builder().errorMessage("could not load document").build())
                        .build())
                .document(ai.docling.serve.api.chunk.response.Document.builder()
                        .content(ExportDocumentResponse.builder().filename("test.pdf").build())
                        .status("success")
                        .build())
                .build();
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(response));

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build();

        assertThatThrownBy(reader::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("broken.pdf (failure): could not load document")
                .hasMessageNotContaining("test.pdf");
    }

    @Test
    void whenSourceIsSkippedThenThrow() {
        ChunkDocumentResponse response = ChunkDocumentResponse.builder()
                .document(ai.docling.serve.api.chunk.response.Document.builder()
                        .content(ExportDocumentResponse.builder().filename("data.bin").build())
                        .status("skipped")
                        .error(ErrorItem.builder().errorMessage("File format not allowed: data.bin").build())
                        .build())
                .build();
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(response));

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build();

        assertThatThrownBy(reader::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("data.bin (skipped): File format not allowed: data.bin");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void whenConversionPartiallySucceedsThenReturnDocumentsAndWarn(CapturedOutput output) {
        Chunk chunk = createMockChunk();
        Document document = createMockDocument();
        ChunkDocumentResponse response = ChunkDocumentResponse.builder()
                .chunk(chunk)
                .document(ai.docling.serve.api.chunk.response.Document.builder()
                        .content(ExportDocumentResponse.builder().filename("test.pdf").build())
                        .status("partial_success")
                        .error(ErrorItem.builder().errorMessage("page 3 could not be parsed").build())
                        .build())
                .build();
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.completedFuture(response));
        when(documentParser.parse(List.of(chunk), Map.of())).thenReturn(List.of(document));

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .documentParser(documentParser)
                .files(createMockResource())
                .build();

        assertThat(reader.get()).containsExactly(document);
        assertThat(output).contains("Docling Serve converted the source test.pdf only partially: page 3 could not be parsed");
    }

    @Test
    void whenTaskFailsThenThrowItsException() {
        IllegalStateException failure = new IllegalStateException("Docling Serve task task-1 failed");
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.failedFuture(failure));

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build();

        assertThatThrownBy(reader::get).isSameAs(failure);
    }

    @Test
    void whenTaskTimesOutThenThrow() {
        TimeoutException timeout = new TimeoutException("Docling Serve task task-1 did not complete within PT5M");
        when(doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(any())).thenReturn(CompletableFuture.failedFuture(timeout));

        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .doclingServeApi(doclingServeApi)
                .files(createMockResource())
                .build();

        assertThatThrownBy(reader::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Docling Serve task task-1 did not complete within PT5M")
                .hasCause(timeout);
    }

    private Resource createMockResource() {
        Resource resource = mock(Resource.class);
        try {
            when(resource.getFilename()).thenReturn("test.pdf");
            when(resource.getContentAsByteArray()).thenReturn(new byte[] { 1, 2, 3, 4, 5 });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return resource;
    }

    private Chunk createMockChunk() {
        Chunk chunk = mock(Chunk.class);
        when(chunk.getText()).thenReturn("Test content");
        when(chunk.getFilename()).thenReturn("test.pdf");
        return chunk;
    }

    private Document createMockDocument() {
        Document document = mock(Document.class);
        when(document.getId()).thenReturn("doc-id");
        when(document.getText()).thenReturn("Test content");
        return document;
    }

}
