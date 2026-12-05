package io.arconia.docling.autoconfigure.devui;

import ai.docling.serve.api.DoclingServeApi;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.ArconiaDocumentation;
import io.arconia.core.annotations.Incubating;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.docling.autoconfigure.DoclingAutoConfiguration;
import io.arconia.docling.autoconfigure.DoclingServeConnectionDetails;

/**
 * Contributes the Docling module to the Dev UI.
 */
@AutoConfiguration(after = DoclingAutoConfiguration.class)
@ConditionalOnClass(DevUiModule.class)
@ConditionalOnBean(DoclingServeConnectionDetails.class)
@Incubating
public final class DoclingDevUiAutoConfiguration {

    @Bean
    DevUiModule doclingDevUiModule(ListableBeanFactory beanFactory) {
        DoclingDevUi docling = new DoclingDevUi(beanFactory);
        return DevUiModule.builder()
                .id("docling")
                .title("Docling")
                .description("Docling parses PDFs, Office files, and other formats to get documents ready for generative AI, through a Docling Serve server.")
                .icon("origami")
                .documentation(ArconiaDocumentation.url("integrations/docling/"))
                .propertiesPrefix("arconia.docling")
                .library("Docling Java", DoclingServeApi.class)
                .items(docling::items)
                .build();
    }

}
