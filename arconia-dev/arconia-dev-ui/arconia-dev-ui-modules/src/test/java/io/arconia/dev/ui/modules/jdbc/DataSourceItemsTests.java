package io.arconia.dev.ui.modules.jdbc;

import java.lang.reflect.Proxy;
import java.util.List;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;

import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import io.arconia.dev.ui.api.InfoItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DataSourceItems}.
 */
class DataSourceItemsTests {

    private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

    private final DataSourceItems dataSources = new DataSourceItems(beanFactory);

    @Test
    void connectionIsToldAsSpringBootResolvedItWithoutItsPassword() {
        beanFactory.registerSingleton("jdbcConnectionDetails", connectionDetails("jdbc:postgresql://localhost:54321/shop", "shop", "s3cret"));
        beanFactory.registerSingleton("dataSource", new SimpleDriverDataSource());

        assertThat(dataSources.items()).containsExactly(
                InfoItem.of("Database", "PostgreSQL"),
                InfoItem.builder().label("URL").value("jdbc:postgresql://localhost:54321/shop").code(true).build(),
                InfoItem.builder().label("User").value("shop").code(true).build(),
                InfoItem.builder().label("Data source").value("SimpleDriverDataSource").code(true).build());
        assertThat(dataSources.items().toString()).doesNotContain("s3cret");
    }

    /**
     * The card shows the kind of pool. It doesn't show how many connections are in use,
     * because that changes all the time.
     */
    @Test
    void poolIsToldByWhatItIs() {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setMaximumPoolSize(12);
        beanFactory.registerSingleton("dataSource", dataSource);

        assertThat(dataSources.items()).containsExactly(
                InfoItem.of("Connection pool", "HikariCP"));
    }

    @Test
    void wrappedDataSourceIsToldByWhatIsWrapped() {
        ProxyFactory proxyFactory = new ProxyFactory(new SimpleDriverDataSource());
        proxyFactory.setInterfaces(DataSource.class);
        beanFactory.registerSingleton("dataSource", proxyFactory.getProxy());

        assertThat(dataSources.items()).containsExactly(
                InfoItem.builder().label("Data source").value("SimpleDriverDataSource").code(true).build());
    }

    @Test
    void dataSourceThatCannotBeToldIsLeftOut() {
        DataSource proxy = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { DataSource.class },
                (instance, method, arguments) -> null);
        beanFactory.registerSingleton("dataSource", proxy);

        assertThat(dataSources.items()).isEmpty();
    }

    @Test
    void severalDataSourcesAreToldApartByName() {
        beanFactory.registerSingleton("ordersDataSource", new SimpleDriverDataSource());
        beanFactory.registerSingleton("archiveDataSource", new SimpleDriverDataSource());

        assertThat(dataSources.items()).extracting(item -> item.getLabel())
                .containsExactly("Data source of archiveDataSource", "Data source of ordersDataSource");
    }

    /**
     * The connection details Spring Boot resolved apply to one data source at most, without
     * saying which one. With several data sources, each shows its own URL, without the password
     * it may contain.
     */
    @Test
    void severalDataSourcesTellTheirOwnUrl() {
        beanFactory.registerSingleton("jdbcConnectionDetails", connectionDetails("jdbc:postgresql://localhost:54321/shop", "shop", "s3cret"));
        HikariDataSource orders = new HikariDataSource();
        orders.setJdbcUrl("jdbc:postgresql://localhost:54321/shop");
        SimpleDriverDataSource archive = new SimpleDriverDataSource();
        archive.setUrl("jdbc:mysql://archive:s3cret@localhost:3306/archive");
        beanFactory.registerSingleton("ordersDataSource", orders);
        beanFactory.registerSingleton("archiveDataSource", archive);

        assertThat(dataSources.items()).containsExactly(
                InfoItem.builder().label("URL of archiveDataSource").value("jdbc:mysql://archive:******@localhost:3306/archive").code(true).build(),
                InfoItem.builder().label("Data source of archiveDataSource").value("SimpleDriverDataSource").code(true).build(),
                InfoItem.builder().label("URL of ordersDataSource").value("jdbc:postgresql://localhost:54321/shop").code(true).build(),
                InfoItem.of("Connection pool of ordersDataSource", "HikariCP"));
    }

    /**
     * A data source that the application defines itself has no connection details resolved
     * by Spring Boot, so it also shows its own URL.
     */
    @Test
    void dataSourceWithoutWhatSpringBootResolvedTellsItsOwnUrl() {
        SimpleDriverDataSource dataSource = new SimpleDriverDataSource();
        dataSource.setUrl("jdbc:h2:mem:shop");
        beanFactory.registerSingleton("dataSource", dataSource);

        assertThat(dataSources.items()).containsExactly(
                InfoItem.builder().label("URL").value("jdbc:h2:mem:shop").code(true).build(),
                InfoItem.builder().label("Data source").value("SimpleDriverDataSource").code(true).build());
    }

    @Test
    void severalConnectionsAreNotGuessedBetween() {
        beanFactory.registerSingleton("first", connectionDetails("jdbc:h2:mem:first", "sa", ""));
        beanFactory.registerSingleton("second", connectionDetails("jdbc:h2:mem:second", "sa", ""));

        assertThat(dataSources.items()).isEmpty();
    }

    @Test
    void applicationWithoutAnyOfItHasNoItems() {
        assertThat(dataSources.items()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "jdbc:postgresql://localhost:5432/shop | jdbc:postgresql://localhost:5432/shop",
            "jdbc:postgresql://localhost/shop?user=shop&password=s3cret&ssl=true | jdbc:postgresql://localhost/shop?user=shop&password=******&ssl=true",
            "jdbc:postgresql://localhost/shop?ssl=true&PASSWORD=s3cret | jdbc:postgresql://localhost/shop?ssl=true&PASSWORD=******",
            "jdbc:mysql://shop:s3cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://shop@localhost:3306/shop | jdbc:mysql://shop@localhost:3306/shop",
            "jdbc:mysql://shop:s3@cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://shop:s3;cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://shop:s3/cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://shop:s3?cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://shop:s3#cret@localhost:3306/shop | jdbc:mysql://shop:******@localhost:3306/shop",
            "jdbc:mysql://one:3306,two:3306/shop?user=shop@local | jdbc:mysql://one:3306,two:3306/shop?user=shop@local",
            "jdbc:postgresql://[::1]:5432/shop?user=shop@local | jdbc:postgresql://[::1]:5432/shop?user=shop@local",
            "jdbc:sqlserver://localhost:1433;user=shop@example.com | jdbc:sqlserver://localhost:1433;user=shop@example.com",
            "jdbc:sqlserver://localhost:1433;databaseName=shop;password=s3cret;encrypt=true | jdbc:sqlserver://localhost:1433;databaseName=shop;password=******;encrypt=true",
            "jdbc:h2:mem:shop;PWD=s3cret | jdbc:h2:mem:shop;PWD=******",
            "jdbc:sqlserver://localhost;trustStore=/certs/ca.jks;trustStorePassword=s3cret | jdbc:sqlserver://localhost;trustStore=/certs/ca.jks;trustStorePassword=******",
            "jdbc:mysql://localhost/shop?sslMode=REQUIRED&clientCertificateKeyStorePassword=s3cret | jdbc:mysql://localhost/shop?sslMode=REQUIRED&clientCertificateKeyStorePassword=******",
            "jdbc:sqlserver://localhost;accessToken=s3cret;encrypt=true | jdbc:sqlserver://localhost;accessToken=******;encrypt=true",
            "jdbc:postgresql://localhost/shop?sslkey=/certs/key.pk8&sslpassphrase=s3cret | jdbc:postgresql://localhost/shop?sslkey=/certs/key.pk8&sslpassphrase=******",
            "jdbc:oracle:thin:@localhost:1521/shop | jdbc:oracle:thin:@localhost:1521/shop",
            "jdbc:oracle:thin:@//localhost:1521/shop | jdbc:oracle:thin:@//localhost:1521/shop",
            "jdbc:oracle:thin:shop/s3cret@//localhost:1521/shop | jdbc:oracle:thin:shop/******@//localhost:1521/shop",
            "jdbc:oracle:thin:shop/s3cret@localhost:1521:shop | jdbc:oracle:thin:shop/******@localhost:1521:shop",
            "jdbc:oracle:thin:shop/s3@cret@localhost:1521/shop | jdbc:oracle:thin:shop/******@localhost:1521/shop",
            "jdbc:oracle:oci:shop/s3cret@shopdb | jdbc:oracle:oci:shop/******@shopdb",
            "jdbc:h2:file:/data/shop;USER=shop@local | jdbc:h2:file:/data/shop;USER=shop@local",
            "jdbc:postgresql://localhost/shop?search=a:b@c | jdbc:postgresql://localhost/shop?search=a:b@c",
            "jdbc:mysql://(host=localhost,port=3306,user=shop,password=s3cret)/shop | jdbc:mysql://(host=localhost,port=3306,user=shop,password=******)/shop",
            "jdbc:mysql://address=(host=localhost)(port=3306)(user=shop)(password=s3cret)/shop | jdbc:mysql://address=(host=localhost)(port=3306)(user=shop)(password=******)/shop",
            "jdbc:postgresql://localhost/shop?user=shop&password=s3,cret | jdbc:postgresql://localhost/shop?user=shop&password=******" })
    void urlIsShownWithoutTheSecretsItCarries(String url, String shown) {
        assertThat(DataSourceItems.withoutSecrets(url)).isEqualTo(shown);
    }

    @Test
    void urlThatIsNotThereIsShownAsNothing() {
        assertThat(DataSourceItems.withoutSecrets(null)).isEmpty();
    }

    private static JdbcConnectionDetails connectionDetails(String url, String username, String password) {
        return new JdbcConnectionDetails() {

            @Override
            public String getJdbcUrl() {
                return url;
            }

            @Override
            public String getUsername() {
                return username;
            }

            @Override
            public String getPassword() {
                return password;
            }

        };
    }

}
