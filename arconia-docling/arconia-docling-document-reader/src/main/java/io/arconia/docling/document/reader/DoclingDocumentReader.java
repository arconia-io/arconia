package io.arconia.docling.document.reader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import ai.docling.serve.api.DoclingServeApi;
import ai.docling.serve.api.chunk.request.HierarchicalChunkDocumentRequest;
import ai.docling.serve.api.chunk.request.HybridChunkDocumentRequest;
import ai.docling.serve.api.chunk.request.options.ChunkerOptions;
import ai.docling.serve.api.chunk.request.options.HierarchicalChunkerOptions;
import ai.docling.serve.api.chunk.request.options.HybridChunkerOptions;
import ai.docling.serve.api.chunk.response.ChunkDocumentResponse;
import ai.docling.serve.api.convert.request.options.ConvertDocumentOptions;
import ai.docling.serve.api.convert.request.source.FileSource;
import ai.docling.serve.api.convert.request.source.HttpSource;
import ai.docling.serve.api.convert.request.source.Source;
import ai.docling.serve.api.convert.response.ErrorItem;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentReader;
import org.springframework.core.io.Resource;
import org.springframework.util.Assert;

/**
 * A {@link DocumentReader} using Docling to read, convert, and chunk documents.
 */
public final class DoclingDocumentReader implements DocumentReader {

    private static final Logger logger = LoggerFactory.getLogger(DoclingDocumentReader.class);

    private static final String SUCCESS_STATUS = "success";
    private static final String PARTIAL_SUCCESS_STATUS = "partial_success";

    private final DoclingServeApi doclingServeApi;
    private final ConvertDocumentOptions convertOptions;
    private final ChunkerOptions chunkerOptions;
    private final DoclingDocumentParser documentParser;
    private final Map<String, Object> metadata;
    private final List<Resource> files;
    private final List<URI> urls;

    private DoclingDocumentReader(DoclingServeApi doclingServeApi, ConvertDocumentOptions convertOptions, ChunkerOptions chunkerOptions, DoclingDocumentParser documentParser, Map<String, Object> metadata, List<Resource> files, List<URI> urls) {
        Assert.notNull(doclingServeApi, "doclingServeApi cannot be null");
        Assert.notNull(convertOptions, "convertOptions cannot be null");
        Assert.notNull(chunkerOptions, "chunkerOptions cannot be null");
        Assert.notNull(documentParser, "documentParser cannot be null");
        Assert.notNull(metadata, "metadata cannot be null");
        Assert.noNullElements(metadata.keySet(), "metadata cannot contain null keys");
        Assert.noNullElements(metadata.values(), "metadata cannot contain null values");
        Assert.notNull(files, "files cannot be null");
        Assert.noNullElements(files, "files cannot contain null elements");
        Assert.notNull(urls, "urls cannot be null");
        Assert.noNullElements(urls, "urls cannot contain null elements");
        Assert.isTrue(!files.isEmpty() || !urls.isEmpty(), "at least one file or url must be provided");

        this.doclingServeApi = doclingServeApi;
        this.convertOptions = convertOptions;
        this.chunkerOptions = chunkerOptions;
        this.documentParser = documentParser;
        this.metadata = Map.copyOf(metadata);
        this.files = List.copyOf(files);
        this.urls = List.copyOf(urls);
    }

    @Override
    public List<Document> get() {
        List<Source> sources = buildSources();

        CompletionStage<ChunkDocumentResponse> task = switch (chunkerOptions) {
            case HierarchicalChunkerOptions hierarchicalChunkerOptions -> doclingServeApi.chunkSourceWithHierarchicalChunkerAsync(
                    HierarchicalChunkDocumentRequest.builder()
                            .sources(sources)
                            .options(convertOptions)
                            .chunkingOptions(hierarchicalChunkerOptions)
                            .build());
            case HybridChunkerOptions hybridChunkerOptions -> doclingServeApi.chunkSourceWithHybridChunkerAsync(
                    HybridChunkDocumentRequest.builder()
                            .sources(sources)
                            .options(convertOptions)
                            .chunkingOptions(hybridChunkerOptions)
                            .build());
        };

        ChunkDocumentResponse response = await(task);
        failOnConversionErrors(response);
        warnOnPartialConversions(response);
        return documentParser.parse(response.getChunks(), metadata);
    }

    /**
     * The sources are processed as a Docling Serve task, so that a batch is bounded by the async timeout of the
     * client rather than by the maximum time Docling Serve waits for a synchronous request.
     */
    private static ChunkDocumentResponse await(CompletionStage<ChunkDocumentResponse> task) {
        try {
            return task.toCompletableFuture().get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Docling Serve to process the sources", ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(cause != null ? cause.getMessage() : ex.getMessage(), cause);
        }
    }

    /**
     * Docling Serve reports a source it could not convert in the response rather than with an error status,
     * so returning the chunks alone would silently drop that source. As in Docling, any status other than
     * a success or a partial success is an error, including a source skipped because its format is not allowed.
     */
    private static void failOnConversionErrors(ChunkDocumentResponse response) {
        String failures = response.getDocuments().stream()
                .filter(document -> !SUCCESS_STATUS.equals(document.getStatus()) && !PARTIAL_SUCCESS_STATUS.equals(document.getStatus()))
                .map(document -> "%s (%s): %s".formatted(document.getContent().getFilename(), document.getStatus(), errorMessages(document.getErrors())))
                .collect(Collectors.joining(System.lineSeparator()));
        if (!failures.isEmpty()) {
            throw new IllegalStateException("Docling Serve failed to convert the following sources:%n%s".formatted(failures));
        }
    }

    /**
     * A source that Docling Serve converted only partially still contributes its chunks, but some of its content,
     * such as a page that could not be parsed, is missing from them.
     */
    private static void warnOnPartialConversions(ChunkDocumentResponse response) {
        response.getDocuments().stream()
                .filter(document -> PARTIAL_SUCCESS_STATUS.equals(document.getStatus()))
                .forEach(document -> logger.warn("Docling Serve converted the source {} only partially: {}",
                        document.getContent().getFilename(), errorMessages(document.getErrors())));
    }

    private static String errorMessages(List<ErrorItem> errors) {
        return errors.stream()
                .map(ErrorItem::getErrorMessage)
                .collect(Collectors.joining("; "));
    }

    private List<Source> buildSources() {
        List<Source> sources = new ArrayList<>();

        for (Resource file : files) {
            String base64File;
            try {
                base64File = Base64.getEncoder().encodeToString(file.getContentAsByteArray());
            } catch (IOException e) {
                throw new UncheckedIOException("Error reading file: " + file.getFilename(), e);
            }
            sources.add(FileSource.builder()
                    .filename(file.getFilename() != null ? file.getFilename() : "file")
                    .base64String(base64File)
                    .build());
        }

        for (URI url : urls) {
            sources.add(HttpSource.builder().url(url).build());
        }

        return sources;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        @Nullable
        private DoclingServeApi doclingServeApi;
        private ConvertDocumentOptions convertOptions = ConvertDocumentOptions.builder().build();
        private ChunkerOptions chunkerOptions = HierarchicalChunkerOptions.builder().build();
        private DoclingDocumentParser documentParser = new DefaultDoclingDocumentParser();
        private Map<String, Object> metadata = new HashMap<>();
        private List<Resource> files = new ArrayList<>();
        private List<URI> urls = new ArrayList<>();

        private Builder() {}

        public Builder doclingServeApi(DoclingServeApi doclingServeApi) {
            this.doclingServeApi = doclingServeApi;
            return this;
        }

        public Builder convertOptions(ConvertDocumentOptions convertDocumentOptions) {
            this.convertOptions = convertDocumentOptions;
            return this;
        }

        public Builder chunkerOptions(ChunkerOptions chunkerOptions) {
            this.chunkerOptions = chunkerOptions;
            return this;
        }

        public Builder documentParser(DoclingDocumentParser documentParser) {
            this.documentParser = documentParser;
            return this;
        }

        public Builder metadata(Map<String, Object> metadata) {
            Assert.notNull(metadata, "metadata cannot be null");
            this.metadata = new HashMap<>(metadata);
            return this;
        }

        /**
         * Sets the files to read, replacing any file added before.
         */
        public Builder files(List<Resource> files) {
            Assert.notNull(files, "files cannot be null");
            this.files = new ArrayList<>(files);
            return this;
        }

        /**
         * Adds files to read.
         */
        public Builder files(Resource... files) {
            this.files.addAll(List.of(files));
            return this;
        }

        /**
         * Sets the URLs of the documents to read, replacing any URL added before.
         */
        public Builder urls(List<URI> urls) {
            Assert.notNull(urls, "urls cannot be null");
            this.urls = new ArrayList<>(urls);
            return this;
        }

        /**
         * Adds URLs of documents to read.
         */
        public Builder urls(String... urls) {
            for (String url : urls) {
                Assert.notNull(url, "url cannot be null");
                this.urls.add(URI.create(url));
            }
            return this;
        }

        public DoclingDocumentReader build() {
            Assert.notNull(doclingServeApi, "doclingServeApi cannot be null");
            return new DoclingDocumentReader(doclingServeApi, convertOptions, chunkerOptions, documentParser, metadata, files, urls);
        }

    }

}
