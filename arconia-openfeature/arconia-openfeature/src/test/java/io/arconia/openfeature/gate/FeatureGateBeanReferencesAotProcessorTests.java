package io.arconia.openfeature.gate;

import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.aot.test.generate.TestGenerationContext;
import org.springframework.beans.factory.aot.AotServices;
import org.springframework.beans.factory.aot.BeanFactoryInitializationAotContribution;
import org.springframework.beans.factory.aot.BeanFactoryInitializationAotProcessor;
import org.springframework.beans.factory.aot.BeanFactoryInitializationCode;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link FeatureGateBeanReferencesAotProcessor}.
 */
class FeatureGateBeanReferencesAotProcessorTests {

    @Test
    void whenMethodGateRefersToBeanThenItsMethodsAreRegistered() {
        RuntimeHints hints = process(MethodGatedService.class);
        assertThat(RuntimeHintsPredicates.reflection().onType(Regions.class).withMemberCategory(MemberCategory.INVOKE_PUBLIC_METHODS))
                .accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onType(Tiers.class)).rejects(hints);
    }

    @Test
    void whenClassGateRefersToBeanThenItsMethodsAreRegistered() {
        RuntimeHints hints = process(ClassGatedService.class);
        assertThat(RuntimeHintsPredicates.reflection().onType(Tiers.class).withMemberCategory(MemberCategory.INVOKE_PUBLIC_METHODS))
                .accepts(hints);
    }

    @Test
    void whenGateInheritedFromInterfaceRefersToBeanThenItsMethodsAreRegistered() {
        RuntimeHints hints = process(InterfaceGatedService.class);
        assertThat(RuntimeHintsPredicates.reflection().onType(Regions.class).withMemberCategory(MemberCategory.INVOKE_PUBLIC_METHODS))
                .accepts(hints);
    }

    @Test
    void whenNoGateRefersToBeanThenNothingIsContributed() {
        assertThat(contribution(NoReferenceService.class)).isNull();
    }

    @Test
    void whenReferencedBeanIsUnknownThenNothingIsContributed() {
        assertThat(contribution(UnknownReferenceService.class)).isNull();
    }

    @Test
    void shouldBeRegisteredAsAotService() {
        assertThat(AotServices.factories().load(BeanFactoryInitializationAotProcessor.class))
                .anyMatch(FeatureGateBeanReferencesAotProcessor.class::isInstance);
    }

    private RuntimeHints process(Class<?> service) {
        BeanFactoryInitializationAotContribution contribution = contribution(service);
        assertThat(contribution).isNotNull();
        TestGenerationContext generationContext = new TestGenerationContext();
        contribution.applyTo(generationContext, mock(BeanFactoryInitializationCode.class));
        return generationContext.getRuntimeHints();
    }

    private BeanFactoryInitializationAotContribution contribution(Class<?> service) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerBeanDefinition("service", new RootBeanDefinition(service));
        beanFactory.registerBeanDefinition("regions", new RootBeanDefinition(Regions.class));
        beanFactory.registerBeanDefinition("tiers", new RootBeanDefinition(Tiers.class));
        return new FeatureGateBeanReferencesAotProcessor().processAheadOfTime(beanFactory);
    }

    static class MethodGatedService {

        @FeatureGate(key = "previews", attributes = "{region: @regions.current(), isbn: #isbn}")
        void preview(String isbn) {}

        @FeatureGate(key = "other", attributes = "{isbn: #isbn}")
        void other(String isbn) {}

    }

    @FeatureGate(key = "premium", attributes = "{tier: @tiers.current()}")
    static class ClassGatedService {

        void reports() {}

    }

    interface GatedOperations {

        @FeatureGate(key = "previews", attributes = "{region: @regions.current()}")
        void preview();

    }

    static class InterfaceGatedService implements GatedOperations {

        @Override
        public void preview() {}

    }

    static class NoReferenceService {

        @FeatureGate(key = "previews", attributes = "{isbn: #isbn}")
        void preview(String isbn) {}

        @FeatureGate("other")
        void other() {}

    }

    static class UnknownReferenceService {

        @FeatureGate(key = "previews", attributes = "{region: @unknown.current()}")
        void preview() {}

    }

    static class Regions {

        public String current() {
            return "dk";
        }

    }

    static class Tiers {

        public String current() {
            return "gold";
        }

    }

}
