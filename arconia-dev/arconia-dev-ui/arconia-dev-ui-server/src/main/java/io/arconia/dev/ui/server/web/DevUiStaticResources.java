package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.context.request.ServletWebRequest;

/**
 * Serves the static resources of the Dev UI from the class path: its own files and the files
 * of the frontend libraries, which each library ships in its jar.
 */
final class DevUiStaticResources {

    /**
     * The path of the files of the Dev UI itself, relative to the path of the Dev UI.
     */
    static final String PATH = "/static/";

    /**
     * The path of the files of the frontend libraries, relative to the path of the Dev UI.
     * Each library stores its files under this path in its jar, and its import map uses it.
     */
    static final String LIBRARIES_PATH = "/_static/";

    /**
     * The class path location of the libraries. Each library stores its files in its jar
     * under the same path they are served at.
     */
    static final String LIBRARIES_LOCATION = "META-INF/resources";

    /**
     * The file extensions that can be served. Anything else gets a "not found" response.
     */
    private static final Set<String> EXTENSIONS = Set.of("css", "js", "json", "png", "svg", "ttf", "woff", "woff2");

    /**
     * The files of a library never change, because their path includes the version of the
     * library. The browser can cache them for good.
     */
    private static final CacheControl KEEP = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    /**
     * The files of the Dev UI itself are revalidated on every request. The browser asks
     * whether its copy is still current, and the file is sent again only when it isn't.
     */
    private static final CacheControl CHECK = CacheControl.noCache();

    private DevUiStaticResources() {}

    /**
     * Writes the resource at the given path, relative to the path of the Dev UI.
     */
    static void write(String path, HttpServletRequest request, HttpServletResponse response) throws IOException {
        MediaType contentType = contentType(path);
        if (contentType == null || isTraversal(path)) {
            DevUiResponses.writeStatus(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            return;
        }

        ClassPathResource resource = path.startsWith(LIBRARIES_PATH)
                ? new ClassPathResource(LIBRARIES_LOCATION + path)
                : new ClassPathResource(path.substring(1), DevUiStaticResources.class);
        if (!resource.exists()) {
            DevUiResponses.writeStatus(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            return;
        }

        boolean library = path.startsWith(LIBRARIES_PATH);
        response.setHeader(HttpHeaders.CACHE_CONTROL, (library ? KEEP : CHECK).getHeaderValue());
        String eTag = library ? null : eTag(resource);
        // Spring responds with "not modified" when the browser already has the file with this tag.
        if (eTag != null && new ServletWebRequest(request, response).checkNotModified(eTag)) {
            return;
        }
        response.setContentType(contentType.toString());
        try (InputStream inputStream = resource.getInputStream()) {
            inputStream.transferTo(response.getOutputStream());
        }
    }

    private static @Nullable MediaType contentType(String path) {
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        int extensionIndex = fileName.lastIndexOf('.');
        if (extensionIndex < 1 || !EXTENSIONS.contains(fileName.substring(extensionIndex + 1))) {
            return null;
        }
        return MediaTypeFactory.getMediaType(fileName)
                .map(type -> "text".equals(type.getType()) ? new MediaType(type, StandardCharsets.UTF_8) : type)
                .orElse(null);
    }

    private static boolean isTraversal(String path) {
        return path.contains("..") || path.contains("\\");
    }

    /**
     * The entity tag ({@code ETag}) of a file, which lets the browser tell the server which
     * version of the file it has. It is built from the last modified time and the length of
     * the file, both available without reading it. If they can't be read, the file has no
     * tag and is sent every time.
     */
    private static @Nullable String eTag(ClassPathResource resource) {
        try {
            return "\"%x-%x\"".formatted(resource.lastModified(), resource.contentLength());
        } catch (IOException ex) {
            return null;
        }
    }

}
