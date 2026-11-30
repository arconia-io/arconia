package io.arconia.dev.ui.modules.boot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link Origins}.
 */
class OriginsTests {

    @Test
    void classInAPackageOfTheApplicationOrBelowBelongsToTheApplication() {
        Origins origins = origins("com.example.shop");

        assertThat(origins.of("com.example.shop.ShopApplication")).isEqualTo(Origins.APPLICATION);
        assertThat(origins.of("com.example.shop.orders.OrderController")).isEqualTo(Origins.APPLICATION);
    }

    /**
     * A package that only starts with the same letters is another package.
     */
    @Test
    void classInAPackageWithTheSameBeginningBelongsToALibrary() {
        Origins origins = origins("com.example.shop");

        assertThat(origins.of("com.example.shopping.Cart")).isEqualTo(Origins.LIBRARY);
        assertThat(origins.of("com.example.Other")).isEqualTo(Origins.LIBRARY);
    }

    /**
     * An application in the default package registers an empty package, which would otherwise
     * claim every class.
     */
    @Test
    void emptyPackageClaimsNothing() {
        assertThat(origins("").of("org.springframework.web.servlet.DispatcherServlet")).isEqualTo(Origins.LIBRARY);
    }

    @Test
    void everyClassBelongsToALibraryWhenTheApplicationRegistersNoPackage() {
        assertThat(new Origins(new DefaultListableBeanFactory()).of("com.example.shop.ShopApplication")).isEqualTo(Origins.LIBRARY);
    }

    @Test
    void classThatIsNotKnownBelongsToALibrary() {
        assertThat(origins("com.example.shop").of(null)).isEqualTo(Origins.LIBRARY);
    }

    private static Origins origins(String applicationPackage) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        AutoConfigurationPackages.register(beanFactory, applicationPackage);
        return new Origins(beanFactory);
    }

}
