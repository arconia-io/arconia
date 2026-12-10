package io.arconia.docling.autoconfigure.devui;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.docling.autoconfigure.DoclingProperties;
import io.arconia.docling.autoconfigure.DoclingServeConnectionDetails;

/**
 * What the Dev UI shows about Docling in the application: the Docling Serve server it talks
 * to, how it authenticates, and a link to the API of that server.
 * <p>
 * Everything is read from the beans of the application each time it is shown, so the server
 * is the one the application really uses, including one that a Dev Service provides. Nothing
 * here calls the server.
 */
final class DoclingDevUi {

    private static final String OPEN_API_PATH = "/docs";

    private final ListableBeanFactory beanFactory;

    DoclingDevUi(ListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    List<CardItem> items() {
        DoclingServeConnectionDetails connectionDetails = beanFactory.getBeanProvider(DoclingServeConnectionDetails.class).getIfAvailable();
        if (connectionDetails == null) {
            return List.of();
        }
        List<CardItem> items = new ArrayList<>();
        URI server = withoutCredentials(connectionDetails.getBaseUrl());
        items.add(InfoItem.code("Server", server.toString()));
        List<String> authentication = authentication(connectionDetails);
        if (!authentication.isEmpty()) {
            items.add(InfoItem.of("Authentication", authentication));
        }
        // A link must be an HTTP or HTTPS URL. A server configured with anything else gets none.
        if (server.getHost() != null && ("http".equalsIgnoreCase(server.getScheme()) || "https".equalsIgnoreCase(server.getScheme()))) {
            items.add(LinkItem.of("OpenAPI", UriComponentsBuilder.fromUri(server).path(OPEN_API_PATH).build().toUriString()));
        }
        return items;
    }

    /**
     * How the application authenticates with the server, without the credentials themselves.
     * It can send an API key and a bearer token at the same time.
     */
    private List<String> authentication(DoclingServeConnectionDetails connectionDetails) {
        List<String> authentication = new ArrayList<>();
        if (StringUtils.hasText(connectionDetails.getApiKey())) {
            authentication.add("API key");
        }
        DoclingProperties properties = beanFactory.getBeanProvider(DoclingProperties.class).getIfAvailable();
        if (properties != null && StringUtils.hasText(properties.getBearerToken())) {
            authentication.add("Bearer token");
        }
        return authentication;
    }

    private static URI withoutCredentials(URI url) {
        return UriComponentsBuilder.fromUri(url).userInfo(null).build().toUri();
    }

}
