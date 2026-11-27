package pos;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.IOException;
import java.util.Arrays;

/** شاشة تسجيل الدخول */
public class LoginDialog extends JDialog {
    private User result;
    private int failures;

    private LoginDialog(DataStore store) {
        super((Frame) null, "تسجيل الدخول", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(18, 22, 18, 22));

        JLabel title = new JLabel(store.getSetting("storeName") + " - نقاط البيع", SwingConstants.CENTER);
        title.setFont(new Font(Font.DIALOG, Font.BOLD, 22));
        title.setForeground(PosApp.BROWN);
        root.add(title, BorderLayout.NORTH);

        JTextField user = new JTextField(14);
        JPasswordField pass = new JPasswordField(14);
        user.setFont(PosApp.FONT_BOLD);
        pass.setFont(PosApp.FONT_BOLD);
        JPanel form = new JPanel(new GridLayout(2, 2, 8, 8));
        form.add(PosApp.label("اسم المستخدم:")); form.add(user);
        form.add(PosApp.label("كلمة المرور:")); form.add(pass);
        root.add(form, BorderLayout.CENTER);

        JLabel err = new JLabel(" ", SwingConstants.CENTER);
        err.setForeground(PosApp.RED);
        err.setFont(PosApp.FONT);
        JButton ok = PosApp.button("دخول", PosApp.GREEN, null);
        JButton exit = PosApp.button("خروج", PosApp.RED, e -> dispose());
        JPanel btns = new JPanel(new GridLayout(1, 2, 8, 8));
        btns.add(ok); btns.add(exit);
        JPanel south = new JPanel(new BorderLayout(6, 6));
        south.add(err, BorderLayout.NORTH);
        south.add(btns, BorderLayout.CENTER);
        root.add(south, BorderLayout.SOUTH);

        Runnable login = () -> {
            char[] pw = pass.getPassword();
            User u = store.findUser(user.getText().trim());
            boolean good = u != null && u.checkPassword(new String(pw));
            Arrays.fill(pw, '\0');
            if (!good) {
                failures++;
                err.setText("اسم المستخدم أو كلمة المرور غير صحيحة");
                pass.setText("");
                pass.requestFocusInWindow();
                if (failures >= 5) {
                    ok.setEnabled(false);
                    err.setText("محاولات كثيرة، انتظر 30 ثانية");
                    Timer t = new Timer(30000, e -> { ok.setEnabled(true); failures = 0; err.setText(" "); });
                    t.setRepeats(false);
                    t.start();
                }
                return;
            }
            if (u.mustChangePassword()) {
                JOptionPane.showMessageDialog(this, "يجب تغيير كلمة المرور الافتراضية قبل المتابعة");
                if (!ChangePassword.ask(this, store, u, false)) return;
            }
            result = u;
            dispose();
        };
        ok.addActionListener(e -> { if (ok.isEnabled()) login.run(); });
        user.addActionListener(e -> pass.requestFocusInWindow());
        pass.addActionListener(e -> { if (ok.isEnabled()) login.run(); });

        setContentPane(root);
        root.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pack();
        setLocationRelativeTo(null);
    }

    /** يعيد المستخدم بعد الدخول، أو null إذا أغلق النافذة */
    public static User show(DataStore store) {
        LoginDialog d = new LoginDialog(store);
        d.setVisible(true);
        return d.result;
    }

    /** تغيير كلمة المرور */
    public static final class ChangePassword {
        private ChangePassword() { }

        /** askOld = طلب كلمة المرور الحالية للتحقق */
        public static boolean ask(Component owner, DataStore store, User u, boolean askOld) {
            JPasswordField old = new JPasswordField();
            JPasswordField p1 = new JPasswordField();
            JPasswordField p2 = new JPasswordField();
            JPanel f = new JPanel(new GridLayout(askOld ? 3 : 2, 2, 6, 6));
            if (askOld) { f.add(PosApp.label("كلمة المرور الحالية:")); f.add(old); }
            f.add(PosApp.label("كلمة المرور الجديدة:")); f.add(p1);
            f.add(PosApp.label("تأكيد كلمة المرور:")); f.add(p2);
            f.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            while (JOptionPane.showConfirmDialog(owner, f, "تغيير كلمة المرور - " + u.getUsername(),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                String a = new String(p1.getPassword()), b = new String(p2.getPassword());
                if (askOld && !u.checkPassword(new String(old.getPassword()))) {
                    JOptionPane.showMessageDialog(owner, "كلمة المرور الحالية غير صحيحة");
                } else if (a.length() < 4) {
                    JOptionPane.showMessageDialog(owner, "كلمة المرور يجب أن تكون 4 أحرف على الأقل");
                } else if (!a.equals(b)) {
                    JOptionPane.showMessageDialog(owner, "كلمتا المرور غير متطابقتين");
                } else if (a.equals("admin")) {
                    JOptionPane.showMessageDialog(owner, "اختر كلمة مرور غير الافتراضية");
                } else {
                    u.setPassword(a);
                    try { store.saveUsers(); } catch (IOException e) {
                        JOptionPane.showMessageDialog(owner, "تعذر الحفظ: " + e.getMessage());
                        return false;
                    }
                    JOptionPane.showMessageDialog(owner, "تم تغيير كلمة المرور");
                    return true;
                }
                p1.setText(""); p2.setText(""); old.setText("");
            }
            return false;
        }
    }
}
