package io.arconia.dev.ui.server.web;

import java.net.URL;
import java.security.CodeSource;

import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * Determines the version of a Java library.
 */
final class LibraryVersion {

    private static final String JAR_SUFFIX = ".jar";

    /**
     * The length of a full Git commit hash.
     */
    private static final int GIT_COMMIT_LENGTH = 40;

    private LibraryVersion() {}

    /**
     * Returns the version of the library that a class comes from: the version its jar
     * declares, or else the version in the name of the jar. Returns {@code null} when neither
     * is available, for example for a class of the application itself.
     */
    static @Nullable String of(Class<?> type) {
        try {
            Package typePackage = type.getPackage();
            String implementationVersion = (typePackage != null) ? typePackage.getImplementationVersion() : null;
            if (StringUtils.hasText(implementationVersion)) {
                return releaseVersion(implementationVersion);
            }
            CodeSource codeSource = type.getProtectionDomain().getCodeSource();
            URL location = (codeSource != null) ? codeSource.getLocation() : null;
            return (location != null) ? versionFromJarName(location.getPath()) : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Returns the release version from a jar's {@code Implementation-Version},
     * dropping the build it comes from when the version names it.
     * <p>
     * Some builds add build metadata such as a VCS revision or CI build
     * number after a slash, e.g. {@code "1.2.3/a1b2c3d"}, and others add the
     * full Git commit after a dash, e.g. {@code "6.3.0-76f6a1e8...c84c66824b"}.
     * This method returns the part before the first slash, without a trailing
     * dash and 40 hexadecimal characters, with whitespace trimmed. A shorter
     * run of hexadecimal characters is kept, since it can be a genuine part of
     * the version, such as a date.
     */
    static String releaseVersion(String implementationVersion) {
        int slash = implementationVersion.indexOf('/');
        String releaseVersion = ((slash > 0) ? implementationVersion.substring(0, slash) : implementationVersion).trim();
        int dash = releaseVersion.length() - GIT_COMMIT_LENGTH - 1;
        if (dash > 0 && releaseVersion.charAt(dash) == '-' && isHexadecimal(releaseVersion.substring(dash + 1))) {
            return releaseVersion.substring(0, dash);
        }
        return releaseVersion;
    }

    private static boolean isHexadecimal(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.digit(text.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Guesses a version from the file name of a jar. Use this as a fallback
     * when the jar's manifest has no {@code Implementation-Version}.
     *
     * <p>{@code path} must point at the jar itself. It must end with
     * {@link #JAR_SUFFIX}, optionally followed by {@code "/"} or {@code "!/"},
     * as in a file path, a {@code file:} URL or a {@code jar:} URL. For nested
     * jars, such as Spring Boot's {@code BOOT-INF/lib}, the innermost jar is
     * used. Any other path, such as a classes directory or an entry inside a
     * jar, returns {@code null}.
     *
     * <p>The version starts at the first {@code '-'} in the file name that is
     * followed by a digit and runs to the end of the name, so qualifiers and
     * classifiers are kept.
     *
     * <p>This is a heuristic. If the artifact name itself contains a dash
     * followed by a digit, the result is wrong: {@code "log4j-1.2-api-2.20.0.jar"}
     * gives {@code "1.2-api-2.20.0"}.
     */
    static @Nullable String versionFromJarName(String path) {
        int end = path.lastIndexOf(JAR_SUFFIX);
        if (end < 0) {
            return null;
        }
        String rest = path.substring(end + JAR_SUFFIX.length());
        if (!rest.isEmpty() && !rest.equals("/") && !rest.equals("!/")) {
            return null;
        }
        String name = path.substring(path.lastIndexOf('/', end) + 1, end);
        for (int dash = name.indexOf('-'); dash >= 0 && dash + 1 < name.length(); dash = name.indexOf('-', dash + 1)) {
            if (Character.isDigit(name.charAt(dash + 1))) {
                return name.substring(dash + 1);
            }
        }
        return null;
    }

}
