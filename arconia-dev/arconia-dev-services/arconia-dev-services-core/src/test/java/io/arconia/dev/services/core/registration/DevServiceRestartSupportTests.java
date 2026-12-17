package io.arconia.dev.services.core.registration;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.SimpleThreadScope;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import io.arconia.dev.services.core.registration.DevServicesTestSupport.RestartingContainer;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.TestPostgresContainer;

import static io.arconia.dev.services.core.registration.DevServicesTestSupport.enableDevMode;
import static io.arconia.dev.services.core.registration.DevServicesTestSupport.resetBootstrapMode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link DevServiceRestartSupport}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevServiceRestartSupportTests {

    private static final String CONTAINER_BEAN_NAME = "devService.container.postgres";

    private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

    private final DevServiceRestartSupport support = new DevServiceRestartSupport(beanFactory, new StandardEnvironment(), () -> true);

    /**
     * Stands in for the scope DevTools registers, which outlives the application contexts.
     */
    private final SimpleThreadScope restartScope = new SimpleThreadScope();

    @BeforeEach
    @AfterEach
    void reset() {
        resetBootstrapMode();
        // The containers kept across restarts are tracked per JVM: none is left for the next test.
        DevServiceRestartSupport.stopKeptContainers();
    }

    @Test
    void whenDevModeAndRestartScopeRegisteredThenScopeIsActive() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);

        assertThat(support.isRestartScopeActive()).isTrue();
    }

    @Test
    void whenDevToolsRestartIsDisabledThenScopeIsNotActive() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test",
                Map.of("spring.devtools.restart.enabled", "false")));

        assertThat(new DevServiceRestartSupport(beanFactory, environment, () -> true).isRestartScopeActive()).isFalse();
    }

    @Test
    void whenNotInDevModeThenScopeIsNotActive() {
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);

        assertThat(support.isRestartScopeActive()).isFalse();
    }

    @Test
    void whenNoRestartScopeRegisteredThenScopeIsNotActive() {
        enableDevMode();

        assertThat(support.isRestartScopeActive()).isFalse();
    }

    @Test
    void whenKeptContainerIsRunningThenItIsRetained() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer());

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isTrue();
        assertThat(kept.stopped).isFalse();
        // The container is back in the scope for the container bean to resolve to it.
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isSameAs(kept);
    }

    @Test
    void whenKeptContainerIsNoLongerRunningThenItIsStoppedAndRemoved(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer() {
            @Override
            public String getContainerId() {
                return "3f2a9c1d7b4e";
            }
        });
        // The container was removed outside the application.
        kept.running = false;

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isFalse();
        // The kept instance is stopped, so that whatever it still holds (e.g. a fixed port) is released.
        assertThat(kept.stopped).isTrue();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
        assertThat(output).contains("container 3f2a9c1d7b4e is no longer running");
    }

    @Test
    void whenKeptContainerNeverStartedThenItIsReplaced(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        // The start the container was part of failed before the container was created, so it has no ID.
        RestartingContainer kept = keep(new RestartingContainer());
        kept.running = false;

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
        assertThat(output).contains("never started").doesNotContain("<none>");
    }

    @Test
    void whenStoppingTheKeptContainerFailsThenANewOneStillTakesItsPlace(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new FailingToStopContainer());
        kept.running = false;

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
        assertThat(output).contains("Dev Service 'postgres': failed to stop container 3f2a9c1d7b4e (connection closed)");
    }

    @Test
    void whenStoppingALeftOverContainerFailsThenTheWarningNamesIt(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        support.keepAcrossRestarts("postgres", new FailingToStopContainer());

        support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(output).contains("Dev Service 'postgres': failed to stop container 3f2a9c1d7b4e (connection closed)");
    }

    @Test
    void whenStoppingAContainerFailsAsTheApplicationExitsThenTheWarningNamesIt(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        support.keepAcrossRestarts("postgres", new FailingToStopContainer());

        DevServiceRestartSupport.stopKeptContainers();

        assertThat(output).contains("Dev Service 'postgres': failed to stop container 3f2a9c1d7b4e (connection closed)");
    }

    @Test
    void whenKeptContainerClassWasReloadedThenItIsStoppedAndRemoved(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer());

        // DevTools reloaded the container class: the kept instance belongs to the previous class
        // loader, which a different container type stands in for.
        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, TestPostgresContainer.class);

        assertThat(retained).isFalse();
        assertThat(kept.stopped).isTrue();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
        assertThat(output).contains("container class was reloaded");
    }

    @Test
    void whenKeptReusableContainerIsNoLongerRunningThenItIsRemovedButNotStopped() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer().withReuse(true));
        kept.running = false;

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        // A container reused via Testcontainers is never stopped by the framework.
        assertThat(retained).isFalse();
        assertThat(kept.stopped).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
    }

    @Test
    void whenKeptReusableContainerClassWasReloadedThenItIsRemovedButNotStopped() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer().withReuse(true));

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, TestPostgresContainer.class);

        // Testcontainers reattaches the new container instance to the running one through the reuse hash.
        assertThat(retained).isFalse();
        assertThat(kept.stopped).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isNull();
    }

    @Test
    void whenContainerAsksForReuseButReuseIsNotEnabledOnTheMachineThenItIsStopped() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        // A customizer can ask for reuse without the Testcontainers reuse feature being enabled,
        // in which case Testcontainers doesn't reuse the container and it must be stopped.
        RestartingContainer kept = keep(new RestartingContainer().withReuse(true));
        kept.running = false;
        var support = new DevServiceRestartSupport(beanFactory, new StandardEnvironment(), () -> false);

        support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(kept.stopped).isTrue();
    }

    @Test
    void whenRestartScopeIsNotActiveThenNothingIsRetained() {
        // Outside dev mode the scope is not active, even if registered and holding a container.
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer());

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isFalse();
        assertThat(kept.stopped).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isSameAs(kept);
    }

    @Test
    void whenNoContainerIsKeptThenNothingIsRetained() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);

        assertThat(support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class)).isFalse();
    }

    @Test
    void whenCheckingKeptContainerFailsThenItStaysInTheScope() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        // The container runtime can't be reached, for example over a connection it closed while idle.
        RestartingContainer kept = keep(new RestartingContainer() {
            @Override
            public boolean isRunning() {
                throw new IllegalStateException("connection closed");
            }
        });

        assertThatIllegalStateException()
                .isThrownBy(() -> support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class));

        // The next restart finds the container again instead of starting another one next to it.
        assertThat(kept.stopped).isFalse();
        assertThat(restartScope.remove(CONTAINER_BEAN_NAME)).isSameAs(kept);
    }

    @Test
    void whenContainerNeverReachedTheScopeThenItIsStoppedBeforeANewOneTakesItsPlace(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        // The start the container was part of failed while its bean was being created: it runs
        // and is tracked, but the scope never got it.
        RestartingContainer leftOver = new RestartingContainer();
        RestartingContainer other = new RestartingContainer();
        support.keepAcrossRestarts("postgres", leftOver);
        support.keepAcrossRestarts("redis", other);

        boolean retained = support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);

        assertThat(retained).isFalse();
        assertThat(leftOver.stopped).isTrue();
        assertThat(other.stopped).isFalse();
        assertThat(output).contains("Dev Service 'postgres': stopping container <none> left over from a start that failed");
    }

    @Test
    void whenKeptContainerIsRetainedThenNoTrackedContainerIsStopped() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer());
        support.keepAcrossRestarts("postgres", kept);

        assertThat(support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class)).isTrue();

        assertThat(kept.stopped).isFalse();
    }

    @Test
    void whenContainerKeptAcrossRestartsThenItIsStoppedWhenTheJvmExits(CapturedOutput output) {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = new RestartingContainer();
        RestartingContainer reusable = new RestartingContainer().withReuse(true);
        support.keepAcrossRestarts("postgres", kept);
        support.keepAcrossRestarts("redis", reusable);

        DevServiceRestartSupport.stopKeptContainers();

        assertThat(kept.stopped).isTrue();
        assertThat(reusable.stopped).isFalse();
        assertThat(output).contains("Dev Service 'postgres': stopping container");
        // Stopped once: a second exit handling finds nothing to stop.
        kept.stopped = false;
        DevServiceRestartSupport.stopKeptContainers();
        assertThat(kept.stopped).isFalse();
    }

    @Test
    void whenKeptContainerIsReleasedThenItIsNotStoppedAgainWhenTheJvmExits() {
        enableDevMode();
        beanFactory.registerScope(DevServiceRestartSupport.SCOPE_NAME, restartScope);
        RestartingContainer kept = keep(new RestartingContainer());
        support.keepAcrossRestarts("postgres", kept);
        kept.running = false;

        support.retainKeptContainer("postgres", CONTAINER_BEAN_NAME, RestartingContainer.class);
        assertThat(kept.stopped).isTrue();
        kept.stopped = false;

        DevServiceRestartSupport.stopKeptContainers();

        assertThat(kept.stopped).isFalse();
    }

    @Test
    void whenRestartScopeIsNotActiveThenContainerIsNotKeptForTheJvmExit() {
        RestartingContainer container = new RestartingContainer();

        support.keepAcrossRestarts("postgres", container);
        DevServiceRestartSupport.stopKeptContainers();

        // Outside the restart scope, the application context stops the container itself.
        assertThat(container.stopped).isFalse();
    }

    /**
     * Put the given container in the restart scope under the container bean name, as a
     * previous run of the application would have.
     */
    private RestartingContainer keep(RestartingContainer container) {
        restartScope.get(CONTAINER_BEAN_NAME, () -> container);
        return container;
    }

    /**
     * A container that fails to stop the way a Testcontainers container does: it forgets its ID
     * before the failure is thrown.
     */
    static class FailingToStopContainer extends RestartingContainer {

        private @Nullable String containerId = "3f2a9c1d7b4e";

        @Override
        public @Nullable String getContainerId() {
            return containerId;
        }

        @Override
        public void stop() {
            containerId = null;
            throw new IllegalStateException("connection closed");
        }

    }

}
