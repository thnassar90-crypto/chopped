package pos;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** إدارة المستخدمين (للمدير فقط) */
public class UserManagerDialog extends JDialog {
    private final DataStore store;
    private final User current;
    private final List<User> rows = new ArrayList<>();
    private final AbstractTableModel model;
    private final JTable table;

    public UserManagerDialog(Frame owner, DataStore store, User current) {
        super(owner, "إدارة المستخدمين", true);
        this.store = store;
        this.current = current;
        String[] cols = {"اسم المستخدم", "الاسم الظاهر", "الصلاحية"};
        model = new AbstractTableModel() {
            public int getRowCount() { return rows.size(); }
            public int getColumnCount() { return cols.length; }
            public String getColumnName(int c) { return cols[c]; }
            public Object getValueAt(int r, int c) {
                User u = rows.get(r);
                return switch (c) {
                    case 0 -> u.getUsername();
                    case 1 -> u.getDisplayName();
                    default -> u.getRoleName();
                };
            }
        };
        table = new JTable(model);
        table.setFont(PosApp.FONT);
        table.setRowHeight(28);
        table.getTableHeader().setFont(PosApp.FONT_BOLD);
        reload();

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
        btns.add(PosApp.button("إضافة مستخدم", PosApp.GREEN, e -> edit(null)));
        btns.add(PosApp.button("تعديل", PosApp.BROWN, e -> { User u = sel(); if (u != null) edit(u); }));
        btns.add(PosApp.button("إعادة تعيين كلمة المرور", null, e -> resetPassword()));
        btns.add(PosApp.button("حذف", PosApp.RED, e -> delete()));
        btns.add(PosApp.button("إغلاق", null, e -> dispose()));

        setLayout(new BorderLayout());
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(btns, BorderLayout.SOUTH);
        getContentPane().applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setSize(820, 420);
        setLocationRelativeTo(owner);
    }

    private void reload() {
        rows.clear();
        rows.addAll(store.getUsers());
        model.fireTableDataChanged();
    }

    private User sel() {
        int r = table.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, "اختر مستخدماً أولاً"); return null; }
        return rows.get(r);
    }

    private void save() {
        try { store.saveUsers(); } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذر الحفظ: " + e.getMessage());
        }
        reload();
    }

    private void edit(User u) {
        JTextField username = new JTextField(u == null ? "" : u.getUsername());
        JTextField display = new JTextField(u == null ? "" : u.getDisplayName());
        JComboBox<String> role = new JComboBox<>(new String[]{"كاشير", "مدير"});
        role.setSelectedIndex(u != null && u.isAdmin() ? 1 : 0);
        JPasswordField pass = new JPasswordField();
        username.setEnabled(u == null);
        JPanel f = new JPanel(new GridLayout(u == null ? 4 : 3, 2, 6, 6));
        f.add(PosApp.label("اسم المستخدم:")); f.add(username);
        f.add(PosApp.label("الاسم الظاهر:")); f.add(display);
        f.add(PosApp.label("الصلاحية:")); f.add(role);
        if (u == null) { f.add(PosApp.label("كلمة المرور:")); f.add(pass); }
        f.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        while (JOptionPane.showConfirmDialog(this, f, u == null ? "مستخدم جديد" : "تعديل مستخدم",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String un = username.getText().trim(), dn = display.getText().trim();
            String r = role.getSelectedIndex() == 1 ? User.ADMIN : User.CASHIER;
            if (un.isEmpty() || dn.isEmpty()) { JOptionPane.showMessageDialog(this, "جميع الحقول مطلوبة"); continue; }
            if (!un.matches("[A-Za-z0-9_.]+")) {
                JOptionPane.showMessageDialog(this, "اسم المستخدم: أحرف إنجليزية وأرقام فقط");
                continue;
            }
            if (u == null) {
                String pw = new String(pass.getPassword());
                if (store.findUser(un) != null) { JOptionPane.showMessageDialog(this, "اسم المستخدم موجود مسبقاً"); continue; }
                if (pw.length() < 4) { JOptionPane.showMessageDialog(this, "كلمة المرور 4 أحرف على الأقل"); continue; }
                store.putUser(User.create(un, dn, r, pw, false));
            } else {
                if (u.isAdmin() && r.equals(User.CASHIER) && store.adminCount() <= 1) {
                    JOptionPane.showMessageDialog(this, "يجب أن يبقى مدير واحد على الأقل");
                    continue;
                }
                u.setDisplayName(dn);
                u.setRole(r);
            }
            save();
            return;
        }
    }

    private void resetPassword() {
        User u = sel();
        if (u == null) return;
        LoginDialog.ChangePassword.ask(this, store, u, u == current);
    }

    private void delete() {
        User u = sel();
        if (u == null) return;
        if (u == current) { JOptionPane.showMessageDialog(this, "لا يمكنك حذف حسابك الحالي"); return; }
        if (u.isAdmin() && store.adminCount() <= 1) {
            JOptionPane.showMessageDialog(this, "يجب أن يبقى مدير واحد على الأقل");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "حذف المستخدم \"" + u.getUsername() + "\"؟", "تأكيد",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            store.removeUser(u.getUsername());
            save();
        }
    }
}
