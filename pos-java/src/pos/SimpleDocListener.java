package pos;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** مستمع مبسط لتغيّر النص */
public class SimpleDocListener implements DocumentListener {
    private final Runnable r;
    public SimpleDocListener(Runnable r) { this.r = r; }
    public void insertUpdate(DocumentEvent e) { r.run(); }
    public void removeUpdate(DocumentEvent e) { r.run(); }
    public void changedUpdate(DocumentEvent e) { r.run(); }
}
