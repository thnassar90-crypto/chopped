package pos;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/** مستخدم البرنامج (مدير أو كاشير). كلمة المرور محفوظة كـ hash مع salt */
public class User {
    public static final String ADMIN = "admin";
    public static final String CASHIER = "cashier";

    private final String username;
    private String displayName;
    private String role;
    private String salt;
    private String hash;
    private boolean mustChangePassword;

    public User(String username, String displayName, String role, String salt, String hash, boolean mustChange) {
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.salt = salt;
        this.hash = hash;
        this.mustChangePassword = mustChange;
    }

    public static User create(String username, String displayName, String role, String password, boolean mustChange) {
        User u = new User(username, displayName, role, "", "", mustChange);
        u.setPassword(password);
        u.mustChangePassword = mustChange;
        return u;
    }

    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public String getRole() { return role; }
    public boolean isAdmin() { return ADMIN.equals(role); }
    public String getRoleName() { return isAdmin() ? "مدير" : "كاشير"; }
    public String getSalt() { return salt; }
    public String getHash() { return hash; }
    public boolean mustChangePassword() { return mustChangePassword; }

    public void setDisplayName(String n) { displayName = n; }
    public void setRole(String r) { role = r; }
    public void setMustChangePassword(boolean b) { mustChangePassword = b; }

    public void setPassword(String password) {
        byte[] s = new byte[16];
        new SecureRandom().nextBytes(s);
        salt = HexFormat.of().formatHex(s);
        hash = digest(salt, password);
        mustChangePassword = false;
    }

    public boolean checkPassword(String password) {
        return MessageDigest.isEqual(hash.getBytes(StandardCharsets.UTF_8),
                digest(salt, password).getBytes(StandardCharsets.UTF_8));
    }

    private static String digest(String salt, String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] h = md.digest(password.getBytes(StandardCharsets.UTF_8));
            for (int i = 0; i < 10000; i++) { md.reset(); h = md.digest(h); }
            return HexFormat.of().formatHex(h);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
