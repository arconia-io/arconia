package io.arconia.dev.ui.modules.webmvc;

import java.util.ArrayList;
import java.util.List;

import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Spring Web MVC module that lists the message converters, which read the body
 * of a request into an object and write an object as the body of a response, in the order
 * Spring tries them, each with the media types it supports.
 * <p>
 * The converters are those of the controllers of the application. The first one that can read
 * or write a type for a media type is used, so the order shows which one applies.
 */
final class MessageConvertersPage {

    private static final String ADAPTER_BEAN = "requestMappingHandlerAdapter";

    private final ApplicationContext applicationContext;

    MessageConvertersPage(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("message-converters")
                .title("Message converters")
                .icon("arrow-left-right")
                .columns("Position", "Converter", "Media types", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    int count() {
        return converters().size();
    }

    private List<HttpMessageConverter<?>> converters() {
        if (!this.applicationContext.containsBean(ADAPTER_BEAN)
                || !this.applicationContext.isTypeMatch(ADAPTER_BEAN, RequestMappingHandlerAdapter.class)) {
            return List.of();
        }
        return this.applicationContext.getBean(ADAPTER_BEAN, RequestMappingHandlerAdapter.class).getMessageConverters();
    }

    private List<TableRow> rows() {
        Origins origins = new Origins(this.applicationContext);
        List<TableRow> rows = new ArrayList<>();
        for (HttpMessageConverter<?> converter : converters()) {
            String className = ClassUtils.getUserClass(converter).getName();
            int position = rows.size() + 1;
            rows.add(TableRow.builder()
                    .id(position + " " + className)
                    .cells(List.of(TableCell.badge(String.valueOf(position)), TableCell.text(ClassUtils.getShortName(className)),
                            TableCell.text(String.join(", ", converter.getSupportedMediaTypes().stream().map(MediaType::toString).toList())),
                            TableCell.text(origins.of(className))))
                    .details(List.of(InfoItem.code("Class", className)))
                    .build());
        }
        return rows;
    }

}
