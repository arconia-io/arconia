package io.arconia.dev.ui.modules.webmvc;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link MessageConvertersPage}.
 */
class MessageConvertersPageTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class));

    @Test
    void convertersAreListedInTheOrderSpringAsksThem() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(rows).extracting(row -> row.getCells().get(1).text())
                    .containsExactlyElementsOf(context.getBean(RequestMappingHandlerAdapter.class).getMessageConverters().stream()
                            .map(converter -> converter.getClass().getSimpleName()).toList());
            for (int index = 0; index < rows.size(); index++) {
                assertThat(rows.get(index).getCells().getFirst()).isEqualTo(TableCell.badge(String.valueOf(index + 1)));
            }
        });
    }

    @Test
    void converterShowsItsMediaTypesAndItsClass() {
        contextRunner.run(context -> {
            TableRow bytes = row(rows(context), ByteArrayHttpMessageConverter.class);
            assertThat(texts(bytes)).endsWith("ByteArrayHttpMessageConverter", "application/octet-stream, */*", "Library");
            assertThat(bytes.getDetails()).containsExactly(InfoItem.code("Class", ByteArrayHttpMessageConverter.class.getName()));
            assertThat(texts(row(rows(context), StringHttpMessageConverter.class)).get(2)).startsWith("text/plain");
        });
    }

    @Test
    void countIsTheNumberOfRows() {
        contextRunner.run(context -> assertThat(new MessageConvertersPage(context.getSourceApplicationContext()).count())
                .isEqualTo(rows(context).size()));
    }

    private static List<TableRow> rows(AssertableWebApplicationContext context) {
        return new MessageConvertersPage(context.getSourceApplicationContext()).page().getRows().get();
    }

    private static TableRow row(List<TableRow> rows, Class<?> type) {
        return rows.stream().filter(row -> row.getId().endsWith(" " + type.getName())).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

}
