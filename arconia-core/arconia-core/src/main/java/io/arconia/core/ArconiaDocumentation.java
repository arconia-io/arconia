package io.arconia.core;

import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import io.arconia.core.annotations.Internal;

/**
 * Links to the Arconia documentation, for the version of Arconia the application runs on.
 */
@Internal
public final class ArconiaDocumentation {

    private static final String BASE_URL = "https://docs.arconia.io/arconia/";

    private static final String LATEST = "latest";

    /**
     * The versions the documentation is published for: releases, without a qualifier.
     */
    private static final Pattern RELEASE_VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+");

    private ArconiaDocumentation() {}

    /**
     * The page at the given path in the documentation of the Arconia version the application
     * runs on, such as {@code dev-services/postgresql/}. The documentation of the latest release
     * is used for versions without published documentation, such as snapshots, or when the
     * version can't be determined.
     */
    public static String url(String path) {
        return url(path, ArconiaVersion.getVersion());
    }

    static String url(String path, @Nullable String version) {
        String versionSegment = (version != null && RELEASE_VERSION.matcher(version).matches()) ? version : LATEST;
        return BASE_URL + versionSegment + "/" + path;
    }

}
