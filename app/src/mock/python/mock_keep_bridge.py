"""In-memory fake of keep_bridge for the mock build variant only.

Same function names and JSON contract as keep_bridge.py. Simulates latency and
occasional network failures. Never packaged into the real or release builds.
"""

import json
import random
import time
import uuid

_failure_rate = 0.1
_forced_offline = False
_latency = (0.12, 0.45)
_signed_in = False
_dirty = False

_lists = {}
_order = []


def _now_ms():
    return int(time.time() * 1000)


def _seed():
    global _lists, _order
    _lists = {}
    _order = []
    t = _now_ms()

    def mk(title, shared, entries):
        slug = "".join(ch for ch in title.lower() if ch.isalnum())
        lid = "mock-" + slug
        items = []
        sort = 1_000_000
        for i, (text, checked) in enumerate(entries):
            items.append({
                "id": "mi-%s-%d" % (slug, i),
                "text": text,
                "checked": checked,
                "sort": sort,
                "updated": t - (i + 1) * 60_000,
                "deleted": False,
            })
            sort -= 10_000
        _lists[lid] = {"id": lid, "title": title, "shared": shared, "items": items}
        _order.append(lid)

    mk("Groceries", True, [
        ("Milk", False), ("Bread", False), ("Free-range eggs", False),
        ("Bananas", False), ("Cheddar cheese", False), ("Coffee beans", True),
        ("Washing-up liquid", True), ("Tomatoes", True),
    ])
    mk("Camping trip", False, [
        ("Tent pegs", False), ("Head torch batteries", False), ("Marshmallows", False),
        ("A very long item name that should wrap neatly onto several lines without "
         "overflowing the row or clipping the circle on small screens", False),
    ])
    mk("Empty list", False, [])
    many = [("Item %d" % (i + 1), i % 5 == 0) for i in range(220)]
    mk("Big list (220)", False, many)


_seed()


def _ok(**kw):
    kw["ok"] = True
    return json.dumps(kw)


def _fail(code, message):
    return json.dumps({"ok": False, "code": code, "message": message})


def _wait():
    time.sleep(random.uniform(*_latency))


def _network_ok():
    if _forced_offline:
        return False
    return random.random() >= _failure_rate


# ---------------------------------------------------------------- test controls

def configure(failure_rate, forced_offline, reseed):
    global _failure_rate, _forced_offline
    _failure_rate = float(failure_rate)
    _forced_offline = bool(forced_offline)
    if reseed:
        _seed()
    return _ok()


# ---------------------------------------------------------------- auth

def exchange(email, oauth_token, android_id):
    _wait()
    return _ok(master_token="mock-master-token")


def master_login(email, password, android_id):
    _wait()
    if not password:
        return _fail("auth", "Sign-in refused (BadAuthentication)")
    return _ok(master_token="mock-master-token")


def login(email, master_token, android_id, state_path):
    global _signed_in
    _wait()
    if master_token != "mock-master-token":
        return _fail("auth", "Sign-in expired")
    _signed_in = True
    if _forced_offline:
        return _ok(offline=True)
    return _ok(offline=False)


def logout():
    global _signed_in
    _signed_in = False
    return _ok()


# ---------------------------------------------------------------- data

def sync():
    global _dirty
    _wait()
    if not _signed_in:
        return _fail("auth", "Not signed in")
    if not _network_ok():
        return _fail("network", "No connection to Google")
    _dirty = False
    return _ok()


def lists():
    return _ok(lists=[
        {"id": _lists[i]["id"], "title": _lists[i]["title"], "shared": _lists[i]["shared"]}
        for i in _order if i in _lists
    ])


def _get(list_id):
    return _lists.get(list_id)


def items(list_id):
    lst = _get(list_id)
    if lst is None:
        return _fail("missing", "List not found")
    out = [
        {k: v for k, v in it.items() if k != "deleted"}
        for it in sorted(lst["items"], key=lambda x: -x["sort"]) if not it["deleted"]
    ]
    return _ok(title=lst["title"], items=out)


def add(list_id, text):
    global _dirty
    lst = _get(list_id)
    if lst is None:
        return _fail("missing", "List not found")
    low = min([it["sort"] for it in lst["items"]] or [1_000_000])
    it = {
        "id": "mi-" + uuid.uuid4().hex[:10],
        "text": text,
        "checked": False,
        "sort": low - 10_000,
        "updated": _now_ms(),
        "deleted": False,
    }
    lst["items"].append(it)
    _dirty = True
    return _ok(item={k: v for k, v in it.items() if k != "deleted"})


def toggle(list_id, item_id, checked):
    global _dirty
    lst = _get(list_id)
    if lst is None:
        return _fail("missing", "List not found")
    for it in lst["items"]:
        if it["id"] == item_id and not it["deleted"]:
            it["checked"] = bool(checked)
            it["updated"] = _now_ms()
            _dirty = True
            return _ok(item={k: v for k, v in it.items() if k != "deleted"})
    return _ok(item=None)


def delete(list_id, item_id):
    global _dirty
    lst = _get(list_id)
    if lst is None:
        return _fail("missing", "List not found")
    for it in lst["items"]:
        if it["id"] == item_id:
            it["deleted"] = True
            _dirty = True
            return _ok()
    return _ok()


def create(title):
    lid = "mock-" + uuid.uuid4().hex[:8]
    _lists[lid] = {"id": lid, "title": title, "shared": False, "items": []}
    _order.insert(0, lid)
    return _ok(list={"id": lid, "title": title, "shared": False})


def remove_list(list_id):
    """Test control: simulate a shared list deleted by its owner."""
    _lists.pop(list_id, None)
    return _ok()
