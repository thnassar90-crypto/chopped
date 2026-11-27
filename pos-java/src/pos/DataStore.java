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

    private final Map<String, Product> products = new LinkedHashMap<>();
    private final List<Sale> sales = new ArrayList<>();
    private final Properties settings = new Properties();

    public DataStore(Path dir) {
        this.dir = dir;
        this.productsFile = dir.resolve("products.csv");
        this.salesFile = dir.resolve("sales.csv");
        this.settingsFile = dir.resolve("settings.properties");
    }

    public void load() throws IOException {
        Files.createDirectories(dir);
        loadSettings();
        if (Files.exists(productsFile)) loadProducts(); else { seedProducts(); saveProducts(); }
        if (Files.exists(salesFile)) loadSales();
    }

    // ---------- الإعدادات ----------
    private void loadSettings() throws IOException {
        settings.setProperty("storeName", "Chopped");
        settings.setProperty("currency", "ر.س");
        settings.setProperty("taxRate", "15");
        settings.setProperty("cashier", "كاشير 1");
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
    }

    private void add(String code, String name, String cat, double price, int stock) {
        products.put(code, new Product(code, name, cat, price, stock));
    }

    private void loadProducts() throws IOException {
        products.clear();
        for (String line : Files.readAllLines(productsFile, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = Csv.split(line);
            if (p.length < 5) continue;
            try {
                add(p[0], p[1], p[2], Double.parseDouble(p[3]), Integer.parseInt(p[4]));
            } catch (NumberFormatException ignored) { }
        }
    }

    public void saveProducts() throws IOException {
        List<String> out = new ArrayList<>();
        out.add("#code,name,category,price,stock");
        for (Product p : products.values()) {
            out.add(Csv.join(p.getCode(), p.getName(), p.getCategory(),
                    String.valueOf(p.getPrice()), String.valueOf(p.getStock())));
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
                    current.lines.add(new Sale.Line(p[1], p[2], Integer.parseInt(p[3]), d(p[4])));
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
            out.add(Csv.join("L", l.code, l.name, String.valueOf(l.qty), String.valueOf(l.price)));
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
