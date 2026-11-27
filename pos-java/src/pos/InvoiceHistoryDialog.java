package pos;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** سجل الفواتير السابقة مع إمكانية إعادة طباعتها */
public class InvoiceHistoryDialog extends JDialog {
    public InvoiceHistoryDialog(Frame owner, DataStore store) {
        super(owner, "سجل الفواتير", true);
        List<Sale> sales = new ArrayList<>(store.getSales());
        Collections.reverse(sales);
        DateTimeFormatter dt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        String[] cols = {"رقم الفاتورة", "التاريخ", "عدد البنود", "الإجمالي", "الدفع", "الكاشير"};
        JTable t = new JTable(new AbstractTableModel() {
            public int getRowCount() { return sales.size(); }
            public int getColumnCount() { return cols.length; }
            public String getColumnName(int c) { return cols[c]; }
            public Object getValueAt(int r, int c) {
                Sale s = sales.get(r);
                return switch (c) {
                    case 0 -> s.invoiceNo;
                    case 1 -> s.time.format(dt);
                    case 2 -> s.lines.size();
                    case 3 -> String.format("%.2f", s.total);
                    case 4 -> s.paymentMethod;
                    default -> s.cashier;
                };
            }
        });
        t.setFont(PosApp.FONT);
        t.setRowHeight(28);
        t.getTableHeader().setFont(PosApp.FONT_BOLD);
        Runnable view = () -> {
            int r = t.getSelectedRow();
            if (r >= 0) ReceiptDialog.showText(this, "فاتورة " + sales.get(r).invoiceNo,
                    Reports.receipt(store, sales.get(r)));
        };
        t.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) view.run(); }
        });
        JPanel btns = new JPanel();
        btns.add(PosApp.button("عرض / طباعة الفاتورة", PosApp.BROWN, e -> view.run()));
        btns.add(PosApp.button("إغلاق", null, e -> dispose()));
        setLayout(new BorderLayout());
        add(new JScrollPane(t), BorderLayout.CENTER);
        add(btns, BorderLayout.SOUTH);
        getContentPane().applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setSize(800, 500);
        setLocationRelativeTo(owner);
    }
}
