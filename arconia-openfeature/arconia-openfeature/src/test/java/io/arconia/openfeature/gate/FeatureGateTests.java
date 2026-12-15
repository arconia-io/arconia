package io.arconia.openfeature.gate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.providers.memory.Flag;
import dev.openfeature.sdk.providers.memory.InMemoryProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.context.EvaluationContextContributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link FeatureGate}.
 */
@ExtendWith(OutputCaptureExtension.class)
class FeatureGateTests {

    private final TestFeatureProvider provider = new TestFeatureProvider("test").flag("on", true).flag("off", false).flag("books", true);

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class))
            .withBean(FeatureProvider.class, () -> provider)
            .withPropertyValues("features.books=books");

    @Test
    void whenFlagOnThenMethodRuns() {
        contextRunner.withBean(MethodGatedService.class).run(context -> {
            MethodGatedService service = context.getBean(MethodGatedService.class);
            assertThat(AopUtils.isCglibProxy(service)).isTrue();
            assertThat(service.on()).isEqualTo("on");
        });
    }

    @Test
    void whenFlagOffThenThrow() {
        contextRunner.withBean(MethodGatedService.class).run(context ->
                assertThatThrownBy(() -> context.getBean(MethodGatedService.class).off())
                        .isInstanceOfSatisfying(FeatureNotAvailableException.class, ex -> assertThat(ex.getFeatureKey()).isEqualTo("off"))
                        .hasMessage("The feature 'off' is not available"));
    }

    @Test
    void whenMethodNotAnnotatedThenItIsNotGuarded() {
        contextRunner.withBean(MethodGatedService.class)
                .run(context -> assertThat(context.getBean(MethodGatedService.class).open()).isEqualTo("open"));
    }

    @Test
    void whenFlagUnknownThenDefaultValueDecides() {
        contextRunner.withBean(MethodGatedService.class).run(context -> {
            MethodGatedService service = context.getBean(MethodGatedService.class);
            assertThatThrownBy(service::unknown).isInstanceOf(FeatureNotAvailableException.class);
            assertThat(service.unknownOnByDefault()).isEqualTo("unknown");
        });
    }

    @Test
    void whenNoProviderThenFeatureIsOff() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class))
                .withBean(MethodGatedService.class)
                .run(context -> assertThatThrownBy(() -> context.getBean(MethodGatedService.class).on())
                        .isInstanceOf(FeatureNotAvailableException.class));
    }

    @Test
    void whenClassAnnotatedThenEveryMethodIsGuardedExceptThoseOfObject() {
        contextRunner.withBean(ClassGatedService.class).run(context -> {
            ClassGatedService service = context.getBean(ClassGatedService.class);
            assertThatThrownBy(service::inherited).isInstanceOf(FeatureNotAvailableException.class);
            assertThat(service.toString()).isNotNull();
            assertThat(service.hashCode()).isNotZero();
        });
    }

    @Test
    void whenClassAnnotatedThenOverriddenToStringIsNotGuarded() {
        contextRunner.withBean(ClassGatedServiceWithToString.class).run(context -> {
            ClassGatedServiceWithToString service = context.getBean(ClassGatedServiceWithToString.class);
            assertThatThrownBy(service::inherited).isInstanceOf(FeatureNotAvailableException.class);
            assertThat(service.toString()).isEqualTo("service");
        });
    }

    @Test
    void whenMethodAndClassAnnotatedThenMethodWins() {
        contextRunner.withBean(ClassGatedService.class)
                .run(context -> assertThat(context.getBean(ClassGatedService.class).overridden()).isEqualTo("overridden"));
    }

    @Test
    void whenMethodLevelKeyMissingThenClassLevelKeyIsUsedWithMethodLevelValues() {
        contextRunner.withBean(ClassGatedService.class).run(context -> {
            provider.flag("off", "not a boolean");
            assertThat(context.getBean(ClassGatedService.class).sameKeyOnByDefault()).isEqualTo("same key");
        });
    }

    @Test
    void whenKeyIsPlaceholderThenItIsResolved() {
        contextRunner.withBean(MethodGatedService.class)
                .run(context -> assertThat(context.getBean(MethodGatedService.class).placeholder()).isEqualTo("placeholder"));
    }

    @Test
    void whenAttributesDefinedThenTheyReachTheProviderAndWinOverContributedData() {
        contextRunner.withBean(MethodGatedService.class)
                .withBean("regions", Regions.class)
                .withBean(EvaluationContextContributor.class, () -> context -> context.add("tenantId", "acme").add("isbn", "contributed"))
                .run(context -> {
                    context.getBean(MethodGatedService.class).withAttributes("1234", 3);
                    EvaluationContext evaluationContext = provider.getLastContext();
                    assertThat(evaluationContext).isNotNull();
                    assertThat(evaluationContext.getValue("isbn").asString()).isEqualTo("1234");
                    assertThat(evaluationContext.getValue("copies").asInteger()).isEqualTo(3);
                    assertThat(evaluationContext.getValue("region").asString()).isEqualTo("dk");
                    assertThat(evaluationContext.getValue("tenantId").asString()).isEqualTo("acme");
                });
    }

    @Test
    void whenBeanIsAnInterfaceProxyThenAttributesUseTheParameterNamesOfTheClass() {
        contextRunner.withPropertyValues("spring.aop.proxy-target-class=false")
                .withBean(Books.class, BooksService::new)
                .run(context -> {
                    Books books = context.getBean(Books.class);
                    assertThat(AopUtils.isJdkDynamicProxy(books)).isTrue();
                    assertThat(books.find("1234")).isEqualTo("1234");
                    EvaluationContext evaluationContext = provider.getLastContext();
                    assertThat(evaluationContext).isNotNull();
                    assertThat(evaluationContext.getValue("isbn").asString()).isEqualTo("1234");
                    assertThat(evaluationContext.getValue("method").asString()).isEqualTo("find");
                    assertThat(evaluationContext.getValue("type").asString()).isEqualTo("BooksService");
                });
    }

    @Test
    void whenBeanIsAlreadyAnInterfaceProxyAndKeyMissingThenStartupFails() {
        contextRunner.withBean(Books.class, () -> (Books) new ProxyFactory(new MissingKeyBooksService()).getProxy()).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("does not define the key of a flag");
        });
    }

    @Test
    void whenEvaluationFailsThenEachErrorOfAFlagIsReportedOnce(CapturedOutput output) {
        contextRunner.withBean(MethodGatedService.class).run(context -> {
            MethodGatedService service = context.getBean(MethodGatedService.class);
            assertThatThrownBy(service::unknown).isInstanceOf(FeatureNotAvailableException.class);
            assertThatThrownBy(service::unknown).isInstanceOf(FeatureNotAvailableException.class);
            assertThat(output.getOut().split("Feature 'unknown' evaluated to its default value false because of FLAG_NOT_FOUND", -1)).hasSize(2);

            provider.flag("unknown", "not a boolean");
            assertThatThrownBy(service::unknown).isInstanceOf(FeatureNotAvailableException.class);
            assertThat(output).contains("Feature 'unknown' evaluated to its default value false because of TYPE_MISMATCH");
        });
    }

    @Test
    void whenAttributesOfOtherCommonTypesThenTheyAreConverted() {
        contextRunner.withBean(MethodGatedService.class).run(context -> {
            UUID id = UUID.randomUUID();
            context.getBean(MethodGatedService.class).withCommonTypes(Tier.GOLD, id, new BigDecimal("9.99"), (short) 7,
                    LocalDate.of(2027, 1, 1), List.of(Tier.GOLD, Tier.SILVER));
            EvaluationContext evaluationContext = provider.getLastContext();
            assertThat(evaluationContext).isNotNull();
            assertThat(evaluationContext.getValue("tier").asString()).isEqualTo("GOLD");
            assertThat(evaluationContext.getValue("id").asString()).isEqualTo(id.toString());
            assertThat(evaluationContext.getValue("price").asDouble()).isEqualTo(9.99);
            assertThat(evaluationContext.getValue("copies").asObject()).isEqualTo(7L);
            assertThat(evaluationContext.getValue("day").asString()).isEqualTo("2027-01-01");
            assertThat(evaluationContext.getValue("tiers").asList()).extracting(Value::asString).containsExactly("GOLD", "SILVER");
        });
    }

    @Test
    void whenAttributeOfUnsupportedTypeThenThrowNamingIt() {
        contextRunner.withBean(MethodGatedService.class).run(context ->
                assertThatThrownBy(() -> context.getBean(MethodGatedService.class).withUnsupportedType(new Regions()))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("The attribute 'regions' of @FeatureGate on")
                        .hasMessageContaining("is a " + Regions.class.getName() + ", which an evaluation context can't hold"));
    }

    @Test
    void whenAttributesDoNotEvaluateToAMapThenThrow() {
        contextRunner.withBean(MethodGatedService.class).run(context ->
                assertThatThrownBy(() -> context.getBean(MethodGatedService.class).attributesNotAMap("1234"))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("must evaluate to a Map<String, ?> but was java.lang.String"));
    }

    @Test
    void whenAttributesExpressionMalformedThenStartupFails() {
        contextRunner.withBean(MalformedAttributesService.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("The attributes expression '{isbn: ' of @FeatureGate on");
        });
    }

    @Test
    void whenKeyMissingThenStartupFails() {
        contextRunner.withBean(MissingKeyService.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("does not define the key of a flag");
        });
    }

    @Test
    void whenFlagChangesInTheInMemoryProviderThenTheGateFollows() {
        var inMemory = new InMemoryProvider(Map.of("on", flag(true)));
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class))
                .withBean(FeatureProvider.class, () -> inMemory)
                .withBean(MethodGatedService.class)
                .run(context -> {
                    MethodGatedService service = context.getBean(MethodGatedService.class);
                    assertThat(service.on()).isEqualTo("on");

                    inMemory.updateFlag("on", flag(false));
                    assertThatThrownBy(service::on).isInstanceOf(FeatureNotAvailableException.class);
                });
    }

    private static Flag<Boolean> flag(boolean on) {
        return Flag.<Boolean>builder().variant("on", true).variant("off", false).defaultVariant(on ? "on" : "off").build();
    }

    @Test
    void whenBeanNotAnnotatedThenItIsNotProxied() {
        contextRunner.withBean(Regions.class)
                .run(context -> assertThat(AopUtils.isAopProxy(context.getBean(Regions.class))).isFalse());
    }

    @Test
    void whenCustomPostProcessorDefinedThenDefaultBacksOff() {
        contextRunner.withUserConfiguration(CustomPostProcessorConfiguration.class).run(context -> {
            assertThat(context).hasSingleBean(FeatureGateAnnotationBeanPostProcessor.class);
            assertThat(context).hasBean("customPostProcessor");
        });
    }

    static class MethodGatedService {

        @FeatureGate("on")
        String on() {
            return "on";
        }

        @FeatureGate(key = "off")
        String off() {
            return "off";
        }

        String open() {
            return "open";
        }

        @FeatureGate("unknown")
        String unknown() {
            return "unknown";
        }

        @FeatureGate(key = "unknown", defaultValue = true)
        String unknownOnByDefault() {
            return "unknown";
        }

        @FeatureGate("${features.books}")
        String placeholder() {
            return "placeholder";
        }

        @FeatureGate(key = "on", attributes = "{isbn: #isbn, copies: #a1, region: @regions.current(), missing: null}")
        String withAttributes(String isbn, int copies) {
            return isbn;
        }

        @FeatureGate(key = "on", attributes = "#isbn")
        String attributesNotAMap(String isbn) {
            return isbn;
        }

        @FeatureGate(key = "on", attributes = "{tier: #tier, id: #id, price: #price, copies: #copies, day: #day, tiers: #tiers}")
        void withCommonTypes(Tier tier, UUID id, BigDecimal price, short copies, LocalDate day, List<Tier> tiers) {}

        @FeatureGate(key = "on", attributes = "{regions: #regions}")
        void withUnsupportedType(Regions regions) {}

    }

    interface Books {

        String find(String id);

    }

    static class BooksService implements Books {

        @Override
        @FeatureGate(key = "on", attributes = "{isbn: #isbn, method: #root.method.name, type: #root.targetClass.simpleName}")
        public String find(String isbn) {
            return isbn;
        }

    }

    static class MissingKeyBooksService implements Books {

        @Override
        @FeatureGate
        public String find(String isbn) {
            return isbn;
        }

    }

    @FeatureGate("off")
    static class ClassGatedService {

        String inherited() {
            return "inherited";
        }

        @FeatureGate("on")
        String overridden() {
            return "overridden";
        }

        @FeatureGate(defaultValue = true)
        String sameKeyOnByDefault() {
            return "same key";
        }

    }

    @FeatureGate("off")
    static class ClassGatedServiceWithToString {

        String inherited() {
            return "inherited";
        }

        @Override
        public String toString() {
            return "service";
        }

    }

    static class MalformedAttributesService {

        @FeatureGate(key = "on", attributes = "{isbn: ")
        void malformed() {}

    }

    static class MissingKeyService {

        @FeatureGate
        void missing() {}

    }

    enum Tier {

        GOLD, SILVER

    }

    static class Regions {

        public String current() {
            return "dk";
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomPostProcessorConfiguration {

        @Bean
        static FeatureGateAnnotationBeanPostProcessor customPostProcessor() {
            return new FeatureGateAnnotationBeanPostProcessor(() -> {
                throw new IllegalStateException("not used");
            });
        }

    }

}
