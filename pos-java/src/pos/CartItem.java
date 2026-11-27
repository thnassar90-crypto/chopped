package pos;

/** سطر في سلة البيع */
public class CartItem {
    private final Product product;
    private double quantity;

    public CartItem(Product product, double quantity) {
        this.product = product;
        this.quantity = Product.roundQty(quantity);
    }

    public Product getProduct() { return product; }
    public double getQuantity() { return quantity; }
    public void setQuantity(double quantity) { this.quantity = Product.roundQty(quantity); }
    public double getTotal() { return PosApp.round(product.getPrice() * quantity); }
}
