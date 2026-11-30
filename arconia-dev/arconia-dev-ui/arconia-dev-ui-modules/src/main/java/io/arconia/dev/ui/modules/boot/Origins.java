package io.arconia.dev.ui.modules.boot;

import java.util.List;

import io.arconia.core.annotations.Internal;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.util.ClassUtils;

/**
 * Decides whether a class belongs to the application or to one of its libraries, using the
 * packages that Spring Boot registers for the application.
 */
@Internal
public final class Origins {

    public static final String APPLICATION = "Application";

    public static final String LIBRARY = "Library";

    private final List<String> applicationPackages;

    /**
     * Creates the origins for the application of the given bean factory, which can be its
     * application context.
     */
    public Origins(BeanFactory beanFactory) {
        this.applicationPackages = AutoConfigurationPackages.has(beanFactory) ? AutoConfigurationPackages.get(beanFactory) : List.of();
    }

    /**
     * Who defines the class with the given name. When there is no such class, it is a library.
     */
    public String of(@Nullable String className) {
        if (className == null) {
            return LIBRARY;
        }
        String classPackage = ClassUtils.getPackageName(className);
        boolean application = this.applicationPackages.stream().anyMatch(candidate -> !candidate.isEmpty()
                && (classPackage.equals(candidate) || classPackage.startsWith(candidate + ".")));
        return application ? APPLICATION : LIBRARY;
    }

}
