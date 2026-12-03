"""Google Keep bridge. Every Keep call in the app goes through this module.

All public functions return a JSON string:
  {"ok": true, ...}                     on success
  {"ok": false, "code": C, "message": M} on failure, C in auth|network|missing|error

Tokens and passwords are never logged or echoed back in error messages.
gkeepapi 0.16.0 uses undocumented Google endpoints and may break at any time.
"""

import json
import os

import gkeepapi
import gpsoauth
import requests
from gkeepapi import exception as _exc
from gkeepapi import node as _node

_keep = None
_creds = None  # (email, master_token, device_id)
_authed = False
_state_path = None


# ---------------------------------------------------------------- helpers

def _ok(**kw):
    kw["ok"] = True
    return json.dumps(kw)


def _fail(code, message):
    return json.dumps({"ok": False, "code": code, "message": message})


def _classify(e):
    if isinstance(e, (requests.exceptions.ConnectionError, requests.exceptions.Timeout)):
        return "network", "No connection to Google"
    if isinstance(e, _exc.BrowserLoginRequiredException):
        return "auth", "Google needs a browser sign-in"
    if isinstance(e, _exc.LoginException):
        return "auth", "Sign-in failed or expired"
    if isinstance(e, _exc.APIException):
        if e.code in (401, 403):
            return "auth", "Sign-in expired"
        return "error", "Keep API error %s" % e.code
    if isinstance(e, KeyError):
        return "missing", "List not found"
    return "error", "%s" % type(e).__name__


def _safe(fn):
    def wrapper(*args):
        try:
            return fn(*args)
        except Exception as e:  # noqa: BLE001 - everything is reported to Kotlin
            code, msg = _classify(e)
            return _fail(code, msg)
    wrapper.__name__ = fn.__name__
    return wrapper


def _ms(dt):
    try:
        return int(dt.timestamp() * 1000)
    except Exception:  # noqa: BLE001
        return 0


def _all_nodes():
    out = []
    for n in _keep.all():
        out.append(n)
        out.extend(n.children)
    return out


def _save_state():
    if not _state_path or _keep is None:
        return
    try:
        state = _keep.dump()
        state["dirty_ids"] = [n.id for n in _all_nodes() if n.dirty]
        state["email"] = _creds[0] if _creds else None
        tmp = _state_path + ".tmp"
        with open(tmp, "w") as f:
            json.dump(state, f)
        os.replace(tmp, _state_path)
    except Exception:  # noqa: BLE001 - cache only
        pass


def _load_state(email):
    if not _state_path or not os.path.exists(_state_path):
        return None
    try:
        with open(_state_path) as f:
            state = json.load(f)
        if state.get("email") != email:
            return None
        return state
    except Exception:  # noqa: BLE001
        return None


def _restore(state):
    dirty = set(state.get("dirty_ids") or [])
    _keep.restore(state)
    # restore() clears dirty flags; re-mark edits that never reached Google.
    for n in _all_nodes():
        if n.id in dirty:
            n._dirty = True  # noqa: SLF001


def _get_list(list_id):
    n = _keep.get(list_id)
    if n is None or not isinstance(n, _node.List) or n.trashed or n.deleted or n.archived:
        raise KeyError(list_id)
    return n


def _find_item(lst, item_id):
    for it in lst.items:
        if it.id == item_id:
            return it
    return None  # deleted elsewhere: callers treat this as a no-op


def _item_json(it):
    return {
        "id": it.id,
        "text": it.text,
        "checked": bool(it.checked),
        "sort": int(it.sort) if it.sort is not None else 0,
        "updated": _ms(it.timestamps.updated),
    }


def _authenticate():
    """Load credentials into the existing Keep object without wiping local edits."""
    global _authed
    email, token, device_id = _creds
    auth = gkeepapi.APIAuth(_keep.OAUTH_SCOPES)
    auth.load(email, token, device_id)
    _keep.load(auth, None, True)
    _authed = True


# ---------------------------------------------------------------- auth

@_safe
def exchange(email, oauth_token, android_id):
    res = gpsoauth.exchange_token(email, oauth_token, android_id)
    token = res.get("Token")
    if not token:
        return _fail("auth", "Google did not return a token (%s)" % res.get("Error", "unknown"))
    return _ok(master_token=token)


@_safe
def master_login(email, password, android_id):
    res = gpsoauth.perform_master_login(email, password, android_id)
    token = res.get("Token")
    if not token:
        return _fail("auth", "Sign-in refused (%s)" % res.get("Error", "unknown"))
    return _ok(master_token=token)


@_safe
def login(email, master_token, android_id, state_path):
    """Authenticate and sync. Offline with a cached state: returns ok with offline=true."""
    global _keep, _creds, _authed, _state_path
    _state_path = state_path
    _creds = (email, master_token, android_id)
    _authed = False
    _keep = gkeepapi.Keep()
    state = _load_state(email)
    if state is not None:
        try:
            _restore(state)
        except Exception:  # noqa: BLE001 - stale or corrupt cache
            _keep = gkeepapi.Keep()
    try:
        _authenticate()
    except (requests.exceptions.ConnectionError, requests.exceptions.Timeout):
        if state is not None:
            return _ok(offline=True)
        raise
    _save_state()
    return _ok(offline=False)


def logout():
    global _keep, _creds, _authed
    _keep = None
    _creds = None
    _authed = False
    if _state_path and os.path.exists(_state_path):
        try:
            os.remove(_state_path)
        except OSError:
            pass
    return _ok()


# ---------------------------------------------------------------- data

@_safe
def sync():
    if _keep is None or _creds is None:
        return _fail("auth", "Not signed in")
    try:
        if not _authed:
            _authenticate()
        else:
            _keep.sync()
    finally:
        _save_state()
    return _ok()


@_safe
def lists():
    out = []
    for n in _keep.all():
        if isinstance(n, _node.List) and not n.trashed and not n.deleted and not n.archived:
            out.append({
                "id": n.id,
                "title": n.title or "",
                "shared": len(n.collaborators) > 0,
            })
    return _ok(lists=out)


@_safe
def items(list_id):
    lst = _get_list(list_id)
    out = [_item_json(it) for it in lst.items if not it.deleted]
    return _ok(title=lst.title or "", items=out)


@_safe
def add(list_id, text):
    lst = _get_list(list_id)
    it = lst.add(text, False, _node.NewListItemPlacementValue.Bottom)
    _save_state()
    return _ok(item=_item_json(it))


@_safe
def toggle(list_id, item_id, checked):
    lst = _get_list(list_id)
    it = _find_item(lst, item_id)
    if it is None:
        return _ok(item=None)
    it.checked = bool(checked)
    _save_state()
    return _ok(item=_item_json(it))


@_safe
def delete(list_id, item_id):
    lst = _get_list(list_id)
    it = _find_item(lst, item_id)
    if it is None:
        return _ok()
    it.delete()
    _save_state()
    return _ok()


@_safe
def create(title):
    n = _keep.createList(title, [])
    _save_state()
    return _ok(list={"id": n.id, "title": n.title or "", "shared": False})
