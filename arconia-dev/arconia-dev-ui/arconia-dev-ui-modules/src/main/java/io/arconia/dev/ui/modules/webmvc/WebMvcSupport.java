package io.arconia.dev.ui.modules.webmvc;

import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.arconia.dev.ui.api.InfoItem;

/**
 * Helpers shared by the pages of the Spring Web MVC module.
 */
final class WebMvcSupport {

    private static final String MAPPING_BEAN = "requestMappingHandlerMapping";

    private WebMvcSupport() {}

    /**
     * The handler mapping of the controllers of the application, which Spring Web MVC registers
     * under a well-known name, if the application has it.
     */
    static @Nullable RequestMappingHandlerMapping requestMapping(ApplicationContext applicationContext) {
        if (!applicationContext.containsBean(MAPPING_BEAN) || !applicationContext.isTypeMatch(MAPPING_BEAN, RequestMappingHandlerMapping.class)) {
            return null;
        }
        return applicationContext.getBean(MAPPING_BEAN, RequestMappingHandlerMapping.class);
    }

    /**
     * Adds an item with the given values, shown as code, unless there are none.
     */
    static void addCode(List<InfoItem> items, String label, List<String> values) {
        if (!values.isEmpty()) {
            items.add(InfoItem.code(label, values));
        }
    }

    /**
     * An identifier that no row has used yet: the given one, or the given one followed by a
     * number from its second use on. It is added to the identifiers already used.
     */
    static String uniqueId(Set<String> ids, String id) {
        String uniqueId = id;
        for (int number = 2; !ids.add(uniqueId); number++) {
            uniqueId = id + " (" + number + ")";
        }
        return uniqueId;
    }

}
