package pos;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** حفظ وتحميل المنتجات والمبيعات في ملفات نصية داخل مجلد data */
public class DataStore {
    private final Path dir;
    private final Path productsFile;
    private final Path salesFile;
    private final Path settingsFile;
    private final Path usersFile;

    private final Map<String, Product> products = new LinkedHashMap<>();
    private final List<Sale> sales = new ArrayList<>();
    private final Properties settings = new Properties();
    private final Map<String, User> users = new LinkedHashMap<>();

    public DataStore(Path dir) {
        this.dir = dir;
        this.productsFile = dir.resolve("products.csv");
        this.salesFile = dir.resolve("sales.csv");
        this.settingsFile = dir.resolve("settings.properties");
        this.usersFile = dir.resolve("users.csv");
    }

    public Path getDir() { return dir; }

    public void load() throws IOException {
        Files.createDirectories(dir);
        loadSettings();
        if (Files.exists(productsFile)) loadProducts(); else { seedProducts(); saveProducts(); }
        if (Files.exists(salesFile)) loadSales();
        if (Files.exists(usersFile)) loadUsers();
        if (users.isEmpty()) {
            // أول تشغيل: مدير افتراضي admin / admin ويُطلب تغيير كلمة المرور
            putUser(User.create("admin", "المدير", User.ADMIN, "admin", true));
            saveUsers();
        }
    }

    // ---------- الإعدادات ----------
    private void loadSettings() throws IOException {
        settings.setProperty("storeName", "Chopped");
        settings.setProperty("currency", "ر.س");
        settings.setProperty("taxRate", "15");
                if (Files.exists(settingsFile)) {
            try (Reader r = Files.newBufferedReader(settingsFile, StandardCharsets.UTF_8)) { settings.load(r); }
        }
    }

    public void saveSettings() throws IOException {
        try (Writer w = Files.newBufferedWriter(settingsFile, StandardCharsets.UTF_8)) {
            settings.store(w, "POS settings");
        }
    }

    public String getSetting(String key) { return settings.getProperty(key, ""); }
    public void setSetting(String key, String value) { settings.setProperty(key, value); }
    public double getTaxRate() {
        try { return Double.parseDouble(getSetting("taxRate")); } catch (NumberFormatException e) { return 0; }
    }

    // ---------- المنتجات ----------
    private void seedProducts() {
        add("1001", "لحم مفروم 250غ", "لحوم", 18.75, 50);
        add("1002", "لحم مفروم قليل الدهن 250غ", "لحوم", 26.25, 50);
        add("1003", "مكعبات لحم بقري 250غ", "لحوم", 22.48, 40);
        add("1004", "لحم خروف للمنسف 500غ", "لحوم", 32.50, 30);
        add("1005", "شرائح لحم ستروغانوف 250غ", "لحوم", 22.48, 30);
        add("1006", "كبة برغل 500غ", "مصنعات", 31.50, 25);
        add("1007", "كفتة للفرن 500غ", "مصنعات", 39.00, 25);
        add("1008", "فخذ خروف أسترالي 500غ", "لحوم", 33.50, 20);
        add("2001", "دجاج كامل طازج 1100غ", "دواجن", 20.00, 60);
        add("2002", "دجاج كامل طازج 1200غ", "دواجن", 21.00, 60);
        add("2003", "صدر دجاج بالعظم 500غ", "دواجن", 12.00, 40);
        add("2004", "صدر دجاج بدون عظم 450غ", "دواجن", 22.50, 40);
        add("2005", "أفخاذ دجاج 500غ", "دواجن", 12.00, 40);
        add("2006", "أجنحة دجاج 500غ", "دواجن", 7.00, 40);
        add("2007", "سمان طازج 600غ", "دواجن", 26.00, 15);
        add("2008", "دجاج مفروم 250غ", "دواجن", 11.00, 30);
        add("3001", "لحم عجل طازج (بالكيلو)", "بالوزن", 75.00, 40, true);
        add("3002", "لحم خروف طازج (بالكيلو)", "بالوزن", 65.00, 30, true);
        add("3003", "كبدة طازجة (بالكيلو)", "بالوزن", 40.00, 15, true);
        add("3004", "صدر دجاج فيليه (بالكيلو)", "بالوزن", 45.00, 25, true);
    }

    private void add(String code, String name, String cat, double price, double stock) {
        add(code, name, cat, price, stock, false);
    }

    private void add(String code, String name, String cat, double price, double stock, boolean byWeight) {
        products.put(code, new Product(code, name, cat, price, stock, byWeight));
    }

    private void loadProducts() throws IOException {
        products.clear();
        for (String line : Files.readAllLines(productsFile, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = Csv.split(line);
            if (p.length < 5) continue;
            try {
                boolean kg = p.length > 5 && p[5].trim().equals("kg");
                add(p[0], p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]), kg);
            } catch (NumberFormatException ignored) { }
        }
    }

    public void saveProducts() throws IOException {
        List<String> out = new ArrayList<>();
        out.add("#code,name,category,price,stock,unit(pc|kg)");
        for (Product p : products.values()) {
            out.add(Csv.join(p.getCode(), p.getName(), p.getCategory(),
                    String.valueOf(p.getPrice()), Product.fmtQty(p.getStock()), p.isByWeight() ? "kg" : "pc"));
        }
        Files.write(productsFile, out, StandardCharsets.UTF_8);
    }

    public Collection<Product> getProducts() { return products.values(); }
    public Product findProduct(String code) { return products.get(code); }
    public void putProduct(Product p) { products.put(p.getCode(), p); }
    public void removeProduct(String code) { products.remove(code); }

    public Set<String> getCategories() {
        Set<String> s = new TreeSet<>();
        for (Product p : products.values()) s.add(p.getCategory());
        return s;
    }

    // ---------- المبيعات ----------
    // صيغة الملف: سطر H لرأس الفاتورة ثم أسطر L لبنودها
    private void loadSales() throws IOException {
        sales.clear();
        Sale current = null;
        for (String line : Files.readAllLines(salesFile, StandardCharsets.UTF_8)) {
            if (line.isBlank()) continue;
            String[] p = Csv.split(line);
            try {
                if (p[0].equals("H") && p.length >= 11) {
                    current = new Sale(Integer.parseInt(p[1]), LocalDateTime.parse(p[2]),
                            d(p[3]), d(p[4]), d(p[5]), d(p[6]), d(p[7]), d(p[8]), p[9], p[10]);
                    sales.add(current);
                } else if (p[0].equals("L") && current != null && p.length >= 5) {
                    boolean kg = p.length > 5 && p[5].equals("kg");
                    current.lines.add(new Sale.Line(p[1], p[2], d(p[3]), d(p[4]), kg));
                }
            } catch (RuntimeException ignored) { }
        }
    }

    private static double d(String s) { return Double.parseDouble(s); }

    public void appendSale(Sale s) throws IOException {
        sales.add(s);
        List<String> out = new ArrayList<>();
        out.add(Csv.join("H", String.valueOf(s.invoiceNo), s.time.toString(),
                String.valueOf(s.subtotal), String.valueOf(s.discount), String.valueOf(s.tax),
                String.valueOf(s.total), String.valueOf(s.paid), String.valueOf(s.change),
                s.paymentMethod, s.cashier));
        for (Sale.Line l : s.lines) {
            out.add(Csv.join("L", l.code, l.name, Product.fmtQty(l.qty), String.valueOf(l.price),
                    l.byWeight ? "kg" : "pc"));
        }
        Files.write(salesFile, out, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public List<Sale> getSales() { return sales; }

    public List<Sale> getSalesOn(LocalDate day) {
        List<Sale> r = new ArrayList<>();
        for (Sale s : sales) if (s.time.toLocalDate().equals(day)) r.add(s);
        return r;
    }

    public int nextInvoiceNo() {
        int max = 0;
        for (Sale s : sales) max = Math.max(max, s.invoiceNo);
        return max + 1;
    }

    // ---------- المستخدمين ----------
    private void loadUsers() throws IOException {
        users.clear();
        for (String line : Files.readAllLines(usersFile, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = Csv.split(line);
            if (p.length < 6) continue;
            putUser(new User(p[0], p[1], p[2], p[3], p[4], Boolean.parseBoolean(p[5])));
        }
    }

    public void saveUsers() throws IOException {
        List<String> out = new ArrayList<>();
        out.add("#username,displayName,role,salt,hash,mustChangePassword");
        for (User u : users.values()) {
            out.add(Csv.join(u.getUsername(), u.getDisplayName(), u.getRole(), u.getSalt(), u.getHash(),
                    String.valueOf(u.mustChangePassword())));
        }
        Files.write(usersFile, out, StandardCharsets.UTF_8);
    }

    public Collection<User> getUsers() { return users.values(); }
    public User findUser(String username) { return users.get(username.toLowerCase()); }
    public void putUser(User u) { users.put(u.getUsername().toLowerCase(), u); }
    public void removeUser(String username) { users.remove(username.toLowerCase()); }

    public long adminCount() {
        return users.values().stream().filter(User::isAdmin).count();
    }

    /** أدوات بسيطة لملفات CSV مع دعم علامات الاقتباس */
    static final class Csv {
        static String join(String... values) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < values.length; i++) {
                if (i > 0) sb.append(',');
                String v = values[i] == null ? "" : values[i];
                if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
                    sb.append('"').append(v.replace("\"", "\"\"").replace("\n", " ")).append('"');
                } else sb.append(v);
            }
            return sb.toString();
        }

        static String[] split(String line) {
            List<String> out = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            boolean quoted = false;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (quoted) {
                    if (c == '"') {
                        if (i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                        else quoted = false;
                    } else cur.append(c);
                } else if (c == '"') quoted = true;
                else if (c == ',') { out.add(cur.toString()); cur.setLength(0); }
                else cur.append(c);
            }
            out.add(cur.toString());
            return out.toArray(new String[0]);
        }
    }
}
