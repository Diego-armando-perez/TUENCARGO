package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Las bases creadas por Hibernate llevan la columna de estado como ENUM (H2)
 * o con una restricción CHECK (PostgreSQL) con la lista vigente al momento de
 * crearlas. Al agregar "EN_ADUANA" hay que pasar esa columna a VARCHAR o
 * soltar la restricción; en las bases creadas por Flyway el paso no hace nada.
 */
public class V5__allow_customs_status extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String product = connection.getMetaData().getDatabaseProductName()
                .toUpperCase(Locale.ROOT);
        if (product.contains("H2")) {
            convertEnumColumns(connection);
            dropChecks(connection, "PURCHASE_ORDERS", h2Checks(connection, "PURCHASE_ORDERS"));
            dropChecks(connection, "ORDER_EVENTS", h2Checks(connection, "ORDER_EVENTS"));
        } else if (product.contains("POSTGRESQL")) {
            dropChecks(connection, "purchase_orders",
                    postgresChecks(connection, "purchase_orders"));
            dropChecks(connection, "order_events", postgresChecks(connection, "order_events"));
        }
    }

    private static void convertEnumColumns(Connection connection) throws SQLException {
        String sql = "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.COLUMNS "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND DATA_TYPE = 'ENUM' "
                + "AND COLUMN_NAME = 'STATUS' "
                + "AND TABLE_NAME IN ('PURCHASE_ORDERS','ORDER_EVENTS')";
        List<String> tables = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                tables.add(result.getString(1));
            }
        }
        try (Statement statement = connection.createStatement()) {
            for (String table : tables) {
                statement.execute("ALTER TABLE " + table + " ALTER COLUMN STATUS VARCHAR(30)");
            }
        }
    }

    private static List<String> h2Checks(Connection connection, String table) throws SQLException {
        String sql = "SELECT tc.CONSTRAINT_NAME FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc "
                + "JOIN INFORMATION_SCHEMA.CHECK_CONSTRAINTS cc "
                + "ON cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME "
                + "AND cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA "
                + "WHERE tc.TABLE_SCHEMA = 'PUBLIC' AND tc.TABLE_NAME = ? "
                + "AND tc.CONSTRAINT_TYPE = 'CHECK' AND cc.CHECK_CLAUSE LIKE '%EN_TRANSITO%'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            return readNames(statement);
        }
    }

    private static List<String> postgresChecks(Connection connection, String table)
            throws SQLException {
        String sql = "SELECT c.conname FROM pg_constraint c "
                + "JOIN pg_class t ON t.oid = c.conrelid "
                + "WHERE t.relname = ? AND c.contype = 'c' "
                + "AND pg_get_constraintdef(c.oid) LIKE '%EN_TRANSITO%'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            return readNames(statement);
        }
    }

    private static List<String> readNames(PreparedStatement statement) throws SQLException {
        List<String> names = new ArrayList<>();
        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                names.add(result.getString(1));
            }
        }
        return names;
    }

    private static void dropChecks(Connection connection, String table, List<String> names)
            throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String name : names) {
                statement.execute("ALTER TABLE " + table + " DROP CONSTRAINT \"" + name + "\"");
            }
        }
    }
}
