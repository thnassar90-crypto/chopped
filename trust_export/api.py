# -*- coding: utf-8 -*-
"""
api.py — كل شي له علاقة بالاتصال بـ API نظام التصنيع.

هون بس منجيب البيانات (بدون أي حسابات أو تجميع).
الحسابات والتجميع موجودة بـ export.py.

بنستخدم مكتبة urllib الجاهزة مع بايثون، عشان ما نحتاج نثبّت أي مكتبة إضافية.
"""

import json
import time
import urllib.error
import urllib.parse
import urllib.request


class ApiError(Exception):
    """خطأ من السيرفر (توكن غلط، رابط غلط، السيرفر واقف...)."""


class FactoryApi:
    """
    كلاس بسيط بيحكي مع API نظام التصنيع.

    مثال:
        api = FactoryApi(base_url, token)
        orders = api.list_all("production-orders")
    """

    def __init__(self, base_url, token, per_page=100, request_delay=0.2,
                 max_retries=6, timeout=30, log=print):
        # نتأكد إنه الرابط بينتهي بـ "/" عشان نركّب عليه بسهولة
        self.base_url = base_url.rstrip("/") + "/"
        self.token = token
        self.per_page = per_page
        self.request_delay = request_delay  # انتظار صغير بين كل طلب والثاني (ثواني)
        self.max_retries = max_retries      # كم مرة نعيد المحاولة إذا رجع 429
        self.timeout = timeout
        self.log = log                      # دالة لطباعة الرسائل (للواجهة أو الشاشة)
        self._product_cache = {}            # كاش المنتجات بالذاكرة: id → بيانات المنتج

    # ------------------------------------------------------------------
    # الطلب الأساسي (GET) مع إعادة المحاولة
    # ------------------------------------------------------------------
    def get(self, path, params=None):
        """يبعث طلب GET ويرجّع الرد كـ dict. بيعيد المحاولة إذا السيرفر رجّع 429."""
        url = self.base_url + path.lstrip("/")
        if params:
            url += "?" + urllib.parse.urlencode(params)

        headers = {
            "Authorization": "Bearer " + self.token,
            "Accept": "application/json",
        }

        wait = 2  # أول انتظار بالثواني، وبيتضاعف كل مرة
        for attempt in range(1, self.max_retries + 1):
            time.sleep(self.request_delay)
            req = urllib.request.Request(url, headers=headers, method="GET")
            try:
                with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                    return json.loads(resp.read().decode("utf-8"))

            except urllib.error.HTTPError as e:
                if e.code == 429 or e.code >= 500:
                    # كثرت الطلبات (429) أو السيرفر متضايق (5xx): نستنى ونعيد
                    retry_after = e.headers.get("Retry-After") if e.headers else None
                    try:
                        sleep_for = float(retry_after) if retry_after else wait
                    except ValueError:
                        sleep_for = wait
                    self.log(f"  ⏳ السيرفر رجّع {e.code} — انتظار {sleep_for:.0f} ثانية "
                             f"(محاولة {attempt} من {self.max_retries})")
                    time.sleep(sleep_for)
                    wait = min(wait * 2, 60)
                    continue
                if e.code == 401:
                    raise ApiError("التوكن غلط أو منتهي (401). صلّحه بملف config.json")
                if e.code == 404:
                    raise ApiError(f"الرابط مش موجود (404): {url}")
                raise ApiError(f"خطأ من السيرفر {e.code}: {url}")

            except urllib.error.URLError as e:
                # مشكلة إنترنت: نعيد المحاولة كمان
                self.log(f"  ⚠️ مشكلة اتصال: {e.reason} — إعادة المحاولة بعد {wait} ثانية")
                time.sleep(wait)
                wait = min(wait * 2, 60)

        raise ApiError(f"فشل الطلب بعد {self.max_retries} محاولات: {url}")

    # ------------------------------------------------------------------
    # جلب كل الصفحات
    # ------------------------------------------------------------------
    def list_all(self, path):
        """
        يجيب كل الصفحات من رابط فيه page و per_page، ويرجّع قائمة واحدة فيها كل العناصر.
        بيوقف لما توصل آخر صفحة أو تيجي صفحة فاضية.
        """
        items = []
        page = 1
        while True:
            data = self.get(path, {"page": page, "per_page": self.per_page})
            page_items = _extract_list(data)
            items.extend(page_items)

            last_page = _extract_last_page(data)
            self.log(f"  📄 {path}: صفحة {page}" + (f" من {last_page}" if last_page else "")
                     + f" ({len(page_items)} عنصر)")

            if not page_items:
                break
            if last_page is not None and page >= last_page:
                break
            if last_page is None and len(page_items) < self.per_page:
                break
            page += 1
        return items

    # ------------------------------------------------------------------
    # دوال جاهزة لكل نوع بيانات
    # ------------------------------------------------------------------
    def production_orders(self):
        return self.list_all("production-orders")

    def production_order(self, order_id):
        """تفاصيل أمر إنتاج واحد (فيها المواد products[])."""
        return _unwrap(self.get(f"production-orders/{order_id}"))

    def damages(self):
        return self.list_all("damages")

    def cutting_orders(self):
        return self.list_all("cutting-orders")

    def product(self, product_id):
        """بيانات منتج واحد، مع كاش: أول مرة بنجيبه من السيرفر، وبعدها من الذاكرة."""
        key = str(product_id)
        if key not in self._product_cache:
            self._product_cache[key] = _unwrap(self.get(f"products/{product_id}"))
        return self._product_cache[key]

    def product_barcode(self, product_id):
        """باركود المنتج حسب رقمه (أو None إذا ما إله باركود)."""
        if product_id in (None, ""):
            return None
        p = self.product(product_id) or {}
        return p.get("barcode")


# ----------------------------------------------------------------------
# دوال مساعدة: لأنه شكل الرد ممكن يختلف شوي (Laravel عادة بيحط البيانات جوّا data)
# ----------------------------------------------------------------------
def _unwrap(data):
    """إذا الرد شكله {"data": {...}} بنرجّع اللي جوّا data."""
    if isinstance(data, dict) and isinstance(data.get("data"), dict) \
            and "id" not in data:
        return data["data"]
    return data


def _extract_list(data):
    """نطلّع قائمة العناصر من الرد، مهما كان شكله."""
    if isinstance(data, list):
        return data
    if isinstance(data, dict):
        inner = data.get("data")
        if isinstance(inner, list):
            return inner
        if isinstance(inner, dict):
            for key in ("data", "items", "rows"):
                if isinstance(inner.get(key), list):
                    return inner[key]
        for key in ("items", "rows", "results"):
            if isinstance(data.get(key), list):
                return data[key]
    return []


def _extract_last_page(data):
    """نحاول نعرف رقم آخر صفحة من الرد (إذا موجود)."""
    if not isinstance(data, dict):
        return None
    places = [data, data.get("meta"), data.get("pagination")]
    if isinstance(data.get("data"), dict):
        places += [data["data"], data["data"].get("meta"), data["data"].get("pagination")]
    for place in places:
        if isinstance(place, dict):
            for key in ("last_page", "total_pages", "lastPage"):
                if place.get(key) is not None:
                    try:
                        return int(place[key])
                    except (TypeError, ValueError):
                        pass
    return None
