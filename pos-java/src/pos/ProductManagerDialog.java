package pos;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** إدارة المنتجات: إضافة، تعديل، حذف، وتعديل المخزون */
public class ProductManagerDialog extends JDialog {
    private final DataStore store;
    private final List<Product> rows = new ArrayList<>();
    private final AbstractTableModel model;
    private final JTable table;

    public ProductManagerDialog(Frame owner, DataStore store) {
        super(owner, "إدارة المنتجات والمخزون", true);
        this.store = store;
        String[] cols = {"الرمز", "الاسم", "التصنيف", "السعر", "الوحدة", "المخزون"};
        model = new AbstractTableModel() {
            public int getRowCount() { return rows.size(); }
            public int getColumnCount() { return cols.length; }
            public String getColumnName(int c) { return cols[c]; }
            public Object getValueAt(int r, int c) {
                Product p = rows.get(r);
                return switch (c) {
                    case 0 -> p.getCode();
                    case 1 -> p.getName();
                    case 2 -> p.getCategory();
                    case 3 -> String.format("%.2f", p.getPrice());
                    case 4 -> p.getUnit();
                    default -> Product.fmtQty(p.getStock());
                };
            }
        };
        table = new JTable(model);
        table.setFont(PosApp.FONT);
        table.setRowHeight(28);
        table.getTableHeader().setFont(PosApp.FONT_BOLD);
        table.getColumnModel().getColumn(1).setPreferredWidth(260);
        reload();

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
        btns.add(PosApp.button("إضافة منتج", PosApp.GREEN, e -> edit(null)));
        btns.add(PosApp.button("تعديل", PosApp.BROWN, e -> { Product p = sel(); if (p != null) edit(p); }));
        btns.add(PosApp.button("إضافة مخزون", null, e -> addStock()));
        btns.add(PosApp.button("حذف", PosApp.RED, e -> delete()));
        btns.add(PosApp.button("إغلاق", null, e -> dispose()));

        setLayout(new BorderLayout());
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(btns, BorderLayout.SOUTH);
        getContentPane().applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setSize(900, 560);
        setLocationRelativeTo(owner);
    }

    private void reload() {
        rows.clear();
        rows.addAll(store.getProducts());
        model.fireTableDataChanged();
    }

    private Product sel() {
        int r = table.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, "اختر منتجاً أولاً"); return null; }
        return rows.get(r);
    }

    private void save() {
        try { store.saveProducts(); } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذر الحفظ: " + e.getMessage());
        }
        reload();
    }

    private void edit(Product p) {
        JTextField code = new JTextField(p == null ? "" : p.getCode());
        JTextField name = new JTextField(p == null ? "" : p.getName());
        JComboBox<String> cat = new JComboBox<>(store.getCategories().toArray(new String[0]));
        cat.setEditable(true);
        cat.setSelectedItem(p == null ? "" : p.getCategory());
        JTextField price = new JTextField(p == null ? "" : String.valueOf(p.getPrice()));
        JTextField stock = new JTextField(p == null ? "0" : Product.fmtQty(p.getStock()));
        JComboBox<String> unit = new JComboBox<>(new String[]{"بالقطعة", "بالوزن (كيلو)"});
        unit.setSelectedIndex(p != null && p.isByWeight() ? 1 : 0);
        code.setEnabled(p == null);
        JPanel f = new JPanel(new GridLayout(6, 2, 6, 6));
        f.add(PosApp.label("الرمز / الباركود:")); f.add(code);
        f.add(PosApp.label("الاسم:")); f.add(name);
        f.add(PosApp.label("التصنيف:")); f.add(cat);
        f.add(PosApp.label("طريقة البيع:")); f.add(unit);
        f.add(PosApp.label("السعر (للقطعة أو للكيلو):")); f.add(price);
        f.add(PosApp.label("المخزون:")); f.add(stock);
        f.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        f.setPreferredSize(new Dimension(500, 240));
        while (JOptionPane.showConfirmDialog(this, f, p == null ? "منتج جديد" : "تعديل منتج",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String c = code.getText().trim(), n = name.getText().trim();
            Object catSel = cat.getEditor().getItem();
            String ct = catSel == null ? "" : catSel.toString().trim();
            if (c.isEmpty() || n.isEmpty()) { JOptionPane.showMessageDialog(this, "الرمز والاسم مطلوبان"); continue; }
            if (ct.isEmpty()) ct = "عام";
            if (p == null && store.findProduct(c) != null) {
                JOptionPane.showMessageDialog(this, "يوجد منتج بنفس الرمز");
                continue;
            }
            boolean kg = unit.getSelectedIndex() == 1;
            double pr, st;
            try {
                pr = Double.parseDouble(price.getText().trim());
                st = Double.parseDouble(stock.getText().trim());
                if (pr < 0 || (!kg && st != Math.rint(st))) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(this, "السعر أو المخزون غير صحيح");
                continue;
            }
            if (p == null) store.putProduct(new Product(c, n, ct, pr, st, kg));
            else { p.setName(n); p.setCategory(ct); p.setPrice(pr); p.setStock(st); p.setByWeight(kg); }
            save();
            return;
        }
    }

    private void addStock() {
        Product p = sel();
        if (p == null) return;
        String s = JOptionPane.showInputDialog(this, "الكمية المضافة (" + p.getUnit() + ") إلى مخزون \""
                + p.getName() + "\":", "1");
        if (s == null) return;
        try {
            double q = Double.parseDouble(s.trim().replace(',', '.'));
            if (!p.isByWeight() && q != Math.rint(q)) throw new NumberFormatException();
            p.setStock(p.getStock() + q);
            save();
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "أدخل رقماً صحيحاً");
        }
    }

    private void delete() {
        Product p = sel();
        if (p == null) return;
        if (JOptionPane.showConfirmDialog(this, "حذف المنتج \"" + p.getName() + "\"؟", "تأكيد",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            store.removeProduct(p.getCode());
            save();
        }
    }
}
