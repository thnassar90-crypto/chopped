package pos;

/** منتج في المتجر (بالقطعة أو بالوزن) */
public class Product {
    private final String code;      // الباركود / الرمز
    private String name;
    private String category;
    private double price;           // سعر القطعة أو سعر الكيلو
    private double stock;           // عدد القطع أو الكيلوغرامات
    private boolean byWeight;       // true = يباع بالكيلو

    public Product(String code, String name, String category, double price, double stock, boolean byWeight) {
        this.code = code;
        this.name = name;
        this.category = category;
        this.price = price;
        this.stock = stock;
        this.byWeight = byWeight;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public double getPrice() { return price; }
    public double getStock() { return stock; }
    public boolean isByWeight() { return byWeight; }
    public String getUnit() { return unitName(byWeight); }

    public void setName(String name) { this.name = name; }
    public void setCategory(String category) { this.category = category; }
    public void setPrice(double price) { this.price = price; }
    public void setStock(double stock) { this.stock = roundQty(stock); }
    public void setByWeight(boolean byWeight) { this.byWeight = byWeight; }

    public static String unitName(boolean byWeight) { return byWeight ? "كغ" : "قطعة"; }

    /** تقريب الكمية إلى 3 منازل (غرام) */
    public static double roundQty(double q) { return Math.round(q * 1000.0) / 1000.0; }

    /** عرض الكمية: 3 بدلاً من 3.0، و 1.25 بدلاً من 1.250 */
    public static String fmtQty(double q) {
        q = roundQty(q);
        if (q == Math.rint(q)) return String.valueOf((long) q);
        String s = String.format(java.util.Locale.ROOT, "%.3f", q);
        return s.replaceAll("0+$", "");
    }

    @Override
    public String toString() { return name; }
}
