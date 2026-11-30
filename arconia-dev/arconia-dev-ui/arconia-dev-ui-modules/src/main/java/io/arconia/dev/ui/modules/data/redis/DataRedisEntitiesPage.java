package io.arconia.dev.ui.modules.data.redis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.index.Indexed;
import org.springframework.data.redis.core.mapping.RedisMappingContext;
import org.springframework.data.redis.core.mapping.RedisPersistentEntity;
import org.springframework.data.redis.core.mapping.RedisPersistentProperty;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * The page of the Spring Data Redis module that lists the entities the application stores in
 * Redis with its repositories, each with its keyspace, which is the prefix of the keys of its
 * hashes, its identifier, and the repository that manages it.
 */
final class DataRedisEntitiesPage {

    private final RedisMappingContext mappingContext;

    private final RepositoriesPage repositories;

    DataRedisEntitiesPage(RedisMappingContext mappingContext, RepositoriesPage repositories) {
        this.mappingContext = mappingContext;
        this.repositories = repositories;
    }

    TablePage page() {
        return TablePage.builder()
                .id("entities")
                .title("Entities")
                .icon("table-2")
                .columns("Entity", "Keyspace", "Identifier", "Repository")
                .rows(this::rows)
                .build();
    }

    int count() {
        return this.mappingContext.getPersistentEntities().size();
    }

    private List<TableRow> rows() {
        Map<Class<?>, Class<?>> repositoriesByEntity = this.repositories.byEntity();
        List<RedisPersistentEntity<?>> entities = new ArrayList<>(this.mappingContext.getPersistentEntities());
        entities.sort(Comparator.comparing(entity -> ClassUtils.getShortName(entity.getType()), String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (RedisPersistentEntity<?> entity : entities) {
            RedisPersistentProperty id = entity.getIdProperty();
            Class<?> repository = repositoriesByEntity.get(entity.getType());
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", entity.getType().getName()));
            String timeToLive = timeToLive(entity);
            if (!timeToLive.isEmpty()) {
                details.add(InfoItem.builder().label("Time to live").value(timeToLive).build());
            }
            List<String> properties = new ArrayList<>();
            entity.doWithAll(property -> properties.add("%s (%s)%s".formatted(property.getName(),
                    ClassUtils.getShortName(property.getActualType()), property.isAnnotationPresent(Indexed.class) ? ", indexed" : "")));
            if (!properties.isEmpty()) {
                details.add(InfoItem.code("Properties", properties));
            }
            String keyspace = entity.getKeySpace();
            rows.add(TableRow.builder()
                    .id(entity.getType().getName())
                    .cells(ClassUtils.getShortName(entity.getType()), keyspace, (id != null) ? id.getName() : "",
                            (repository != null) ? ClassUtils.getShortName(repository) : "")
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * How long the hashes of an entity are kept: the time set on its annotation, or the
     * property that holds it for each hash.
     */
    private static String timeToLive(RedisPersistentEntity<?> entity) {
        RedisPersistentProperty property = entity.getExplicitTimeToLiveProperty();
        if (property != null) {
            return "The value of '%s'".formatted(property.getName());
        }
        RedisHash hash = AnnotatedElementUtils.findMergedAnnotation(entity.getType(), RedisHash.class);
        return (hash != null && hash.timeToLive() > 0) ? hash.timeToLive() + " seconds" : "";
    }

}
