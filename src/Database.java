import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Database {
    record Supplier(long id, String name, String inn, String phone, String email) {
        @Override public String toString() { return name + " · " + inn; }
    }

    record Purchase(LocalDate date, String supplier, String item, BigDecimal amount) {}

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(
                System.getenv().getOrDefault("PROCUREMENT_DB_URL", "jdbc:postgresql://localhost:5432/procurement?connectTimeout=5&socketTimeout=10"),
                System.getenv().getOrDefault("PROCUREMENT_DB_USER", "postgres"),
                System.getenv().getOrDefault("PROCUREMENT_DB_PASSWORD", ""));
    }

    List<Supplier> suppliers(String search) throws SQLException {
        String sql = """
                SELECT id, name, inn, phone, email FROM suppliers
                ORDER BY name, id
                """;
        try (var connection = connect(); var statement = connection.prepareStatement(sql)) {
            String query = search.toLowerCase(Locale.ROOT);
            try (var rows = statement.executeQuery()) {
                var suppliers = new ArrayList<Supplier>();
                while (rows.next()) {
                    var supplier = new Supplier(rows.getLong("id"), rows.getString("name"),
                            rows.getString("inn"), rows.getString("phone"), rows.getString("email"));
                    if (supplier.name().toLowerCase(Locale.ROOT).contains(query) || supplier.inn().contains(query)) {
                        suppliers.add(supplier);
                    }
                }
                return suppliers;
            }
        }
    }

    void saveSupplier(Supplier supplier) throws SQLException {
        String sql = supplier.id() == 0
                ? "INSERT INTO suppliers (name, inn, phone, email) VALUES (?, ?, ?, ?)"
                : "UPDATE suppliers SET name = ?, inn = ?, phone = ?, email = ? WHERE id = ?";
        try (var connection = connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, supplier.name());
            statement.setString(2, supplier.inn());
            statement.setString(3, supplier.phone());
            statement.setString(4, supplier.email());
            if (supplier.id() != 0) {
                statement.setLong(5, supplier.id());
            }
            if (statement.executeUpdate() == 0) {
                throw new SQLException("Поставщик уже отсутствует в базе.", "P0002");
            }
        }
    }

    List<Purchase> purchases() throws SQLException {
        String sql = """
                SELECT p.purchased_on, s.name, p.item, p.amount
                FROM purchases p JOIN suppliers s ON s.id = p.supplier_id
                ORDER BY p.purchased_on DESC, p.id DESC
                """;
        try (var connection = connect(); var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            var purchases = new ArrayList<Purchase>();
            while (rows.next()) {
                purchases.add(new Purchase(rows.getObject(1, LocalDate.class), rows.getString(2),
                        rows.getString(3), rows.getBigDecimal(4)));
            }
            return purchases;
        }
    }

    void addPurchase(long supplierId, LocalDate date, String item, BigDecimal amount) throws SQLException {
        String sql = "INSERT INTO purchases (supplier_id, purchased_on, item, amount) VALUES (?, ?, ?, ?)";
        try (var connection = connect(); var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, supplierId);
            statement.setObject(2, date);
            statement.setString(3, item);
            statement.setBigDecimal(4, amount);
            statement.executeUpdate();
        }
    }
}
