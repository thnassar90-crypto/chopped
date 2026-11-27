package pos;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** عملية بيع مكتملة (فاتورة) */
public class Sale {
    public static class Line {
        public final String code, name;
        public final double qty;
        public final double price;
        public final boolean byWeight;
        public Line(String code, String name, double qty, double price, boolean byWeight) {
            this.code = code; this.name = name; this.qty = qty; this.price = price; this.byWeight = byWeight;
        }
        public double total() { return PosApp.round(qty * price); }
    }

    public final int invoiceNo;
    public final LocalDateTime time;
    public final List<Line> lines = new ArrayList<>();
    public final double subtotal, discount, tax, total, paid, change;
    public final String paymentMethod;
    public final String cashier;

    public Sale(int invoiceNo, LocalDateTime time, double subtotal, double discount, double tax,
                double total, double paid, double change, String paymentMethod, String cashier) {
        this.invoiceNo = invoiceNo; this.time = time; this.subtotal = subtotal;
        this.discount = discount; this.tax = tax; this.total = total;
        this.paid = paid; this.change = change; this.paymentMethod = paymentMethod;
        this.cashier = cashier;
    }
}
