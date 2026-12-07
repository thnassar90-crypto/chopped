# -*- coding: utf-8 -*-
"""
mock_server.py — سيرفر وهمي للتجربة بدون إنترنت وبدون توكن حقيقي.
بيقلّد شكل API نظام التصنيع (بيانات مخترعة)، وبيرجّع 429 أحيانًا عشان نجرّب إعادة المحاولة.

    python test/mock_server.py          ← بيشتغل على http://127.0.0.1:8765/
    python app.py --cli --branch 17 --date 06/12/2026 --config test/config.mock.json
"""
import json
import re
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlparse

PRODUCTS = {
    1: {"id": 1, "name": "صدر دجاج", "barcode": "1001"},
    2: {"id": 2, "name": "بهارات", "barcode": "1002"},
    3: {"id": 3, "name": "شاورما دجاج (ناتج)", "barcode": "2001"},
    4: {"id": 4, "name": "خبز", "barcode": "1003"},
    5: {"id": 5, "name": "صنف بدون باركود", "barcode": None},
}

def order(i, created, branch, out_pid, mats):
    return {"id": i, "created_at": created, "branch": {"id": branch, "name": "x"},
            "output_product_id": out_pid, "quantity": 1,
            "products": [{"product": {"id": p, "name": PRODUCTS[p]["name"]}, "used_quantity": q}
                         for p, q in mats]}

ORDERS = [
    order(156, "2026-12-06T06:10:00.000000Z", 17, 3, [(1, 10.5), (2, 0.25)]),
    order(160, "2026-12-06 14:00:00", 17, 3, [(1, 4.1235), (2, "0.1")]),
    order(168, "2026-12-06T20:30:00.000000Z", 17, 3, [(1, 2), (5, 1)]),   # 23:30 بتوقيت السعودية
    order(170, "2026-12-06T21:30:00.000000Z", 17, 3, [(1, 99)]),          # 00:30 يوم 7 → برا
    order(157, "2026-12-06 10:00:00", 14, 3, [(1, 50)]),                  # فرع ثاني → برا
    order(150, "2026-12-05 10:00:00", 17, 3, [(1, 50)]),                  # يوم ثاني → برا
]
DAMAGES = [
    {"id": 1, "product": {"barcode": "1001", "name": "صدر دجاج"}, "quantity": 1.2, "damage_date": "2026-12-06", "branch": {"id": 17}},
    {"id": 2, "product": {"barcode": "1001"}, "quantity": "0.3", "damage_date": "2026-12-06", "branch": {"id": 17}},
    {"id": 3, "product": {"barcode": "1003"}, "quantity": 0, "damage_date": "2026-12-06", "branch": {"id": 17}},
    {"id": 4, "product": {"barcode": "1003"}, "quantity": 5, "damage_date": "2026-12-06", "branch": {"id": 14}},
]
CUTS = [
    {"id": 31, "created_at": "2026-12-06 09:00:00", "branch": {"id": 17},
     "input": {"product": {"barcode": "CHICKEN-WHOLE"}, "quantity": 20},
     "outputs": [{"product": {"barcode": "1001"}, "weight": 12.4},
                 {"product": {"barcode": "CUT-CHICKEN-BONE"}, "weight": 5.1},
                 {"product": {"barcode": "CUT-CHICKEN-SKIN"}, "weight": 1.9},
                 {"product": {"barcode": "CUT-CHICKEN-FAT"}, "weight": 0.6}]},
]

calls = {"n": 0}

class H(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def send(self, code, body, headers=None):
        data = json.dumps(body, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.headers.get("Authorization") != "Bearer test-token":
            return self.send(401, {"message": "Unauthenticated"})
        calls["n"] += 1
        if calls["n"] % 7 == 0:   # كل سابع طلب: 429
            return self.send(429, {"message": "Too Many Attempts."}, {"Retry-After": "1"})
        u = urlparse(self.path)
        q = parse_qs(u.query)
        path = u.path.replace("/api/dashboard/", "")
        page, per = int(q.get("page", [1])[0]), int(q.get("per_page", [100])[0])
        lists = {"production-orders": ORDERS, "damages": DAMAGES, "cutting-orders": CUTS}
        if path in lists:
            per = 2  # صفحات صغيرة عشان نجرّب التنقل بين الصفحات
            items = lists[path]
            last = max(1, -(-len(items) // per))
            return self.send(200, {"data": items[(page - 1) * per: page * per],
                                   "meta": {"current_page": page, "last_page": last}})
        m = re.match(r"production-orders/(\d+)$", path)
        if m:
            o = next((x for x in ORDERS if x["id"] == int(m.group(1))), None)
            return self.send(200, {"data": o}) if o else self.send(404, {})
        m = re.match(r"products/(\d+)$", path)
        if m and int(m.group(1)) in PRODUCTS:
            return self.send(200, {"data": PRODUCTS[int(m.group(1))]})
        self.send(404, {"message": "not found"})

if __name__ == "__main__":
    print("mock server on http://127.0.0.1:8765/api/dashboard/")
    HTTPServer(("127.0.0.1", 8765), H).serve_forever()
