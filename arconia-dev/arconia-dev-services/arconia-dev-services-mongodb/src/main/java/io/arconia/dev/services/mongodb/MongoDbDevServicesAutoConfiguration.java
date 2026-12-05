package io.arconia.dev.services.mongodb;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.mongodb.MongoDbDevServicesAutoConfiguration.MongoDbDevServicesRegistrar;

/**
 * Auto-configuration for MongoDB Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("mongodb")
@EnableConfigurationProperties(MongoDbDevServicesProperties.class)
@Import(MongoDbDevServicesRegistrar.class)
public final class MongoDbDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "mongodb";

    static final String COMPATIBLE_IMAGE_NAME = "mongo";

    static final int MONGODB_PORT = 27017;

    static final String GLIBC_TUNABLES = "GLIBC_TUNABLES";

    static MongoDBContainer createContainer(MongoDbDevServicesProperties properties) {
        var container = new MongoDBContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        // A single-node replica set, so that transactions and change streams work as they do
        // against a production deployment. It also gives the container its own wait strategy.
        container.withReplicaSet();
        // MongoDB 8.0 and later refuse to start on Linux kernels from 6.19 up to 7.0.13, whose
        // restartable sequences break the per-CPU caches of its memory allocator. Letting glibc
        // own restartable sequences makes the allocator use per-thread caches instead, which
        // works on any kernel. See https://jira.mongodb.org/browse/SERVER-121912.
        container.withEnv(GLIBC_TUNABLES, "glibc.pthread.rseq=1");
        return container;
    }

    static class MongoDbDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(MongoDbDevServicesProperties.CONFIG_PREFIX, MongoDbDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("MongoDB")
                    .description("Document database for storing and querying JSON-like data.")
                    .icon("file-json")
                    .category(DevServiceCategories.MONGODB)
                    .properties(properties)
                    .container(MongoDBContainer.class, () -> createContainer(properties))
                    .port(MONGODB_PORT));
        }

    }

}
