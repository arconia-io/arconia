package io.arconia.dev.ui.modules.jdbc;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.jspecify.annotations.Nullable;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the JDBC module shows about the database the application is connected to:
 * which database it is, its URL and user as Spring Boot resolved them, and the connection pool
 * of each data source. The driver is listed with the versions of the card.
 * <p>
 * Nothing here queries the database, so the card stays quick. A password is never shown,
 * whether it is configured separately or inside the URL.
 */
final class DataSourceItems {

    private static final String MASK = "******";

    private static final String ORACLE_PREFIX = "jdbc:oracle:";

    private static final String SQL_SERVER_PREFIX = "jdbc:sqlserver:";

    private static final Map<DatabaseDriver, String> DATABASES = Map.ofEntries(Map.entry(DatabaseDriver.POSTGRESQL, "PostgreSQL"),
            Map.entry(DatabaseDriver.MYSQL, "MySQL"), Map.entry(DatabaseDriver.MARIADB, "MariaDB"), Map.entry(DatabaseDriver.ORACLE, "Oracle"),
            Map.entry(DatabaseDriver.SQLSERVER, "SQL Server"), Map.entry(DatabaseDriver.DB2, "Db2"), Map.entry(DatabaseDriver.H2, "H2"),
            Map.entry(DatabaseDriver.HSQLDB, "HSQLDB"), Map.entry(DatabaseDriver.SQLITE, "SQLite"));

    /**
     * The connection pools this module knows by name, by data source class.
     */
    private static final Map<String, String> POOLS = Map.of("com.zaxxer.hikari.HikariDataSource", "HikariCP",
            "org.apache.tomcat.jdbc.pool.DataSource", "Tomcat JDBC Pool", "org.apache.commons.dbcp2.BasicDataSource", "Commons DBCP",
            "com.mchange.v2.c3p0.ComboPooledDataSource", "c3p0");

    private static final List<String> URL_GETTERS = List.of("getJdbcUrl", "getUrl");

    /**
     * What the name of a URL parameter contains when its value is a secret, whatever the driver
     * calls it: {@code password}, {@code trustStorePassword}, {@code accessToken}.
     */
    private static final List<String> SECRET_WORDS = List.of("password", "pwd", "secret", "token", "passphrase");

    /**
     * A secret among the settings MySQL accepts in parentheses in place of a host, as in
     * {@code //(host=db,password=secret)/shop} and {@code //address=(host=db)(password=secret)/shop}.
     */
    private static final Pattern SECRET_IN_PARENTHESES = Pattern.compile(
            "(?i)([(,][^=(),]*(?:" + String.join("|", SECRET_WORDS) + ")[^=(),]*=)[^(),]*");

    private final ConfigurableListableBeanFactory beanFactory;

    DataSourceItems(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    /**
     * With one data source, the card shows the connection as Spring Boot resolved it. With
     * several, what Spring Boot resolved applies to one of them at most, without saying which,
     * so each data source shows its own URL when it can provide one.
     */
    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        Map<String, DataSource> dataSources = new TreeMap<>(this.beanFactory.getBeansOfType(DataSource.class, false, false));
        JdbcConnectionDetails resolved = (dataSources.size() <= 1)
                ? this.beanFactory.getBeanProvider(JdbcConnectionDetails.class).getIfUnique() : null;
        if (resolved != null) {
            String database = database(resolved.getJdbcUrl());
            if (database != null) {
                items.add(InfoItem.of("Database", database));
            }
            items.add(InfoItem.code("URL", withoutSecrets(resolved.getJdbcUrl())));
            items.add(InfoItem.code("User", resolved.getUsername()));
        }
        dataSources.forEach((name, dataSource) -> {
            Class<?> type = AopProxyUtils.ultimateTargetClass(dataSource);
            if (Proxy.isProxyClass(type)) {
                return;
            }
            type = ClassUtils.getUserClass(type);
            String suffix = (dataSources.size() == 1) ? "" : " of " + name;
            String url = (resolved != null) ? null : url(dataSource);
            if (url != null) {
                items.add(InfoItem.code("URL" + suffix, withoutSecrets(url)));
            }
            // A connection pool this module knows is shown by its name, as in the versions of
            // the card. Any other data source is shown by its class, which may not be a pool.
            String pool = POOLS.get(type.getName());
            // A pool name is a product name, and a data source name is a class name.
            items.add((pool != null) ? InfoItem.of("Connection pool" + suffix, pool)
                    : InfoItem.code("Data source" + suffix, ClassUtils.getShortName(type)));
        });
        return items;
    }

    /**
     * What the application uses to reach its database, listed with versions on the card: the
     * driver, named after the database Spring Boot recognizes, and the connection pool of each
     * data source, when this module knows it. Each appears once, however many data sources use
     * it.
     */
    Map<String, Class<?>> libraries() {
        ClassLoader classLoader = this.beanFactory.getBeanClassLoader();
        Map<String, Class<?>> libraries = new LinkedHashMap<>();
        JdbcConnectionDetails connectionDetails = this.beanFactory.getBeanProvider(JdbcConnectionDetails.class).getIfUnique();
        if (connectionDetails != null) {
            String driver = connectionDetails.getDriverClassName();
            if (StringUtils.hasText(driver) && ClassUtils.isPresent(driver, classLoader)) {
                String database = database(connectionDetails.getJdbcUrl());
                libraries.put((database != null) ? database + " driver" : "Driver", ClassUtils.resolveClassName(driver, classLoader));
            }
        }
        new TreeMap<>(this.beanFactory.getBeansOfType(DataSource.class, false, false)).values().forEach(dataSource -> {
            Class<?> type = ClassUtils.getUserClass(AopProxyUtils.ultimateTargetClass(dataSource));
            String pool = POOLS.get(type.getName());
            if (pool != null) {
                libraries.putIfAbsent(pool, type);
            }
        });
        return libraries;
    }

    /**
     * The JDBC URL of a data source, when it exposes one the way connection pools and Spring's
     * data sources do, through one of two accessor names.
     */
    private static @Nullable String url(DataSource dataSource) {
        Object target = AopProxyUtils.getSingletonTarget(dataSource);
        Object source = (target != null) ? target : dataSource;
        for (String getter : URL_GETTERS) {
            Method method = ReflectionUtils.findMethod(source.getClass(), getter);
            if (method != null && method.getReturnType() == String.class && Modifier.isPublic(method.getModifiers())) {
                try {
                    return (String) method.invoke(source);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * The name of the database a JDBC URL is for, when Spring Boot recognizes the database from
     * its URL and this module has a name for it.
     */
    private static @Nullable String database(@Nullable String url) {
        return (url != null) ? DATABASES.get(DatabaseDriver.fromJdbcUrl(url)) : null;
    }

    /**
     * A JDBC URL with anything secret removed: the password next to a user name before the
     * host, the secrets among the settings in parentheses, and the values of parameters that
     * hold a secret.
     */
    static String withoutSecrets(@Nullable String url) {
        if (url == null) {
            return "";
        }
        String result = withoutUserInfoPassword(withoutOraclePassword(url));
        result = SECRET_IN_PARENTHESES.matcher(result).replaceAll("$1" + MASK);
        StringBuilder masked = new StringBuilder(result.length());
        int position = 0;
        while (position < result.length()) {
            int separator = indexOfAny(result, position, "?&;");
            int end = (separator < 0) ? result.length() : separator + 1;
            String part = result.substring(position, end);
            int equals = part.indexOf('=');
            if (equals > 0 && isSecret(part.substring(0, equals))) {
                boolean separated = separator >= 0;
                masked.append(part, 0, equals + 1).append(MASK).append(separated ? part.substring(part.length() - 1) : "");
            } else {
                masked.append(part);
            }
            position = end;
        }
        return masked.toString();
    }

    private static boolean isSecret(String parameter) {
        String name = parameter.toLowerCase(Locale.ROOT);
        return SECRET_WORDS.stream().anyMatch(name::contains);
    }

    /**
     * A URL without the password of its user info, as in {@code //user:password@host}. The
     * authority ends at the first {@code /}, {@code ?} or {@code #}, and the last {@code @} in it
     * ends the user info, so a password can contain an {@code @} or a {@code ;}. A password
     * with an unencoded {@code /}, {@code ?} or {@code #} cuts the authority short, leaving
     * something that isn't a port after the colon. Then the URL is masked up to the last
     * {@code @} before its query, which hides too much rather than too little.
     * <p>
     * SQL Server URLs have no user info. Their properties follow the host after a {@code ;},
     * and those can hold an {@code @}, as in {@code ;user=me@example.com}, so for them a
     * {@code ;} also ends the authority.
     */
    private static String withoutUserInfoPassword(String url) {
        int start = url.indexOf("//");
        if (start < 0) {
            return url;
        }
        start += 2;
        boolean sqlServer = url.regionMatches(true, 0, SQL_SERVER_PREFIX, 0, SQL_SERVER_PREFIX.length());
        int end = indexOfAny(url, start, sqlServer ? "/?#;" : "/?#");
        if (end < 0) {
            end = url.length();
        }
        int colon = url.indexOf(':', start);
        if (colon < 0 || colon >= end) {
            return url;
        }
        int at = url.lastIndexOf('@', end - 1);
        if (at >= start) {
            return (colon < at) ? masked(url, colon, at) : url;
        }
        if (isPort(url, colon + 1, end)) {
            return url;
        }
        int query = indexOfAny(url, end + 1, "?#");
        at = url.lastIndexOf('@', ((query < 0) ? url.length() : query) - 1);
        return (at > end) ? masked(url, colon, at) : url;
    }

    private static String masked(String url, int colon, int at) {
        return url.substring(0, colon + 1) + MASK + url.substring(at);
    }

    private static boolean isPort(String text, int from, int to) {
        for (int index = from; index < to; index++) {
            if (!Character.isDigit(text.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Oracle is the only database whose URL carries a user name and a password separated by a
     * slash, before the {@code @} that precedes the host or the service: {@code
     * jdbc:oracle:thin:user/password@//host:1521/service}. The rule is not applied to other
     * databases, whose URLs can have a slash before an {@code @} for another reason, such as a
     * file path.
     */
    private static String withoutOraclePassword(String url) {
        if (!url.regionMatches(true, 0, ORACLE_PREFIX, 0, ORACLE_PREFIX.length())) {
            return url;
        }
        int at = url.lastIndexOf('@');
        int slash = url.indexOf('/', ORACLE_PREFIX.length());
        if (slash < 0 || slash > at) {
            return url;
        }
        return url.substring(0, slash + 1) + MASK + url.substring(at);
    }

    private static int indexOfAny(String text, int from, String characters) {
        for (int index = from; index < text.length(); index++) {
            if (characters.indexOf(text.charAt(index)) >= 0) {
                return index;
            }
        }
        return -1;
    }

}
