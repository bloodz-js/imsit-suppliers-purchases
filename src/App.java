import java.awt.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class App extends JFrame {
    private final Database db = new Database();
    private final JTextField search = new JTextField(22);
    private final DefaultTableModel supplierModel = model("Название", "ИНН", "Телефон", "Электронная почта");
    private final DefaultTableModel purchaseModel = model("Дата", "Поставщик", "Предмет закупки", "Сумма, руб.");
    private final JTable supplierTable = new JTable(supplierModel);
    private final JTable purchaseTable = new JTable(purchaseModel);
    private final JLabel status = new JLabel(" ");
    private List<Database.Supplier> suppliers = List.of();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            var app = new App();
            app.setVisible(true);
            app.runQuery(app::refreshAll);
        });
    }

    private App() {
        super("Поставщики и закупки");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(710, 380));
        setSize(900, 520);
        setLocationRelativeTo(null);

        var root = new JPanel(new BorderLayout(0, 10));
        root.setBorder(BorderFactory.createEmptyBorder(15, 16, 12, 16));
        var title = new JLabel("Поставщики и закупки");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        root.add(title, BorderLayout.NORTH);

        var tabs = new JTabbedPane();
        tabs.addTab("Поставщики", tablePanel(supplierTable,
                new JLabel("Название или ИНН"), search,
                button("Найти", this::refreshSuppliers),
                button("Сбросить", () -> { search.setText(""); refreshSuppliers(); }),
                button("Добавить", () -> editSupplier(null)),
                button("Изменить", this::editSelectedSupplier)));
        tabs.addTab("Закупки", tablePanel(purchaseTable,
                button("Добавить закупку", this::addPurchase),
                button("Обновить", this::refreshPurchases)));
        search.addActionListener(event -> runQuery(this::refreshSuppliers));

        root.add(tabs, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private JPanel tablePanel(JTable table, Component... controls) {
        var panel = new JPanel(new BorderLayout(0, 6));
        var toolbar = new JPanel(new FlowLayout(FlowLayout.LEADING));
        for (var control : controls) {
            toolbar.add(control);
        }
        table.setFillsViewportHeight(true);
        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private JButton button(String label, Query action) {
        var button = new JButton(label);
        button.addActionListener(event -> runQuery(action));
        return button;
    }

    private void refreshAll() throws SQLException {
        refreshSuppliers();
        refreshPurchases();
        status.setText("Поставщиков в списке: " + suppliers.size());
    }

    private void refreshSuppliers() throws SQLException {
        suppliers = db.suppliers(search.getText().strip());
        supplierModel.setRowCount(0);
        for (var supplier : suppliers) {
            supplierModel.addRow(new Object[]{supplier.name(), supplier.inn(), supplier.phone(), supplier.email()});
        }
        status.setText("Поставщиков в списке: " + suppliers.size());
    }

    private void refreshPurchases() throws SQLException {
        var purchases = db.purchases();
        purchaseModel.setRowCount(0);
        for (var purchase : purchases) {
            purchaseModel.addRow(new Object[]{purchase.date(), purchase.supplier(), purchase.item(),
                    purchase.amount().toPlainString().replace('.', ',')});
        }
        status.setText("Закупок в журнале: " + purchases.size());
    }

    private void editSelectedSupplier() throws SQLException {
        int row = supplierTable.getSelectedRow();
        if (row < 0) {
            showMessage("Выберите поставщика в таблице.");
            return;
        }
        editSupplier(suppliers.get(supplierTable.convertRowIndexToModel(row)));
    }

    private void editSupplier(Database.Supplier current) throws SQLException {
        var name = new JTextField(current == null ? "" : current.name(), 24);
        var inn = new JTextField(current == null ? "" : current.inn(), 24);
        var phone = new JTextField(current == null ? "" : current.phone(), 24);
        var email = new JTextField(current == null ? "" : current.email(), 24);
        var form = form("Название *", name, "ИНН *", inn, "Телефон", phone, "Электронная почта", email);

        while (confirm(current == null ? "Новый поставщик" : "Карточка поставщика", form)) {
            String nameValue = name.getText().strip();
            String innValue = inn.getText().strip();
            String phoneValue = phone.getText().strip();
            String emailValue = email.getText().strip();
            if (nameValue.isEmpty() || nameValue.length() > 150 || !innValue.matches("[0-9]{10}|[0-9]{12}")
                    || phoneValue.length() > 40 || emailValue.length() > 120) {
                showMessage("Название: от 1 до 150 символов. ИНН: 10 или 12 цифр.\n"
                        + "Телефон: до 40 символов. Электронная почта: до 120 символов.");
                continue;
            }
            try {
                db.saveSupplier(new Database.Supplier(current == null ? 0 : current.id(),
                        nameValue, innValue, phoneValue, emailValue));
            } catch (SQLException error) {
                if (!"23505".equals(error.getSQLState())) throw error;
                showMessage("Поставщик с таким ИНН уже существует.");
                continue;
            }
            search.setText("");
            refreshAll();
            status.setText("Карточка поставщика сохранена.");
            return;
        }
    }

    private void addPurchase() throws SQLException {
        var available = db.suppliers("");
        if (available.isEmpty()) {
            showMessage("Сначала добавьте поставщика.");
            return;
        }
        var supplier = new JComboBox<>(available.toArray(Database.Supplier[]::new));
        var date = new JTextField(LocalDate.now().toString(), 20);
        var item = new JTextField(24);
        var amount = new JTextField(16);
        var form = form("Поставщик", supplier, "Дата (ГГГГ-ММ-ДД)", date, "Предмет закупки", item, "Сумма, руб.", amount);

        while (confirm("Новая закупка", form)) {
            String itemValue = item.getText().strip();
            String amountValue = amount.getText().strip().replace(',', '.');
            if (itemValue.isEmpty() || itemValue.length() > 200 ||
                    !amountValue.matches("[0-9]{1,10}(\\.[0-9]{1,2})?") ||
                    new BigDecimal(amountValue).signum() <= 0) {
                showMessage("Предмет закупки: от 1 до 200 символов.\n"
                        + "Сумма должна быть положительной, до 10 цифр до запятой и до 2 после.");
                continue;
            }
            LocalDate purchaseDate;
            try {
                purchaseDate = LocalDate.parse(date.getText().strip());
                if (purchaseDate.getYear() < 1 || purchaseDate.getYear() > 9999) {
                    throw new DateTimeParseException("Год вне диапазона", date.getText(), 0);
                }
            } catch (DateTimeParseException error) {
                showMessage("Введите действительную дату в формате ГГГГ-ММ-ДД.");
                continue;
            }
            var selected = (Database.Supplier) supplier.getSelectedItem();
            db.addPurchase(selected.id(), purchaseDate, itemValue, new BigDecimal(amountValue));
            refreshPurchases();
            status.setText("Закупка сохранена.");
            return;
        }
    }

    private static JPanel form(String firstLabel, JComponent first, String secondLabel, JComponent second,
                               String thirdLabel, JComponent third, String fourthLabel, JComponent fourth) {
        var panel = new JPanel(new GridLayout(0, 2, 8, 8));
        addField(panel, firstLabel, first);
        addField(panel, secondLabel, second);
        addField(panel, thirdLabel, third);
        addField(panel, fourthLabel, fourth);
        return panel;
    }

    private static void addField(JPanel panel, String text, JComponent field) {
        var label = new JLabel(text);
        label.setLabelFor(field);
        panel.add(label);
        panel.add(field);
    }

    private boolean confirm(String title, JPanel form) {
        return JOptionPane.showOptionDialog(this, form, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, new String[]{"Сохранить", "Отмена"}, "Сохранить") == 0;
    }

    private void showMessage(String message) {
        JOptionPane.showMessageDialog(this, message, "Поставщики и закупки", JOptionPane.INFORMATION_MESSAGE);
    }

    private void runQuery(Query action) {
        try {
            action.run();
        } catch (SQLException error) {
            String sqlState = error.getSQLState();
            String message = switch (sqlState == null ? "" : sqlState) {
                case "42P01" -> "Таблицы не найдены. Выполните sql/schema.sql в базе приложения.";
                case "28P01", "28000" -> "Проверьте имя пользователя и пароль PostgreSQL.";
                case "3D000" -> "База данных не найдена. Проверьте ее имя.";
                case "23503", "P0002" -> "Поставщик больше недоступен. Обновите список.";
                default -> "Операция не выполнена. Проверьте подключение к PostgreSQL. SQLSTATE: " + sqlState;
            };
            status.setText(message);
            showMessage(message);
        }
    }

    @FunctionalInterface
    private interface Query {
        void run() throws SQLException;
    }
}
