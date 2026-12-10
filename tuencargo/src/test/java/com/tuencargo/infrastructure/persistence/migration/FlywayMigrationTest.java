package com.tuencargo.infrastructure.persistence.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayMigrationTest {

    private static final String USER = "sa";
    private static final String PASSWORD = "";

    @Test
    void migraUnaBaseVaciaYRechazaReferenciasHuerfanas() throws Exception {
        String url = "jdbc:h2:mem:flyway-empty;DB_CLOSE_DELAY=-1";
        Flyway flyway = migrate(url, null);
        assertEquals(6, flyway.info().applied().length);

        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD)) {
            assertEquals(9, domainTableCount(connection));
            long userId = insertUser(connection, "vacia@tuencargo.test");
            long rateId = insertRate(connection);
            long quotationId = insertQuotation(connection, userId, rateId);

            assertTrue(insertOrder(connection, "TC-20261209-0001", userId, quotationId) > 0);
            assertThrows(SQLException.class,
                    () -> insertOrder(connection, "TC-20261209-0002", userId, 999L));
            assertThrows(SQLException.class, () -> insertNotification(connection, 999L));
            assertThrows(SQLException.class, () -> insertPreAlert(connection, 999L, "1Z999AA10123456784"));
            assertTrue(insertPreAlert(connection, userId, "1Z999AA10123456784") > 0);
            assertThrows(SQLException.class,
                    () -> insertPreAlert(connection, userId, "1Z999AA10123456784"));
        }
    }

    @Test
    void actualizaUnaBaseExistenteSinPerderDatos() throws Exception {
        String url = "jdbc:h2:mem:flyway-existing;DB_CLOSE_DELAY=-1";
        Flyway baseline = migrate(url, "1");
        assertEquals(1, baseline.info().applied().length);

        long userId;
        long rateId;
        long quotationId;
        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD)) {
            userId = insertUser(connection, "existente@tuencargo.test");
            rateId = insertRate(connection);
            quotationId = insertQuotation(connection, userId, rateId);
        }

        Flyway upgraded = migrate(url, null);
        assertEquals(6, upgraded.info().applied().length);

        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD)) {
            assertEquals(1, count(connection, "users"));
            assertEquals(1, count(connection, "quotations"));
            assertThrows(SQLException.class, () -> insertNotification(connection, 999L));
            assertTrue(insertOrder(connection, "TC-20261209-0003", userId, quotationId) > 0);
            assertEquals(1, count(connection, "purchase_orders"));
            assertTrue(insertPreAlert(connection, userId, "1Z999AA10123456784") > 0);
            assertEquals(1, count(connection, "pre_alerts"));
        }
    }

    @Test
    void habilitaElEstadoEnAduanaSobreUnaBaseCreadaPorHibernate() throws Exception {
        String url = "jdbc:h2:mem:flyway-customs;DB_CLOSE_DELAY=-1";
        Flyway baseline = migrate(url, "4");
        assertEquals(4, baseline.info().applied().length);

        long orderId;
        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD)) {
            long userId = insertUser(connection, "aduanas@tuencargo.test");
            long rateId = insertRate(connection);
            long quotationId = insertQuotation(connection, userId, rateId);
            orderId = insertOrder(connection, "TC-20261209-0004", userId, quotationId);
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE purchase_orders ALTER COLUMN status "
                        + "ENUM('PENDIENTE_PAGO','COMPRADO','EN_BODEGA','EN_TRANSITO',"
                        + "'ENTREGADO','CANCELADO')");
                statement.execute("ALTER TABLE order_events ADD CONSTRAINT ck_legacy_events "
                        + "CHECK (status IN ('PENDIENTE_PAGO','COMPRADO','EN_BODEGA',"
                        + "'EN_TRANSITO','ENTREGADO','CANCELADO'))");
            }
        }

        Flyway upgraded = migrate(url, null);
        assertEquals(6, upgraded.info().applied().length);

        try (Connection connection = DriverManager.getConnection(url, USER, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE purchase_orders SET status = 'EN_ADUANA' "
                    + "WHERE id = " + orderId);
            statement.executeUpdate("INSERT INTO order_events (order_id, status, occurred_at) "
                    + "VALUES (" + orderId + ", 'EN_ADUANA', CURRENT_TIMESTAMP)");
            try (ResultSet result = statement.executeQuery(
                    "SELECT status FROM purchase_orders WHERE id = " + orderId)) {
                assertTrue(result.next());
                assertEquals("EN_ADUANA", result.getString(1));
            }
        }
    }

    private static Flyway migrate(String url, String target) {
        var config = Flyway.configure()
                .dataSource(url, USER, PASSWORD)
                .locations("classpath:db/migration");
        if (target != null) {
            config.target(MigrationVersion.fromVersion(target));
        }
        Flyway flyway = config.load();
        flyway.migrate();
        return flyway;
    }

    private static int domainTableCount(Connection connection) throws SQLException {
        String sql = "SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_schema = 'PUBLIC' AND table_name IN "
                + "('USERS','QUOTATIONS','PURCHASE_ORDERS','ORDER_EVENTS',"
                + "'WAREHOUSE_RATES','NOTIFICATIONS','ORDER_NUMBER_SEQUENCE','PRE_ALERTS',"
                + "'EXCHANGE_RATES')";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }

    private static int count(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getInt(1);
        }
    }

    private static long insertUser(Connection connection, String email) throws SQLException {
        String sql = "INSERT INTO users (full_name, email, password_hash, role, locker_address, "
                + "created_at) VALUES ('Prueba', ?, 'hash', 'USER', NULL, CURRENT_TIMESTAMP)";
        try (PreparedStatement statement = connection.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, email);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long insertRate(Connection connection) throws SQLException {
        String sql = "INSERT INTO warehouse_rates (name, price_per_lb_cop, handling_fee_cop, "
                + "service_fee_percent, tax_percent, active) "
                + "VALUES ('Estandar', 28000, 15000, 10, 19, TRUE)";
        try (PreparedStatement statement = connection.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long insertQuotation(Connection connection, long userId, long rateId)
            throws SQLException {
        String sql = "INSERT INTO quotations (user_id, product_url, store, product_name, "
                + "image_url, price_usd, weight_lb, trm, rate_id, product_cop, freight_cop, "
                + "handling_cop, service_fee_cop, tax_cop, total_cop, created_at, expires_at, "
                + "status) VALUES (?, 'https://amazon.com/dp/X', 'Amazon US', 'Producto', NULL, "
                + "100, 2, 4100, ?, 410000, 56000, 15000, 41000, 91390, 613390, "
                + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'VIGENTE')";
        try (PreparedStatement statement = connection.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, userId);
            statement.setLong(2, rateId);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long insertOrder(Connection connection, String number, long userId,
                                    long quotationId) throws SQLException {
        String sql = "INSERT INTO purchase_orders (order_number, user_id, customer_email, "
                + "quotation_id, product_name, store, total_cop, status, created_at, updated_at) "
                + "VALUES (?, ?, 'cliente@tuencargo.test', ?, 'Producto', 'Amazon US', 613390, "
                + "'PENDIENTE_PAGO', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)";
        try (PreparedStatement statement = connection.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, number);
            statement.setLong(2, userId);
            statement.setLong(3, quotationId);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static void insertNotification(Connection connection, long userId) throws SQLException {
        String sql = "INSERT INTO notifications (user_id, recipient_email, subject, body, "
                + "category, created_at) VALUES (?, 'x@tuencargo.test', 'Asunto', 'Cuerpo', "
                + "'PEDIDO', CURRENT_TIMESTAMP)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.executeUpdate();
        }
    }

    private static long insertPreAlert(Connection connection, long userId, String tracking)
            throws SQLException {
        String sql = "INSERT INTO pre_alerts (user_id, tracking_number, carrier, store, "
                + "description, declared_value_usd, weight_lb, estimated_arrival, status, "
                + "created_at) VALUES (?, ?, 'UPS', 'Amazon US', 'Audifonos', 100.00, 2.0, "
                + "DATE '2026-12-20', 'PENDIENTE', CURRENT_TIMESTAMP)";
        try (PreparedStatement statement = connection.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, userId);
            statement.setString(2, tracking);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long generatedKey(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new SQLException("La base no devolvió la llave generada");
            }
            return keys.getLong(1);
        }
    }
}
