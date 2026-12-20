package io.arconia.testcontainers.fixtures;

import org.springframework.util.StringUtils;

/**
 * Breaks the rules on purpose: a Testcontainers module using Spring.
 */
public class SpringContainer {

    boolean hasImage(String image) {
        return StringUtils.hasText(image);
    }

}
