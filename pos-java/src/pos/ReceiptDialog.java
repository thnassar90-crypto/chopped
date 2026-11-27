package pos;

import javax.swing.*;
import java.awt.*;
import java.awt.print.PrinterException;

/** عرض الفاتورة أو التقرير مع إمكانية الطباعة */
public final class ReceiptDialog {
    private ReceiptDialog() { }

    public static void show(Frame owner, DataStore store, Sale sale) {
        showText(owner, "فاتورة رقم " + sale.invoiceNo, Reports.receipt(store, sale));
    }

    public static void showText(Window owner, String title, String text) {
        JDialog d = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
        area.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        area.setMargin(new Insets(10, 10, 10, 10));
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        btns.add(PosApp.button("طباعة", PosApp.BROWN, e -> {
            try { area.print(); } catch (PrinterException ex) {
                JOptionPane.showMessageDialog(d, "تعذرت الطباعة: " + ex.getMessage());
            }
        }));
        btns.add(PosApp.button("إغلاق", null, e -> d.dispose()));
        d.setLayout(new BorderLayout());
        d.add(new JScrollPane(area), BorderLayout.CENTER);
        d.add(btns, BorderLayout.SOUTH);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.setSize(460, 620);
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }
}
