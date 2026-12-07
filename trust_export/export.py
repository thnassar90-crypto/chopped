# -*- coding: utf-8 -*-
"""
export.py — قلب البرنامج: بياخد البيانات من api.py، بيجمّعها، وبيكتب ملفات ترست.

الترتيب:
  1. load_config / load_code_map  ← قراءة الإعدادات وجدول الرموز
  2. run_export                    ← بيجيب البيانات، بيفلتر، بيجمّع، وبيكتب الملفات
  3. summary_text                  ← نص الملخص اللي بيطلع بالواجهة
"""

import csv
import json
import os
import re
from collections import OrderedDict
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP

from api import FactoryApi

# أسماء الملفات (ثابتة)
RAW_FILE = "1_مواد_خام.txt"
PRODUCTS_FILE = "2_منتجات.txt"
DAMAGES_FILE = "3_توالف.txt"
NOTES_FILE = "ملاحظات.txt"
ALERTS_FILE = "تنبيهات.txt"

HERE = os.path.dirname(os.path.abspath(__file__))


# ======================================================================
# 1) قراءة الإعدادات
# ======================================================================
def load_config(path=None):
    """يقرأ config.json ويرجّعه كـ dict، مع قيم افتراضية للإعدادات الاختيارية."""
    path = path or os.path.join(HERE, "config.json")
    if not os.path.exists(path):
        raise FileNotFoundError(
            "ملف config.json مش موجود. انسخ config.example.json باسم config.json وحط التوكن فيه.")
    with open(path, encoding="utf-8-sig") as f:
        cfg = json.load(f)

    cfg.setdefault("base_url", "https://food-erb.abdelrahman.aait-d.com/api/dashboard/")
    cfg.setdefault("output_qty_rule", "sum_of_materials")
    cfg.setdefault("grouping", "daily")
    cfg.setdefault("timezone_offset_hours", 3)   # توقيت السعودية
    cfg.setdefault("per_page", 100)
    cfg.setdefault("request_delay_seconds", 0.2)
    cfg.setdefault("exports_dir", "exports")
    cfg.setdefault("branches", {})

    if cfg["output_qty_rule"] not in ("sum_of_materials", "system"):
        raise ValueError('output_qty_rule لازم يكون "sum_of_materials" أو "system"')
    if cfg["grouping"] not in ("daily", "per_order"):
        raise ValueError('grouping لازم يكون "daily" أو "per_order"')
    return cfg


def load_code_map(path=None):
    """
    يقرأ code_map.csv ويرجّع dict: باركود النظام → رمز ترست.
    الأعمدة: باركود_النظام، رمز_ترست، ملاحظة
    """
    path = path or os.path.join(HERE, "code_map.csv")
    mapping = {}
    if not os.path.exists(path):
        return mapping
    # utf-8-sig عشان لو الملف انحفظ من Excel (فيه BOM)
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            barcode = (row.get("باركود_النظام") or "").strip()
            code = (row.get("رمز_ترست") or "").strip()
            if barcode and code:
                mapping[barcode] = code
    return mapping


# ======================================================================
# 2) دوال مساعدة صغيرة
# ======================================================================
def parse_day(text):
    """يحوّل "06/12/2026" (يوم/شهر/سنة) لتاريخ. وبيقبل كمان "2026-12-06"."""
    text = text.strip()
    for fmt in ("%d/%m/%Y", "%Y-%m-%d", "%d-%m-%Y"):
        try:
            return datetime.strptime(text, fmt).date()
        except ValueError:
            pass
    raise ValueError(f"التاريخ مش مفهوم: {text} (اكتبه هيك: 06/12/2026)")


def record_day(value, tz_hours):
    """
    يطلّع "اليوم" من تاريخ السجل (مثل created_at).
    إذا التاريخ فيه توقيت عالمي (Z أو +00:00) بنحوّله لتوقيتنا المحلي أول،
    عشان طلب الساعة 11 بالليل ما يروح على اليوم الغلط.
    """
    if not value:
        return None
    s = str(value).strip()

    # صيغة يوم/شهر/سنة
    m = re.match(r"^(\d{1,2})[/-](\d{1,2})[/-](\d{4})", s)
    if m:
        return date(int(m.group(3)), int(m.group(2)), int(m.group(1)))

    m = re.match(r"^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?)?\s*(Z|[+-]\d{2}:?\d{2})?$", s)
    if not m:
        return None
    y, mo, d = int(m.group(1)), int(m.group(2)), int(m.group(3))
    if m.group(4) is None or m.group(7) is None:
        # بدون ساعة أو بدون منطقة زمنية: بنعتبره توقيت محلي جاهز
        return date(y, mo, d)

    dt = datetime(y, mo, d, int(m.group(4)), int(m.group(5)), int(m.group(6) or 0))
    tz = m.group(7)
    if tz == "Z":
        offset = timedelta(0)
    else:
        sign = 1 if tz[0] == "+" else -1
        tz = tz[1:].replace(":", "")
        offset = sign * timedelta(hours=int(tz[:2]), minutes=int(tz[2:]))
    dt = dt.replace(tzinfo=timezone(offset))
    return dt.astimezone(timezone(timedelta(hours=tz_hours))).date()


def to_decimal(value):
    """يحوّل الكمية لرقم Decimal (أدق من float). يرجّع None إذا مش رقم."""
    if value is None or value == "":
        return None
    try:
        return Decimal(str(value).replace(",", "").strip())
    except InvalidOperation:
        return None


def fmt_qty(q):
    """يكتب الكمية بحد أقصى 3 خانات عشرية وبدون أصفار زايدة: 1.500 → 1.5"""
    q = q.quantize(Decimal("0.001"), rounding=ROUND_HALF_UP)
    s = format(q, "f")
    if "." in s:
        s = s.rstrip("0").rstrip(".")
    return s


def first(d, *keys):
    """يرجّع أول قيمة موجودة من مجموعة مفاتيح (لأنه أسماء الحقول ممكن تختلف شوي)."""
    if not isinstance(d, dict):
        return None
    for k in keys:
        if d.get(k) not in (None, ""):
            return d[k]
    return None


def branch_of(record):
    """رقم الفرع من السجل: branch.id أو branch_id."""
    b = record.get("branch")
    if isinstance(b, dict) and b.get("id") is not None:
        return str(b["id"])
    if record.get("branch_id") is not None:
        return str(record["branch_id"])
    return None


def safe_name(name):
    """يشيل الرموز الممنوعة بأسماء المجلدات بويندوز."""
    return re.sub(r'[\\/:*?"<>|]', "-", str(name)).strip() or "فرع"


def id_range(ids):
    """[156, 157, 168] → "156–168" ، [156] → "156" """
    nums = sorted(ids, key=lambda x: (int(x) if str(x).isdigit() else 0, str(x)))
    if not nums:
        return ""
    if len(nums) == 1:
        return str(nums[0])
    return f"{nums[0]}–{nums[-1]}"


# ======================================================================
# 3) المجمّع: بيجمع الكميات حسب رمز ترست
# ======================================================================
class Collector:
    """يجمّع كميات الأصناف: كل رمز ترست بسطر واحد."""

    def __init__(self):
        self.totals = OrderedDict()   # رمز ترست → مجموع الكمية
        self.barcodes = {}            # رمز ترست → الباركودات اللي انجمعت فيه (للتنبيهات)

    def add(self, code, qty, barcode):
        self.totals[code] = self.totals.get(code, Decimal(0)) + qty
        self.barcodes.setdefault(code, set()).add(barcode)


class Alerts:
    """قائمة التنبيهات، بدون تكرار."""

    def __init__(self):
        self.items = OrderedDict()  # نص التنبيه → المصادر (أرقام الأوامر)

    def add(self, text, source=None):
        self.items.setdefault(text, [])
        if source and source not in self.items[text]:
            self.items[text].append(source)

    def lines(self):
        out = []
        for text, sources in self.items.items():
            if sources:
                shown = "، ".join(sources[:10]) + (" ..." if len(sources) > 10 else "")
                out.append(f"{text}  ← {shown}")
            else:
                out.append(text)
        return out


class Mapper:
    """يحوّل باركود النظام لرمز ترست حسب القواعد."""

    def __init__(self, code_map, alerts):
        self.code_map = code_map
        self.alerts = alerts

    def code(self, barcode, source, name=None):
        label = f" ({name})" if name else ""
        if not barcode:
            self.alerts.add(f"⚠️ صنف بدون باركود{label} — ما انحسب", source)
            return None
        barcode = str(barcode).strip()
        if barcode in self.code_map:          # 1) موجود بالجدول
            return self.code_map[barcode]
        if barcode.upper().startswith("CUT-"):  # 2) CUT- ومش موجود: تنبيه
            self.alerts.add(f"⚠️ باركود {barcode}{label} ما إله رمز ترست بـ code_map.csv — ما انحسب", source)
            return None
        return barcode                         # 3) غير هيك: الباركود نفسه هو رمز ترست


# ======================================================================
# 4) التصدير
# ======================================================================
class Bucket:
    """مجموعة ملفات (لليوم كله، أو لأمر واحد إذا grouping = per_order)."""

    def __init__(self, folder):
        self.folder = folder
        self.raw = Collector()
        self.products = Collector()
        self.production_ids = []
        self.cutting_ids = []


def run_export(cfg, branch_id, day, code_map=None, log=print, api=None):
    """
    التصدير كامل لفرع ويوم واحد.
      cfg       : الإعدادات من config.json
      branch_id : رقم الفرع بالنظام (مثلًا "17")
      day       : تاريخ (date)
    بيرجّع dict فيه الملخص.
    """
    branch_id = str(branch_id)
    branch = cfg["branches"].get(branch_id)
    if not branch:
        raise ValueError(f"الفرع {branch_id} مش موجود بـ config.json")
    branch_name = branch.get("name", branch_id)
    store = branch.get("trust_store", "")
    tz = cfg["timezone_offset_hours"]
    day_text = day.strftime("%d/%m/%Y")

    if api is None:
        token = (cfg.get("token") or "").strip()
        if not token or token.startswith("ضع"):
            raise ValueError("التوكن فاضي. حطه بملف config.json بخانة token")
        api = FactoryApi(cfg["base_url"], token, per_page=cfg["per_page"],
                         request_delay=cfg["request_delay_seconds"], log=log)
    if code_map is None:
        code_map = load_code_map()

    alerts = Alerts()
    mapper = Mapper(code_map, alerts)

    # مجلد الحفظ: exports/<الفرع>/<التاريخ>/
    exports_dir = cfg["exports_dir"]
    if not os.path.isabs(exports_dir):
        exports_dir = os.path.join(HERE, exports_dir)
    out_dir = os.path.join(exports_dir, safe_name(branch_name), day.strftime("%Y-%m-%d"))

    per_order = cfg["grouping"] == "per_order"
    daily = Bucket(out_dir)
    buckets = [daily]
    damages_col = Collector()
    damage_count = 0

    def bucket_for(kind, oid):
        if not per_order:
            return daily
        b = Bucket(os.path.join(out_dir, f"{kind}_{oid}"))
        buckets.append(b)
        return b

    def same_day_branch(rec, *date_keys):
        return branch_of(rec) == branch_id and record_day(first(rec, *date_keys), tz) == day

    # ---------------- أوامر الإنتاج ----------------
    log("🔎 جلب أوامر الإنتاج...")
    orders = [o for o in api.production_orders() if same_day_branch(o, "created_at")]
    log(f"   لقينا {len(orders)} أمر إنتاج لهاليوم والفرع")

    for o in orders:
        oid = o.get("id")
        src = f"أمر إنتاج {oid}"
        detail = api.production_order(oid) or {}
        b = bucket_for("أمر_إنتاج", oid)
        b.production_ids.append(oid)

        # المواد المسحوبة → مواد خام
        materials_total = Decimal(0)
        for m in detail.get("products") or []:
            prod = m.get("product") or {}
            pid = prod.get("id", m.get("product_id"))
            qty = to_decimal(m.get("used_quantity"))
            if qty is None:
                alerts.add(f"⚠️ مادة رقم {pid} بدون used_quantity — ما انحسبت", src)
                continue
            barcode = prod.get("barcode") or api.product_barcode(pid)
            code = mapper.code(barcode, src, prod.get("name"))
            if code is not None:
                b.raw.add(code, qty, barcode)
            materials_total += qty

        # المنتج الناتج → منتجات
        out_pid = detail.get("output_product_id", o.get("output_product_id"))
        if not out_pid:
            alerts.add("⚠️ أمر إنتاج بدون output_product_id — الناتج ما انحسب", src)
            continue
        if cfg["output_qty_rule"] == "sum_of_materials":
            out_qty = materials_total
        else:  # "system": الكمية زي ما مسجلة بالنظام
            out_qty = to_decimal(first(detail, "output_quantity", "produced_quantity", "quantity"))
            if out_qty is None:
                alerts.add("⚠️ ما لقينا كمية الناتج بالنظام — الناتج ما انحسب", src)
                continue
        out_barcode = api.product_barcode(out_pid)
        code = mapper.code(out_barcode, src)
        if code is not None:
            b.products.add(code, out_qty, out_barcode)

    # ---------------- أوامر التقطيع ----------------
    log("🔎 جلب أوامر التقطيع...")
    cuts = [c for c in api.cutting_orders()
            if same_day_branch(c, "created_at", "cutting_date", "date")]
    log(f"   لقينا {len(cuts)} أمر تقطيع")

    for c in cuts:
        cid = c.get("id")
        src = f"أمر تقطيع {cid}"
        b = bucket_for("أمر_تقطيع", cid)
        b.cutting_ids.append(cid)

        # المدخل → مواد خام
        inp = c.get("input") or {}
        prod = inp.get("product") or {}
        qty = to_decimal(first(inp, "quantity", "weight"))
        if qty is None:
            alerts.add("⚠️ مدخل التقطيع بدون كمية — ما انحسب", src)
        else:
            code = mapper.code(prod.get("barcode"), src, prod.get("name"))
            if code is not None:
                b.raw.add(code, qty, prod.get("barcode"))

        # الأجزاء → منتجات
        for part in c.get("outputs") or []:
            pprod = part.get("product") or {}
            pqty = to_decimal(first(part, "weight", "quantity"))
            if pqty is None:
                alerts.add(f"⚠️ جزء تقطيع ({pprod.get('barcode')}) بدون وزن — ما انحسب", src)
                continue
            code = mapper.code(pprod.get("barcode"), src, pprod.get("name"))
            if code is not None:
                b.products.add(code, pqty, pprod.get("barcode"))

    # ---------------- التلفيات ----------------
    log("🔎 جلب التلفيات...")
    for d in api.damages():
        if not same_day_branch(d, "damage_date", "created_at"):
            continue
        damage_count += 1
        src = f"تالف {d.get('id')}"
        prod = d.get("product") or {}
        qty = to_decimal(d.get("quantity"))
        if qty is None:
            alerts.add("⚠️ تالف بدون كمية — ما انحسب", src)
            continue
        code = mapper.code(prod.get("barcode"), src, prod.get("name"))
        if code is not None:
            damages_col.add(code, qty, prod.get("barcode"))
    log(f"   لقينا {damage_count} سجل تالف")

    # ---------------- كتابة الملفات ----------------
    files = []
    for b in buckets:
        if b is not daily and not (b.raw.totals or b.products.totals):
            continue
        os.makedirs(b.folder, exist_ok=True)
        # بوضع per_order: المجلد الرئيسي فيه التوالف بس، والباقي بمجلد لكل أمر
        if not (per_order and b is daily):
            files.append(_write_trust_file(b.folder, RAW_FILE, b.raw, alerts))
            files.append(_write_trust_file(b.folder, PRODUCTS_FILE, b.products, alerts))
        if b is daily:
            files.append(_write_trust_file(b.folder, DAMAGES_FILE, damages_col, alerts))
        _write_notes(b, b is daily, branch_name, store, day_text)
    files = [(os.path.relpath(p, out_dir), n) for p, n in files]

    # تنبيهات.txt
    alert_lines = alerts.lines()
    _write_text(os.path.join(out_dir, ALERTS_FILE),
                alert_lines or ["✅ لا يوجد تنبيهات"])

    return {
        "folder": out_dir,
        "branch": branch_name,
        "store": store,
        "day": day_text,
        "production_orders": len(orders),
        "production_ids": [o.get("id") for o in orders],
        "cutting_orders": len(cuts),
        "damages": damage_count,
        "files": files,
        "alerts": alert_lines,
    }


def _write_trust_file(folder, name, col, alerts):
    """
    يكتب ملف استيراد ترست:
      رمز ترست <Tab> الكمية ، نهاية السطر CRLF، وبدون سطر فاضي بالآخر.
    الأصناف اللي مجموعها صفر أو سالب ما بتنكتب، وبتطلع بالتنبيهات.
    """
    lines = []
    for code in sorted(col.totals, key=str):
        qty = col.totals[code]
        if qty <= 0:
            bcs = "، ".join(sorted(str(x) for x in col.barcodes[code]))
            alerts.add(f"⚠️ {name}: الرمز {code} (باركود {bcs}) كميته {fmt_qty(qty)} — صفر أو سالبة، ما انكتب")
            continue
        lines.append(f"{code}\t{fmt_qty(qty)}")

    path = os.path.join(folder, name)
    # newline="" عشان بايثون ما يغيّر \r\n
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write("\r\n".join(lines))
    return path, len(lines)


def _write_notes(bucket, is_daily, branch_name, store, day_text):
    """يكتب ملاحظات.txt: نص جاهز للصق بخانة الملاحظات لكل سند."""
    parts = []
    if bucket.production_ids:
        parts.append(f"أوامر إنتاج {id_range(bucket.production_ids)}")
    if bucket.cutting_ids:
        parts.append(f"أوامر تقطيع {id_range(bucket.cutting_ids)}")
    orders_text = " + ".join(parts) or "لا يوجد أوامر"
    tail = f" · {branch_name} · {day_text}"

    sections = [
        (f"سند إخراج — مواد خام ({RAW_FILE})", f"مواد خام: {orders_text}{tail}"),
        (f"سند إدخال — منتجات ({PRODUCTS_FILE})", f"منتجات: {orders_text}{tail}"),
    ]
    if is_daily:
        sections.append((f"سند إخراج نوع توالف ({DAMAGES_FILE})", f"توالف{tail}"))

    lines = [f"المخزن بترست: {store}", ""]
    for title, note in sections:
        lines += [f"▪ {title}", note, ""]
    _write_text(os.path.join(bucket.folder, NOTES_FILE), lines[:-1])


def _write_text(path, lines):
    """ملف نص عادي (للملاحظات والتنبيهات)، بـ BOM عشان يفتح صح بالمفكرة وExcel."""
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        f.write("\r\n".join(lines))


# ======================================================================
# 5) نص الملخص
# ======================================================================
def summary_text(r):
    out = [
        f"📁 {r['folder']}",
        f"الفرع: {r['branch']}  ←  مخزن ترست: {r['store']}",
        f"التاريخ: {r['day']}",
        f"أوامر إنتاج: {r['production_orders']}"
        + (f" ({id_range(r['production_ids'])})" if r['production_ids'] else "")
        + f"  ·  أوامر تقطيع: {r['cutting_orders']}  ·  تلفيات: {r['damages']}",
        "",
        "الملفات:",
    ]
    for name, n in r["files"]:
        out.append(f"  • {name}: {n} سطر")
    out.append("")
    if r["alerts"]:
        out.append(f"التنبيهات ({len(r['alerts'])}):")
        out += [f"  {a}" for a in r["alerts"]]
    else:
        out.append("✅ لا يوجد تنبيهات")
    return "\n".join(out)
