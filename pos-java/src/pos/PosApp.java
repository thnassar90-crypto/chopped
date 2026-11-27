package pos;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** الواجهة الرئيسية لبرنامج نقاط البيع (الكاشير) */
public class PosApp extends JFrame {
    static final Font FONT = new Font(Font.DIALOG, Font.PLAIN, 15);
    static final Font FONT_BOLD = new Font(Font.DIALOG, Font.BOLD, 16);
    static final Font FONT_BIG = new Font(Font.DIALOG, Font.BOLD, 28);
    static final Color BROWN = new Color(0x5C2D0E);
    static final Color CREAM = new Color(0xF5F0E8);
    static final Color GREEN = new Color(0x2E7D32);
    static final Color RED = new Color(0xC62828);
    static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DataStore store;
    private final List<CartItem> cart = new ArrayList<>();
    private final CartModel cartModel = new CartModel();
    private final JTable cartTable = new JTable(cartModel);

    private final JTextField barcodeField = new JTextField();
    private final JTextField searchField = new JTextField();
    private final JPanel productGrid = new JPanel(new GridLayout(0, 3, 8, 8));
    private final JComboBox<String> categoryBox = new JComboBox<>();
    private final JSpinner discountSpinner = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 100.0, 1.0));

    private final JLabel subtotalLbl = new JLabel();
    private final JLabel discountLbl = new JLabel();
    private final JLabel taxLbl = new JLabel();
    private final JLabel totalLbl = new JLabel();
    private final JLabel clockLbl = new JLabel();
    private final JLabel headerLbl = new JLabel();

    public PosApp(DataStore store) {
        super("نقاط البيع - الكاشير");
        this.store = store;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 780);
        setMinimumSize(new Dimension(1000, 650));
        setLocationRelativeTo(null);
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        setJMenuBar(buildMenu());
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        root.setBackground(CREAM);
        root.add(buildHeader(), BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildProductsPanel(), buildCartPanel());
        split.setResizeWeight(0.55);
        split.setBorder(null);
        root.add(split, BorderLayout.CENTER);
        setContentPane(root);
        root.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        bindKeys();
        refreshCategories();
        refreshProducts();
        refreshTotals();
        new Timer(1000, e -> clockLbl.setText(LocalDateTime.now().format(DT))).start();
        SwingUtilities.invokeLater(barcodeField::requestFocusInWindow);
    }

    String cur() { return store.getSetting("currency"); }
    String money(double v) { return String.format("%.2f %s", v, cur()); }

    // ================= بناء الواجهة =================
    private JMenuBar buildMenu() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("ملف");
        file.add(item("الإعدادات", e -> openSettings()));
        file.addSeparator();
        file.add(item("خروج", e -> System.exit(0)));
        JMenu products = new JMenu("المنتجات");
        products.add(item("إدارة المنتجات والمخزون", e -> openProductManager()));
        JMenu reports = new JMenu("التقارير");
        reports.add(item("تقرير مبيعات اليوم", e -> openDailyReport()));
        reports.add(item("سجل الفواتير", e -> openInvoiceHistory()));
        for (JMenu m : new JMenu[]{file, products, reports}) { m.setFont(FONT); bar.add(m); }
        bar.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return bar;
    }

    private JMenuItem item(String text, java.awt.event.ActionListener l) {
        JMenuItem i = new JMenuItem(text);
        i.setFont(FONT);
        i.addActionListener(l);
        return i;
    }

    private JPanel buildHeader() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BROWN);
        p.setBorder(new EmptyBorder(10, 16, 10, 16));
        headerLbl.setFont(new Font(Font.DIALOG, Font.BOLD, 22));
        headerLbl.setForeground(Color.WHITE);
        clockLbl.setFont(FONT_BOLD);
        clockLbl.setForeground(Color.WHITE);
        updateHeader();
        p.add(headerLbl, BorderLayout.LINE_START);
        p.add(clockLbl, BorderLayout.LINE_END);
        return p;
    }

    private void updateHeader() {
        headerLbl.setText(store.getSetting("storeName") + "  |  " + store.getSetting("cashier"));
    }

    private JPanel buildProductsPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setOpaque(false);

        JPanel top = new JPanel(new GridLayout(3, 2, 6, 6));
        top.setOpaque(false);
        top.add(label("الباركود / الرمز (Enter):"));
        barcodeField.setFont(FONT_BOLD);
        barcodeField.addActionListener(e -> addByCode());
        top.add(barcodeField);
        top.add(label("بحث بالاسم:"));
        searchField.setFont(FONT);
        searchField.getDocument().addDocumentListener(new SimpleDocListener(this::refreshProducts));
        top.add(searchField);
        top.add(label("التصنيف:"));
        categoryBox.setFont(FONT);
        categoryBox.addActionListener(e -> refreshProducts());
        top.add(categoryBox);
        p.add(top, BorderLayout.NORTH);

        productGrid.setOpaque(false);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(productGrid, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(wrap);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setBorder(titled("المنتجات"));
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildCartPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setOpaque(false);

        cartTable.setFont(FONT);
        cartTable.setRowHeight(30);
        cartTable.getTableHeader().setFont(FONT_BOLD);
        cartTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(SwingConstants.CENTER);
        for (int i = 1; i < 4; i++) cartTable.getColumnModel().getColumn(i).setCellRenderer(center);
        cartTable.getColumnModel().getColumn(0).setPreferredWidth(240);
        JScrollPane sp = new JScrollPane(cartTable);
        sp.setBorder(titled("سلة المشتريات"));
        p.add(sp, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(6, 6));
        south.setOpaque(false);

        JPanel cartBtns = new JPanel(new GridLayout(1, 5, 6, 6));
        cartBtns.setOpaque(false);
        cartBtns.add(button("+ كمية", null, e -> changeQty(1)));
        cartBtns.add(button("- كمية", null, e -> changeQty(-1)));
        cartBtns.add(button("تعديل الكمية", null, e -> setQty()));
        cartBtns.add(button("حذف البند", null, e -> removeSelected()));
        cartBtns.add(button("إلغاء الفاتورة", RED, e -> clearCart(true)));
        south.add(cartBtns, BorderLayout.NORTH);

        JPanel totals = new JPanel(new GridLayout(5, 2, 4, 4));
        totals.setBorder(titled("الإجمالي"));
        totals.setBackground(Color.WHITE);
        totals.add(label("المجموع الفرعي:")); totals.add(styled(subtotalLbl));
        JPanel disc = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        disc.setOpaque(false);
        disc.add(label("خصم %"));
        discountSpinner.setFont(FONT);
        ((JSpinner.DefaultEditor) discountSpinner.getEditor()).getTextField().setColumns(4);
        discountSpinner.addChangeListener(e -> refreshTotals());
        disc.add(discountSpinner);
        totals.add(disc); totals.add(styled(discountLbl));
        totals.add(label("الضريبة:")); totals.add(styled(taxLbl));
        JLabel tl = label("الإجمالي النهائي:");
        tl.setFont(FONT_BIG);
        totals.add(tl);
        totalLbl.setFont(FONT_BIG);
        totalLbl.setForeground(GREEN);
        totals.add(totalLbl);
        totals.add(new JLabel());
        totals.add(new JLabel());
        south.add(totals, BorderLayout.CENTER);

        JPanel pay = new JPanel(new GridLayout(1, 2, 8, 8));
        pay.setOpaque(false);
        JButton cash = button("دفع نقداً (F12)", GREEN, e -> checkout("نقداً"));
        JButton card = button("دفع بالبطاقة (F11)", BROWN, e -> checkout("بطاقة"));
        cash.setPreferredSize(new Dimension(0, 60));
        cash.setFont(new Font(Font.DIALOG, Font.BOLD, 20));
        card.setFont(new Font(Font.DIALOG, Font.BOLD, 20));
        pay.add(cash); pay.add(card);
        south.add(pay, BorderLayout.SOUTH);

        p.add(south, BorderLayout.SOUTH);
        return p;
    }

    private void bindKeys() {
        JRootPane rp = getRootPane();
        bind(rp, KeyEvent.VK_F12, "cash", () -> checkout("نقداً"));
        bind(rp, KeyEvent.VK_F11, "card", () -> checkout("بطاقة"));
        bind(rp, KeyEvent.VK_DELETE, "del", this::removeSelected);
        bind(rp, KeyEvent.VK_F2, "focusBarcode", barcodeField::requestFocusInWindow);
    }

    private void bind(JComponent c, int key, String name, Runnable r) {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        c.getActionMap().put(name, new AbstractAction() {
            public void actionPerformed(ActionEvent e) { r.run(); }
        });
    }

    // ================= أدوات واجهة =================
    static JLabel label(String t) {
        JLabel l = new JLabel(t);
        l.setFont(FONT_BOLD);
        return l;
    }

    private static JLabel styled(JLabel l) {
        l.setFont(FONT_BOLD);
        return l;
    }

    static JButton button(String text, Color bg, java.awt.event.ActionListener l) {
        JButton b = new JButton(text);
        b.setFont(FONT_BOLD);
        b.setFocusable(false);
        if (bg != null) {
            b.setBackground(bg);
            b.setForeground(Color.WHITE);
            b.setOpaque(true);
            b.setBorderPainted(false);
        }
        b.addActionListener(l);
        return b;
    }

    static TitledBorder titled(String t) {
        TitledBorder b = BorderFactory.createTitledBorder(t);
        b.setTitleFont(FONT_BOLD);
        b.setTitleJustification(TitledBorder.RIGHT);
        return b;
    }

    // ================= المنتجات =================
    void refreshCategories() {
        Object sel = categoryBox.getSelectedItem();
        categoryBox.removeAllItems();
        categoryBox.addItem("الكل");
        for (String c : store.getCategories()) categoryBox.addItem(c);
        if (sel != null) categoryBox.setSelectedItem(sel);
    }

    void refreshProducts() {
        productGrid.removeAll();
        String q = searchField.getText().trim().toLowerCase();
        String cat = (String) categoryBox.getSelectedItem();
        for (Product p : store.getProducts()) {
            if (cat != null && !cat.equals("الكل") && !cat.equals(p.getCategory())) continue;
            if (!q.isEmpty() && !p.getName().toLowerCase().contains(q) && !p.getCode().contains(q)) continue;
            JButton b = new JButton("<html><div style='text-align:center'><b>" + escape(p.getName())
                    + "</b><br>" + String.format("%.2f", p.getPrice()) + " " + escape(cur())
                    + "<br><small>المخزون: " + p.getStock() + "</small></div></html>");
            b.setFont(FONT);
            b.setFocusable(false);
            b.setPreferredSize(new Dimension(150, 90));
            b.setBackground(p.getStock() > 0 ? Color.WHITE : new Color(0xFFCDD2));
            b.addActionListener(e -> addToCart(p, 1));
            productGrid.add(b);
        }
        productGrid.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        productGrid.revalidate();
        productGrid.repaint();
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void addByCode() {
        String code = barcodeField.getText().trim();
        if (code.isEmpty()) return;
        int qty = 1;
        // دعم صيغة "3*1001" لإضافة كمية مباشرة
        int star = code.indexOf('*');
        if (star > 0) {
            try { qty = Integer.parseInt(code.substring(0, star).trim()); } catch (NumberFormatException ignored) { }
            code = code.substring(star + 1).trim();
        }
        Product p = store.findProduct(code);
        if (p == null) {
            Toolkit.getDefaultToolkit().beep();
            JOptionPane.showMessageDialog(this, "لا يوجد منتج بالرمز: " + code, "غير موجود", JOptionPane.WARNING_MESSAGE);
        } else addToCart(p, Math.max(1, qty));
        barcodeField.setText("");
        barcodeField.requestFocusInWindow();
    }

    // ================= السلة =================
    private int qtyInCart(Product p) {
        for (CartItem c : cart) if (c.getProduct() == p) return c.getQuantity();
        return 0;
    }

    private void addToCart(Product p, int qty) {
        if (qtyInCart(p) + qty > p.getStock()) {
            int r = JOptionPane.showConfirmDialog(this,
                    "الكمية المطلوبة أكبر من المخزون المتوفر (" + p.getStock() + "). متابعة؟",
                    "تنبيه المخزون", JOptionPane.YES_NO_OPTION);
            if (r != JOptionPane.YES_OPTION) return;
        }
        int row = -1;
        for (int i = 0; i < cart.size(); i++) {
            if (cart.get(i).getProduct() == p) {
                cart.get(i).setQuantity(cart.get(i).getQuantity() + qty);
                row = i;
                break;
            }
        }
        if (row < 0) { cart.add(new CartItem(p, qty)); row = cart.size() - 1; }
        cartModel.fireTableDataChanged();
        cartTable.setRowSelectionInterval(row, row);
        refreshTotals();
    }

    private CartItem selected() {
        int r = cartTable.getSelectedRow();
        return r >= 0 && r < cart.size() ? cart.get(r) : null;
    }

    private void changeQty(int delta) {
        CartItem c = selected();
        if (c == null) return;
        int r = cartTable.getSelectedRow();
        int q = c.getQuantity() + delta;
        if (q <= 0) { cart.remove(c); r = -1; } else c.setQuantity(q);
        cartModel.fireTableDataChanged();
        if (r >= 0) cartTable.setRowSelectionInterval(r, r);
        refreshTotals();
    }

    private void setQty() {
        CartItem c = selected();
        if (c == null) return;
        String s = JOptionPane.showInputDialog(this, "الكمية الجديدة:", c.getQuantity());
        if (s == null) return;
        try {
            int q = Integer.parseInt(s.trim());
            if (q <= 0) cart.remove(c); else c.setQuantity(q);
            cartModel.fireTableDataChanged();
            refreshTotals();
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "أدخل رقماً صحيحاً");
        }
    }

    private void removeSelected() {
        CartItem c = selected();
        if (c == null) return;
        cart.remove(c);
        cartModel.fireTableDataChanged();
        refreshTotals();
    }

    private void clearCart(boolean ask) {
        if (cart.isEmpty()) return;
        if (ask && JOptionPane.showConfirmDialog(this, "إلغاء الفاتورة الحالية؟", "تأكيد",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        cart.clear();
        discountSpinner.setValue(0.0);
        cartModel.fireTableDataChanged();
        refreshTotals();
    }

    // ================= الحسابات =================
    double subtotal() {
        double s = 0;
        for (CartItem c : cart) s += c.getTotal();
        return round(s);
    }
    double discount() { return round(subtotal() * (Double) discountSpinner.getValue() / 100.0); }
    double tax() { return round((subtotal() - discount()) * store.getTaxRate() / 100.0); }
    double total() { return round(subtotal() - discount() + tax()); }
    static double round(double v) { return Math.round(v * 100.0) / 100.0; }

    private void refreshTotals() {
        subtotalLbl.setText(money(subtotal()));
        discountLbl.setText("- " + money(discount()));
        taxLbl.setText(money(tax()) + "  (" + store.getTaxRate() + "%)");
        totalLbl.setText(money(total()));
    }

    // ================= الدفع =================
    private void checkout(String method) {
        if (cart.isEmpty()) {
            JOptionPane.showMessageDialog(this, "السلة فارغة");
            return;
        }
        double total = total();
        double paid = total;
        if (method.equals("نقداً")) {
            Double p = PaymentDialog.ask(this, total, cur());
            if (p == null) return;
            paid = p;
        } else if (JOptionPane.showConfirmDialog(this, "تأكيد الدفع بالبطاقة بمبلغ " + money(total) + "؟",
                "دفع بالبطاقة", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;

        Sale sale = new Sale(store.nextInvoiceNo(), LocalDateTime.now(), subtotal(), discount(), tax(),
                total, paid, round(paid - total), method, store.getSetting("cashier"));
        for (CartItem c : cart) {
            Product p = c.getProduct();
            sale.lines.add(new Sale.Line(p.getCode(), p.getName(), c.getQuantity(), p.getPrice()));
            p.setStock(p.getStock() - c.getQuantity());
        }
        try {
            store.appendSale(sale);
            store.saveProducts();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "خطأ في حفظ الفاتورة: " + ex.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
        }
        clearCart(false);
        refreshProducts();
        ReceiptDialog.show(this, store, sale);
        barcodeField.requestFocusInWindow();
    }

    // ================= النوافذ =================
    private void openProductManager() {
        new ProductManagerDialog(this, store).setVisible(true);
        refreshCategories();
        refreshProducts();
        cartModel.fireTableDataChanged();
        refreshTotals();
    }

    private void openSettings() {
        JTextField name = new JTextField(store.getSetting("storeName"));
        JTextField cashier = new JTextField(store.getSetting("cashier"));
        JTextField currency = new JTextField(store.getSetting("currency"));
        JTextField tax = new JTextField(store.getSetting("taxRate"));
        JPanel p = new JPanel(new GridLayout(4, 2, 6, 6));
        p.add(label("اسم المتجر:")); p.add(name);
        p.add(label("اسم الكاشير:")); p.add(cashier);
        p.add(label("العملة:")); p.add(currency);
        p.add(label("نسبة الضريبة %:")); p.add(tax);
        p.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        if (JOptionPane.showConfirmDialog(this, p, "الإعدادات", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Double.parseDouble(tax.getText().trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "نسبة الضريبة غير صحيحة");
            return;
        }
        store.setSetting("storeName", name.getText().trim());
        store.setSetting("cashier", cashier.getText().trim());
        store.setSetting("currency", currency.getText().trim());
        store.setSetting("taxRate", tax.getText().trim());
        try { store.saveSettings(); } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "تعذر حفظ الإعدادات: " + ex.getMessage());
        }
        updateHeader();
        refreshProducts();
        cartModel.fireTableDataChanged();
        refreshTotals();
    }

    private void openDailyReport() {
        String in = JOptionPane.showInputDialog(this, "التاريخ (yyyy-MM-dd):", LocalDate.now().toString());
        if (in == null) return;
        LocalDate day;
        try { day = LocalDate.parse(in.trim()); } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, "صيغة التاريخ غير صحيحة");
            return;
        }
        ReceiptDialog.showText(this, "تقرير المبيعات " + day, Reports.daily(store, day));
    }

    private void openInvoiceHistory() {
        new InvoiceHistoryDialog(this, store).setVisible(true);
    }

    // ================= نموذج جدول السلة =================
    private class CartModel extends AbstractTableModel {
        final String[] cols = {"المنتج", "السعر", "الكمية", "الإجمالي"};
        public int getRowCount() { return cart.size(); }
        public int getColumnCount() { return cols.length; }
        public String getColumnName(int c) { return cols[c]; }
        public Object getValueAt(int r, int c) {
            CartItem i = cart.get(r);
            return switch (c) {
                case 0 -> i.getProduct().getName();
                case 1 -> String.format("%.2f", i.getProduct().getPrice());
                case 2 -> i.getQuantity();
                default -> String.format("%.2f", i.getTotal());
            };
        }
    }

    // ================= التشغيل =================
    public static void main(String[] args) {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels())
                if ("Nimbus".equals(info.getName())) UIManager.setLookAndFeel(info.getClassName());
        } catch (Exception ignored) { }
        UIManager.put("OptionPane.messageFont", FONT);
        UIManager.put("OptionPane.buttonFont", FONT);
        UIManager.put("OptionPane.yesButtonText", "نعم");
        UIManager.put("OptionPane.noButtonText", "لا");
        UIManager.put("OptionPane.okButtonText", "موافق");
        UIManager.put("OptionPane.cancelButtonText", "إلغاء");

        DataStore store = new DataStore(Paths.get(args.length > 0 ? args[0] : "data"));
        try { store.load(); } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "تعذر تحميل البيانات: " + e.getMessage());
            return;
        }
        SwingUtilities.invokeLater(() -> new PosApp(store).setVisible(true));
    }
}
