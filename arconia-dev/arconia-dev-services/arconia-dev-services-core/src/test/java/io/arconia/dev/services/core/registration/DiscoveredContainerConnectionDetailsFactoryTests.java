package io.arconia.dev.services.core.registration;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetailsFactories;

import io.arconia.dev.services.core.TestDevServicesProperties;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.SecondConnectionDetails;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.SharedConnectionDetails;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.SharedConnectionDetailsFactory;

import static io.arconia.dev.services.core.registration.DevServicesTestSupport.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link DiscoveredContainerConnectionDetailsFactory}.
 */
class DiscoveredContainerConnectionDetailsFactoryTests {

    private final SharedConnectionDetailsFactory factory = new SharedConnectionDetailsFactory();

    @Test
    void whenContainerRunsTheDevServiceOfTheFactoryThenConnectionDetailsAreProvided() {
        SharedConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer("shared"));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.address()).isEqualTo("localhost:54321");
    }

    @Test
    void whenContainerRunsAnotherDevServiceThenNoConnectionDetailsAreProvided() {
        assertThat(factory.getConnectionDetails(discoveredContainer("other"))).isNull();
    }

    @Test
    void whenTypeOfConnectionDetailsIsNotOnTheClasspathThenFactoryIsLeftOut() {
        // As when the library a factory provides connection details for is not a dependency of the application.
        var classLoader = new HidingClassLoader(getClass().getClassLoader(), SharedConnectionDetails.class, SharedConnectionDetailsFactory.class);

        DiscoveredContainer container = DiscoveredContainer.builder()
                .containerInfo(discoveredContainer("shared").getContainerInfo())
                .host("localhost")
                .properties(TestDevServicesProperties.FRAMEWORK)
                .build();

        var connectionDetails = new ConnectionDetailsFactories(classLoader).getConnectionDetails(container, false);

        assertThat(connectionDetails.keySet()).containsExactly(SecondConnectionDetails.class);
    }

    @Test
    void whenServiceNameIsEmptyThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DiscoveredContainerConnectionDetailsFactory<SharedConnectionDetails>("") {
                    @Override
                    protected SharedConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
                        return new SharedConnectionDetails("none");
                    }
                })
                .withMessageContaining("serviceName cannot be null or empty");
    }

    /**
     * A class loader in which a type is missing, and which loads a class using that type
     * itself, so that the type is looked up in it rather than in the parent class loader.
     */
    private static final class HidingClassLoader extends ClassLoader {

        private final String hiddenClassName;

        private final String reloadedClassName;

        HidingClassLoader(ClassLoader parent, Class<?> hidden, Class<?> reloaded) {
            super(parent);
            this.hiddenClassName = hidden.getName();
            this.reloadedClassName = reloaded.getName();
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.equals(hiddenClassName)) {
                throw new ClassNotFoundException(name);
            }
            if (name.equals(reloadedClassName)) {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    return (loaded != null) ? loaded : define(name);
                }
            }
            return super.loadClass(name, resolve);
        }

        private Class<?> define(String name) throws ClassNotFoundException {
            try (InputStream classFile = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (classFile == null) {
                    throw new ClassNotFoundException(name);
                }
                byte[] bytes = classFile.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException ex) {
                throw new ClassNotFoundException(name, ex);
            }
        }

    }

}
