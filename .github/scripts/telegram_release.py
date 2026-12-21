#!/usr/bin/env python3
"""Announce APK releases (GitHub Releases) to a Telegram group."""
import glob
import hashlib
import html
import json
import os
import sys


def need(name):
    return os.environ.get(name, "").strip()


def ensure_requests():
    try:
        import requests  # noqa: F401
        return __import__("requests")
    except ImportError:
        os.system(f'"{sys.executable}" -m pip install --quiet requests')
        import requests
        return requests


requests = ensure_requests()

TOKEN = need("TELEGRAM_BOT_TOKEN")
CHAT_ID = need("TELEGRAM_CHAT_ID")
THREAD_ID = need("TELEGRAM_THREAD_ID")
APP_NAME = need("APP_NAME") or "LIGHT"
TAG = need("RELEASE_TAG")
REPO = need("REPO_SLUG")
APK_PATH = need("APK_PATH")
APK_GLOB = need("APK_GLOB")

if not TOKEN or not CHAT_ID:
    print("TELEGRAM_BOT_TOKEN / TELEGRAM_CHAT_ID not set; skipping Telegram post.")
    sys.exit(0)

if not TAG or not REPO:
    print("RELEASE_TAG / REPO_SLUG empty; skipping Telegram post.")
    sys.exit(0)


def find_apk():
    if APK_PATH and os.path.isfile(APK_PATH):
        return APK_PATH
    if APK_GLOB:
        matches = [
            p for p in sorted(glob.glob(APK_GLOB, recursive=True))
            if os.path.isfile(p)
        ]
        if matches:
            return matches[0]
    for pat in ("*.apk", "release-artifacts/*.apk", "release/*.apk", "dist/*.apk"):
        matches = [p for p in sorted(glob.glob(pat)) if os.path.isfile(p)]
        if matches:
            return matches[0]
    return None


apk = find_apk()
release_url = f"https://github.com/{REPO}/releases/tag/{TAG}"
apk_url = release_url

if apk:
    name = os.path.basename(apk)
    size_bytes = os.path.getsize(apk)
    with open(apk, "rb") as fh:
        sha = hashlib.sha256(fh.read()).hexdigest()
    apk_url = f"https://github.com/{REPO}/releases/download/{TAG}/{name}"
    size_label = (
        f"{size_bytes / (1024 * 1024):.1f} MB"
        if size_bytes >= 1024 * 1024
        else f"{size_bytes / 1024:.0f} KB"
    )
    lines = [
        f"<b>🚀 {html.escape(APP_NAME)} {html.escape(TAG)} Released!</b>",
        "",
        f"📦 <b>File:</b> <code>{html.escape(name)}</code> ({size_label})",
        f"🔐 <b>SHA-256:</b> <code>{sha[:24]}…</code>",
        "",
        f'🔗 <a href="{html.escape(release_url)}">View release notes on GitHub</a>',
    ]
else:
    lines = [
        f"<b>🚀 {html.escape(APP_NAME)} {html.escape(TAG)} Released!</b>",
        "",
        "APK is not available on the runner — check the GitHub release.",
        f'🔗 <a href="{html.escape(release_url)}">Open GitHub Release</a>',
    ]

caption = "\n".join(lines)
keyboard = {
    "inline_keyboard": [[
        {"text": "📥 Download APK", "url": apk_url},
        {"text": "📋 Release Notes", "url": release_url},
    ]]
}
extra = {"message_thread_id": int(THREAD_ID)} if THREAD_ID.isdigit() else {}
api = f"https://api.telegram.org/bot{TOKEN}"


def post_document():
    data = {
        "chat_id": CHAT_ID,
        "parse_mode": "HTML",
        "caption": caption,
        "reply_markup": json.dumps(keyboard),
        **extra,
    }
    with open(apk, "rb") as fh:
        resp = requests.post(
            f"{api}/sendDocument",
            data=data,
            files={"document": (name, fh, "application/vnd.android.package-archive")},
            timeout=120,
        )
    try:
        payload = resp.json()
    except Exception:
        payload = {"ok": False, "description": resp.text[:300]}
    return bool(resp.ok and payload.get("ok")), payload


def post_message():
    body = {
        "chat_id": CHAT_ID,
        "parse_mode": "HTML",
        "text": caption,
        "reply_markup": keyboard,
        "disable_web_page_preview": False,
        **extra,
    }
    resp = requests.post(f"{api}/sendMessage", json=body, timeout=30)
    try:
        payload = resp.json()
    except Exception:
        payload = {"ok": False, "description": resp.text[:300]}
    return bool(resp.ok and payload.get("ok")), payload


sent = False
if apk and os.path.getsize(apk) <= 49 * 1024 * 1024:
    ok, payload = post_document()
    if ok:
        sent = True
        print("APK sent to Telegram:", payload.get("result", {}).get("message_id"))
    else:
        print("sendDocument failed, falling back to sendMessage:", payload)

if not sent:
    ok, payload = post_message()
    if not ok:
        print(f"::warning::Failed to post release to Telegram: {payload}")
        sys.exit(0)
    print("Release message sent to Telegram:", payload.get("result", {}).get("message_id"))
