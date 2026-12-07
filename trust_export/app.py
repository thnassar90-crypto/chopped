# -*- coding: utf-8 -*-
"""
app.py — واجهة برنامج "تصدير ترست" (Tkinter).

التشغيل:
    python app.py                                    ← يفتح الواجهة
    python app.py --cli --branch 17 --date 06/12/2026  ← بدون واجهة (من الشاشة السوداء)
"""

import argparse
import os
import shutil
import subprocess
import sys
import threading
from datetime import date

from export import HERE, load_code_map, load_config, parse_day, run_export, summary_text


def ensure_config():
    """إذا config.json مش موجود، بننسخه من config.example.json."""
    cfg_path = os.path.join(HERE, "config.json")
    example = os.path.join(HERE, "config.example.json")
    if not os.path.exists(cfg_path) and os.path.exists(example):
        shutil.copy(example, cfg_path)
    return cfg_path


def open_folder(path):
    """يفتح المجلد بمستكشف الملفات (ويندوز / ماك / لينكس)."""
    os.makedirs(path, exist_ok=True)
    if sys.platform.startswith("win"):
        os.startfile(path)
    elif sys.platform == "darwin":
        subprocess.Popen(["open", path])
    else:
        subprocess.Popen(["xdg-open", path])


# ======================================================================
# الواجهة
# ======================================================================
def run_gui():
    import tkinter as tk
    from tkinter import messagebox, ttk

    ensure_config()
    try:
        cfg = load_config()
    except Exception as e:  # noqa: BLE001
        tk.Tk().withdraw()
        messagebox.showerror("تصدير ترست", str(e))
        return

    root = tk.Tk()
    root.title("تصدير ترست")
    root.geometry("640x480")

    # --- السطر العلوي: الفرع + التاريخ + الأزرار ---
    top = ttk.Frame(root, padding=10)
    top.pack(fill="x")

    # قائمة الفروع: "صلاح الدين (17)" ...
    branch_ids = list(cfg["branches"].keys())
    branch_labels = [f"{cfg['branches'][b].get('name', b)} ({b})" for b in branch_ids]

    ttk.Label(top, text="الفرع:").pack(side="right")
    branch_box = ttk.Combobox(top, values=branch_labels, state="readonly", width=22)
    branch_box.pack(side="right", padx=5)
    if branch_labels:
        branch_box.current(0)

    ttk.Label(top, text="التاريخ:").pack(side="right", padx=(10, 0))
    date_var = tk.StringVar(value=date.today().strftime("%d/%m/%Y"))
    ttk.Entry(top, textvariable=date_var, width=12, justify="center").pack(side="right", padx=5)

    export_btn = ttk.Button(top, text="تصدير")
    export_btn.pack(side="left", padx=3)
    open_btn = ttk.Button(top, text="افتح المجلد")
    open_btn.pack(side="left", padx=3)

    # --- تحت: الملخص والتنبيهات ---
    text = tk.Text(root, wrap="word", font=("Tahoma", 10))
    text.pack(fill="both", expand=True, padx=10, pady=(0, 10))
    text.tag_configure("rtl", justify="right")

    state = {"folder": None}

    def show(msg):
        """يضيف سطر للصندوق (بأمان من أي thread)."""
        def _do():
            text.insert("end", msg + "\n", "rtl")
            text.see("end")
        root.after(0, _do)

    def current_folder():
        """مجلد الفرع والتاريخ المختارين حاليًا."""
        from export import safe_name
        try:
            b = branch_ids[branch_box.current()]
            d = parse_day(date_var.get())
        except Exception:  # noqa: BLE001
            return None
        exports_dir = cfg["exports_dir"]
        if not os.path.isabs(exports_dir):
            exports_dir = os.path.join(HERE, exports_dir)
        return os.path.join(exports_dir, safe_name(cfg["branches"][b].get("name", b)),
                            d.strftime("%Y-%m-%d"))

    def do_export():
        try:
            b = branch_ids[branch_box.current()]
            d = parse_day(date_var.get())
        except Exception as e:  # noqa: BLE001
            messagebox.showerror("تصدير ترست", str(e))
            return

        text.delete("1.0", "end")
        export_btn.config(state="disabled")

        # التصدير بيصير بالخلفية عشان الواجهة ما تعلّق
        def work():
            try:
                fresh_cfg = load_config()   # نقرأ الإعدادات من جديد لو تعدّلت
                result = run_export(fresh_cfg, b, d, load_code_map(), log=show)
                state["folder"] = result["folder"]
                show("\n" + "—" * 30 + "\n" + summary_text(result))
            except Exception as e:  # noqa: BLE001
                show(f"\n❌ خطأ: {e}")
            finally:
                root.after(0, lambda: export_btn.config(state="normal"))

        threading.Thread(target=work, daemon=True).start()

    def do_open():
        folder = current_folder() or state["folder"]
        if folder:
            open_folder(folder)

    export_btn.config(command=do_export)
    open_btn.config(command=do_open)
    root.mainloop()


# ======================================================================
# بدون واجهة (للتجربة أو الجدولة)
# ======================================================================
def run_cli(branch, day_text, config_path=None):
    ensure_config()
    cfg = load_config(config_path)
    result = run_export(cfg, branch, parse_day(day_text), load_code_map())
    print("\n" + "—" * 30)
    print(summary_text(result))


if __name__ == "__main__":
    # عشان العربي يطلع صح على شاشة ويندوز
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:  # noqa: BLE001
        pass

    parser = argparse.ArgumentParser(description="تصدير ترست")
    parser.add_argument("--cli", action="store_true", help="تشغيل بدون واجهة")
    parser.add_argument("--branch", help="رقم الفرع بالنظام، مثلًا 17")
    parser.add_argument("--date", help="التاريخ، مثلًا 06/12/2026")
    parser.add_argument("--config", help="مسار ملف إعدادات غير config.json")
    args = parser.parse_args()

    if args.cli:
        run_cli(args.branch, args.date or date.today().strftime("%d/%m/%Y"), args.config)
    else:
        run_gui()
