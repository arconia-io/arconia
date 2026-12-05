package io.arconia.dev.ui.modules.neo4j;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

import org.neo4j.driver.Driver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.neo4j.autoconfigure.Neo4jConnectionDetails;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Neo4j module shows about the server the application is connected to:
 * its URI as Spring Boot resolved it, and whether the driver encrypts the connection.
 * <p>
 * Nothing here contacts the server, so the card stays quick. A username and password written
 * into the URI are never shown.
 */
final class Neo4jItems {

    private final ObjectProvider<Neo4jConnectionDetails> connectionDetails;

    private final ObjectProvider<Driver> drivers;

    Neo4jItems(ObjectProvider<Neo4jConnectionDetails> connectionDetails, ObjectProvider<Driver> drivers) {
        this.connectionDetails = connectionDetails;
        this.drivers = drivers;
    }

    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        Neo4jConnectionDetails details = connectionDetails.getIfUnique();
        if (details != null) {
            items.add(InfoItem.code("Server", withoutUserInfo(details.getUri())));
        }
        Driver driver = drivers.getIfUnique();
        if (driver != null && driver.isEncrypted()) {
            items.add(InfoItem.builder().label("Encryption").value("On").build());
        }
        return items;
    }

    /**
     * The URI without the user name and password it may carry, which the driver accepts in it.
     */
    static String withoutUserInfo(URI uri) {
        if (uri.getRawUserInfo() == null) {
            return uri.toString();
        }
        try {
            return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), uri.getQuery(), uri.getFragment())
                    .toString();
        } catch (URISyntaxException ex) {
            // The parts come from a URI that was valid already, so this doesn't happen. Showing
            // nothing is safer than showing the secret.
            return "";
        }
    }

}
