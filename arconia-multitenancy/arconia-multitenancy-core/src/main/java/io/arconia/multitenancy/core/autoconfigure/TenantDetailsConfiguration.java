package io.arconia.multitenancy.core.autoconfigure;

import java.time.Duration;
import java.util.ArrayList;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.multitenancy.core.resolution.DefaultTenantVerifier;
import io.arconia.multitenancy.core.resolution.InvalidTenantIdentifierException;
import io.arconia.multitenancy.core.resolution.TenantIdentifierValidator;
import io.arconia.multitenancy.core.resolution.TenantVerifier;
import io.arconia.multitenancy.core.tenantdetails.CachingTenantDetailsService;
import io.arconia.multitenancy.core.tenantdetails.InMemoryTenantDetailsService;
import io.arconia.multitenancy.core.tenantdetails.Tenant;
import io.arconia.multitenancy.core.tenantdetails.TenantDetailsService;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TenantDetailsProperties.class)
final class TenantDetailsConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(TenantDetailsConfiguration.class);

    private static final String CAFFEINE_CLASS = "com.github.benmanes.caffeine.cache.Caffeine";

    @Bean
    @ConditionalOnMissingBean(TenantDetailsService.class)
    @Conditional(OnTenantsConfiguredCondition.class)
    InMemoryTenantDetailsService tenantDetailsService(TenantDetailsProperties tenantDetailsProperties, TenantIdentifierValidator tenantIdentifierValidator) {
        var tenantConfigs = tenantDetailsProperties.getTenants();
        var tenants = new ArrayList<Tenant>(tenantConfigs.size());
        for (int i = 0; i < tenantConfigs.size(); i++) {
            tenants.add(toTenant(tenantConfigs.get(i), i, tenantIdentifierValidator));
        }
        return new InMemoryTenantDetailsService(tenants);
    }

    private static Tenant toTenant(TenantDetailsProperties.TenantConfig tenantConfig, int index, TenantIdentifierValidator tenantIdentifierValidator) {
        var identifier = tenantConfig.getIdentifier();
        if (!StringUtils.hasText(identifier)) {
            throw new IllegalStateException("The '%s.tenants[%d].identifier' property must be set"
                .formatted(TenantDetailsProperties.CONFIG_PREFIX, index));
        }
        try {
            tenantIdentifierValidator.validate(identifier);
        } catch (InvalidTenantIdentifierException ex) {
            throw new IllegalStateException("The '%s.tenants[%d].identifier' property is not a valid tenant identifier: %s"
                    .formatted(TenantDetailsProperties.CONFIG_PREFIX, index, ex.getMessage()), ex);
        }
        return Tenant.builder()
            .identifier(identifier)
            .enabled(tenantConfig.isEnabled())
            .attributes(tenantConfig.getAttributes())
            .build();
    }

    /**
     * There is always a verifier, so that whatever establishes a tenant context can rely
     * on one. Without a {@link TenantDetailsService} there are no known tenants to check
     * against, and the verifier accepts every identifier.
     * <p>
     * What tenants are verified against is logged here, where it is decided. The tenants
     * in the configuration are only used by the {@link InMemoryTenantDetailsService}, so
     * they are reported as ignored when another service is in use.
     */
    @Bean
    @ConditionalOnMissingBean(TenantVerifier.class)
    TenantVerifier tenantVerifier(ObjectProvider<TenantDetailsService> tenantDetailsService,
            TenantDetailsProperties tenantDetailsProperties, ResourceLoader resourceLoader) {
        var service = tenantDetailsService.getIfAvailable();
        if (service == null) {
            logger.info("Tenants are not verified, since no TenantDetailsService is configured. Any tenant identifier"
                    + " that passes validation is accepted. Configure a TenantDetailsService to accept only known,"
                    + " enabled tenants");
            return tenantIdentifier -> {};
        }
        var serviceName = service.getClass().getName();
        logger.info("Verifying tenants with {}", serviceName);
        if (!tenantDetailsProperties.getTenants().isEmpty() && !(service instanceof InMemoryTenantDetailsService)) {
            logger.warn("The tenants configured in '{}.tenants' are ignored, since tenant details are loaded with {}."
                    + " Remove them from the configuration, or remove that TenantDetailsService to use them",
                    TenantDetailsProperties.CONFIG_PREFIX, serviceName);
        }
        return new DefaultTenantVerifier(cached(service, tenantDetailsProperties.getCache(),
                resourceLoader.getClassLoader()));
    }

    /**
     * Only the verifier goes through the cache, since it looks up a tenant on every
     * request, while other consumers such as the tenants endpoint keep reading live data.
     */
    private static TenantDetailsService cached(TenantDetailsService tenantDetailsService,
            TenantDetailsProperties.Cache cache, @Nullable ClassLoader classLoader) {
        var timeToLive = cache.getTimeToLive();
        if (timeToLive == null) {
            return tenantDetailsService;
        }
        Assert.state(ClassUtils.isPresent(CAFFEINE_CLASS, classLoader), "The '" + TenantDetailsProperties.CONFIG_PREFIX
                + ".cache.time-to-live' property is set, but Caffeine is not on the classpath. Add the"
                + " 'com.github.ben-manes.caffeine:caffeine' dependency to your project, or remove the property");
        return CaffeineSupport.createService(tenantDetailsService, timeToLive, cache.getMaxSize());
    }

    /**
     * Keeps the Caffeine-backed service out of the enclosing class so that it loads when
     * Caffeine is absent from the classpath.
     */
    private static final class CaffeineSupport {

        private CaffeineSupport() {}

        static TenantDetailsService createService(TenantDetailsService tenantDetailsService, Duration timeToLive,
                long maxSize) {
            return CachingTenantDetailsService.builder()
                .delegate(tenantDetailsService)
                .timeToLive(timeToLive)
                .maxSize(maxSize)
                .build();
        }

    }

}
