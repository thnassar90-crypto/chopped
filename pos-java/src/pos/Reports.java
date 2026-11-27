package pos;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** توليد نص الفاتورة والتقارير */
public final class Reports {
    private Reports() { }
    private static final String SEP = "----------------------------------------\n";
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static String receipt(DataStore store, Sale s) {
        String cur = store.getSetting("currency");
        StringBuilder sb = new StringBuilder();
        sb.append("           ").append(store.getSetting("storeName")).append("\n");
        sb.append(SEP);
        sb.append("فاتورة رقم: ").append(s.invoiceNo).append("\n");
        sb.append("التاريخ: ").append(s.time.format(DT)).append("\n");
        sb.append("الكاشير: ").append(s.cashier).append("\n");
        sb.append(SEP);
        for (Sale.Line l : s.lines) {
            sb.append(l.name).append("\n");
            sb.append(String.format("   %d × %.2f = %.2f%n", l.qty, l.price, l.total()));
        }
        sb.append(SEP);
        sb.append(String.format("المجموع الفرعي: %.2f %s%n", s.subtotal, cur));
        if (s.discount > 0) sb.append(String.format("الخصم: -%.2f %s%n", s.discount, cur));
        sb.append(String.format("الضريبة: %.2f %s%n", s.tax, cur));
        sb.append(String.format("الإجمالي: %.2f %s%n", s.total, cur));
        sb.append("طريقة الدفع: ").append(s.paymentMethod).append("\n");
        sb.append(String.format("المدفوع: %.2f %s%n", s.paid, cur));
        sb.append(String.format("الباقي: %.2f %s%n", s.change, cur));
        sb.append(SEP);
        sb.append("        شكراً لزيارتكم\n");
        return sb.toString();
    }

    public static String daily(DataStore store, LocalDate day) {
        String cur = store.getSetting("currency");
        List<Sale> sales = store.getSalesOn(day);
        double total = 0, tax = 0, disc = 0, cash = 0, card = 0;
        Map<String, int[]> qty = new TreeMap<>();
        Map<String, Double> amount = new HashMap<>();
        for (Sale s : sales) {
            total += s.total; tax += s.tax; disc += s.discount;
            if (s.paymentMethod.equals("نقداً")) cash += s.total; else card += s.total;
            for (Sale.Line l : s.lines) {
                qty.computeIfAbsent(l.name, k -> new int[1])[0] += l.qty;
                amount.merge(l.name, l.total(), Double::sum);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(store.getSetting("storeName")).append(" - تقرير مبيعات يوم ").append(day).append("\n");
        sb.append(SEP);
        sb.append("عدد الفواتير: ").append(sales.size()).append("\n");
        sb.append(String.format("إجمالي المبيعات: %.2f %s%n", total, cur));
        sb.append(String.format("  نقداً: %.2f %s%n", cash, cur));
        sb.append(String.format("  بطاقة: %.2f %s%n", card, cur));
        sb.append(String.format("إجمالي الخصومات: %.2f %s%n", disc, cur));
        sb.append(String.format("إجمالي الضريبة: %.2f %s%n", tax, cur));
        if (!sales.isEmpty())
            sb.append(String.format("متوسط الفاتورة: %.2f %s%n", total / sales.size(), cur));
        sb.append(SEP);
        sb.append("المنتجات المباعة:\n");
        List<Map.Entry<String, int[]>> list = new ArrayList<>(qty.entrySet());
        list.sort((a, b) -> b.getValue()[0] - a.getValue()[0]);
        for (Map.Entry<String, int[]> e : list) {
            sb.append(String.format("  %s : %d  (%.2f %s)%n", e.getKey(), e.getValue()[0],
                    amount.get(e.getKey()), cur));
        }
        sb.append(SEP);
        sb.append("تنبيه مخزون منخفض (أقل من 5):\n");
        for (Product p : store.getProducts())
            if (p.getStock() < 5) sb.append("  ").append(p.getName()).append(" : ").append(p.getStock()).append("\n");
        return sb.toString();
    }
}
