package io.arconia.dev.ui.modules.data.redis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails.Node;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Spring Data Redis module shows about the Redis server the application is
 * connected to, as Spring Boot resolved it: one server, a cluster, a master with its replicas,
 * or the sentinels that monitor one. Nothing here queries the server, and a password is never
 * shown. The card also shows the client the application connects with, and the version of its
 * library.
 */
final class DataRedisConnectionItems {

    static final String MODE = "Mode";

    /**
     * The clients Spring Data Redis connects with, matched by the start of the name of its
     * connection factory, each with a class used to read its version.
     */
    private static final List<Client> CLIENTS = List.of(new Client("Lettuce", "io.lettuce.core.RedisClient"),
            new Client("Jedis", "redis.clients.jedis.Jedis"));

    private final ObjectProvider<DataRedisConnectionDetails> connectionDetails;

    private final String client;

    private final @Nullable ClassLoader classLoader;

    /**
     * Creates the items for the connection Spring Boot resolved and the connection factory of
     * the application, when it has a single one. The class loader is the application's, and is
     * used to check whether the client library is present.
     */
    DataRedisConnectionItems(ObjectProvider<DataRedisConnectionDetails> connectionDetails, @Nullable RedisConnectionFactory connectionFactory,
            @Nullable ClassLoader classLoader) {
        this.connectionDetails = connectionDetails;
        this.client = client(connectionFactory);
        this.classLoader = classLoader;
    }

    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        DataRedisConnectionDetails details = this.connectionDetails.getIfUnique();
        if (details != null) {
            // How the server is set up comes first, since it explains the lines that follow.
            if (details.getCluster() != null) {
                items.add(InfoItem.of(MODE, "Cluster"));
                items.add(nodes("Cluster nodes", details.getCluster().getNodes()));
            } else if (details.getSentinel() != null) {
                items.add(InfoItem.of(MODE, "Sentinel"));
                items.add(InfoItem.code("Master", details.getSentinel().getMaster()));
                items.add(nodes("Sentinels", details.getSentinel().getNodes()));
                items.add(database(details.getSentinel().getDatabase()));
            } else if (details.getMasterReplica() != null) {
                items.add(InfoItem.of(MODE, "Master and replicas"));
                items.add(nodes("Master and replicas", details.getMasterReplica().getNodes()));
            } else if (details.getStandalone() != null) {
                items.add(InfoItem.of(MODE, "Standalone"));
                items.add(InfoItem.code("Server", details.getStandalone().getHost() + ":" + details.getStandalone().getPort()));
                items.add(database(details.getStandalone().getDatabase()));
            }
            if (StringUtils.hasText(details.getUsername())) {
                items.add(InfoItem.code("User", details.getUsername()));
            }
            if (details.getSslBundle() != null) {
                items.add(InfoItem.builder().label("SSL").value("On").build());
            }
        }
        if (!this.client.isEmpty()) {
            items.add(InfoItem.builder().label("Client").value(this.client).build());
        }
        return items;
    }

    /**
     * The client library, whose version the card shows, when this module knows the client and
     * its classes are present.
     */
    Map<String, Class<?>> libraries() {
        for (Client known : CLIENTS) {
            if (known.name().equals(this.client) && ClassUtils.isPresent(known.type(), this.classLoader)) {
                return Map.of(known.name(), ClassUtils.resolveClassName(known.type(), this.classLoader));
            }
        }
        return Map.of();
    }

    /**
     * The client the application connects to Redis with, or nothing when it cannot be
     * determined.
     */
    private static String client(@Nullable RedisConnectionFactory connectionFactory) {
        if (connectionFactory != null) {
            String factoryName = ClassUtils.getUserClass(connectionFactory).getSimpleName();
            for (Client known : CLIENTS) {
                if (factoryName.startsWith(known.name())) {
                    return known.name();
                }
            }
        }
        return "";
    }

    private static InfoItem nodes(String label, List<Node> nodes) {
        return InfoItem.code(label, nodes.stream().map(node -> node.host() + ":" + node.port()).toList());
    }

    private static InfoItem database(int index) {
        return InfoItem.code("Database index", String.valueOf(index));
    }

    /**
     * A client this module knows.
     *
     * @param name its name, which the name of its connection factory starts with
     * @param type the name of one of its classes, used to read its version
     */
    private record Client(String name, String type) {
    }

}
