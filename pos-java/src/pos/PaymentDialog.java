package pos;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/** نافذة الدفع النقدي: إدخال المبلغ المستلم وحساب الباقي */
public class PaymentDialog extends JDialog {
    private Double result;

    private PaymentDialog(Frame owner, double total, String cur) {
        super(owner, "الدفع نقداً", true);
        JPanel p = new JPanel(new GridLayout(0, 1, 8, 8));
        p.setBorder(new EmptyBorder(16, 16, 16, 16));

        JLabel totalLbl = new JLabel(String.format("المطلوب: %.2f %s", total, cur));
        totalLbl.setFont(PosApp.FONT_BIG);
        p.add(totalLbl);

        p.add(PosApp.label("المبلغ المستلم:"));
        JTextField paid = new JTextField(String.format("%.2f", total));
        paid.setFont(PosApp.FONT_BIG);
        p.add(paid);

        JPanel quick = new JPanel(new GridLayout(1, 0, 6, 6));
        for (int v : new int[]{5, 10, 20, 50, 100, 200, 500}) {
            if (v < total && v != 500) continue;
            quick.add(PosApp.button(String.valueOf(v), null, e -> paid.setText(String.valueOf(v))));
        }
        p.add(quick);

        JLabel change = new JLabel(" ");
        change.setFont(PosApp.FONT_BIG);
        change.setForeground(PosApp.GREEN);
        p.add(change);

        Runnable update = () -> {
            try {
                double v = Double.parseDouble(paid.getText().trim());
                double c = PosApp.round(v - total);
                change.setForeground(c >= 0 ? PosApp.GREEN : PosApp.RED);
                change.setText(c >= 0 ? String.format("الباقي: %.2f %s", c, cur)
                                      : String.format("ناقص: %.2f %s", -c, cur));
            } catch (NumberFormatException e) { change.setText("مبلغ غير صحيح"); }
        };
        paid.getDocument().addDocumentListener(new SimpleDocListener(update));
        update.run();

        JButton ok = PosApp.button("إتمام البيع", PosApp.GREEN, null);
        JButton cancel = PosApp.button("إلغاء", PosApp.RED, e -> dispose());
        Runnable confirm = () -> {
            try {
                double v = Double.parseDouble(paid.getText().trim());
                if (PosApp.round(v) < PosApp.round(total)) {
                    JOptionPane.showMessageDialog(this, "المبلغ المستلم أقل من المطلوب");
                    return;
                }
                result = v;
                dispose();
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(this, "أدخل مبلغاً صحيحاً");
            }
        };
        ok.addActionListener(e -> confirm.run());
        paid.addActionListener(e -> confirm.run());
        JPanel btns = new JPanel(new GridLayout(1, 2, 8, 8));
        btns.add(ok);
        btns.add(cancel);
        p.add(btns);

        setContentPane(p);
        p.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setSize(Math.max(getWidth(), 480), getHeight());
        setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(() -> { paid.requestFocusInWindow(); paid.selectAll(); });
    }

    /** يعيد المبلغ المدفوع أو null عند الإلغاء */
    public static Double ask(Frame owner, double total, String cur) {
        PaymentDialog d = new PaymentDialog(owner, total, cur);
        d.setVisible(true);
        return d.result;
    }
}
