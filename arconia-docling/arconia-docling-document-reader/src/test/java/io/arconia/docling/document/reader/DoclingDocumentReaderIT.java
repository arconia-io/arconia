package io.arconia.docling.document.reader;

import java.util.List;
import java.util.Map;

import ai.docling.serve.api.DoclingServeApi;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import io.arconia.docling.autoconfigure.DoclingAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link DoclingDocumentReader}.
 */
@SpringJUnitConfig
class DoclingDocumentReaderIT extends DoclingTestcontainers {

    @Autowired
    DoclingServeApi doclingServeApi;

    @Test
    void whenFileThenReturnDocuments() {
        Resource file = new ClassPathResource("story.pdf");
        List<Document> documents = DoclingDocumentReader.builder()
                .files(file)
                .doclingServeApi(doclingServeApi)
                .metadata(Map.of("location", "North Pole"))
                .build()
                .get();

        assertThat(documents).isNotEmpty();
        assertThat(documents)
                .allMatch(document -> document.getMetadata().get("location")
                        .equals("North Pole"))
                .allMatch(document -> document.getMetadata().get(DoclingDocumentMetadata.BINARY_HASH.value()) != null)
                .allMatch(document -> document.getMetadata().get(DoclingDocumentMetadata.FILE_NAME.value())
                        .equals("story.pdf"))
                .allMatch(document -> document.getMetadata().get(DoclingDocumentMetadata.HEADINGS.value())
                        .equals(List.of("The Adventures of Iorek and Pingu")))
                .allMatch(document -> document.getMetadata().get(DoclingDocumentMetadata.MIME_TYPE.value())
                        .equals("application/pdf"))
                .allMatch(document -> document.getMetadata().get(DoclingDocumentMetadata.PAGE_NUMBERS.value()) instanceof List
                        && !((List<?>) document.getMetadata().get(DoclingDocumentMetadata.PAGE_NUMBERS.value())).isEmpty());

    }

    @Test
    void whenFileFormatIsNotSupportedThenThrow() {
        Resource file = new ByteArrayResource(new byte[] { 0, 1, 2, 3 }) {
            @Override
            public String getFilename() {
                return "data.bin";
            }
        };
        DoclingDocumentReader reader = DoclingDocumentReader.builder()
                .files(file)
                .doclingServeApi(doclingServeApi)
                .build();

        assertThatThrownBy(reader::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("data.bin (skipped)");
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({DoclingAutoConfiguration.class, RestClientAutoConfiguration.class})
    static class TestConfiguration {}

}
