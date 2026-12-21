#!/usr/bin/env python3
"""Announce APK releases (GitHub Releases) to a Telegram group.

Auto-posting is OFF by default; enable it per repo with the repository
variable TELEGRAM_AUTO=1. You can always post manually via the
"Telegram Announce" workflow. A hidden marker in the release body stops
duplicate posts for the same release.
"""
import glob
import hashlib
import html
import json
import os
import re
import sys

MARKER = "<!-- telegram-release-posted -->"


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
NOTES_FILE = need("NOTES_FILE")
GH_TOKEN = need("GH_TOKEN")
FORCE_POST = need("FORCE_POST").lower() in ("1", "true", "yes", "on")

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


def fetch_release():
    if not GH_TOKEN:
        return {}
    try:
        resp = requests.get(
            f"https://api.github.com/repos/{REPO}/releases/tags/{TAG}",
            headers={
                "Authorization": f"Bearer {GH_TOKEN}",
                "Accept": "application/vnd.github+json",
            },
            timeout=30,
        )
        if resp.ok:
            return resp.json()
        print("Release fetch failed:", resp.status_code, resp.text[:200])
    except Exception as error:
        print("Release fetch failed:", error)
    return {}


def mark_release():
    release_id = release.get("id")
    if not GH_TOKEN or not release_id:
        return
    if MARKER in release_body:
        return
    try:
        resp = requests.patch(
            f"https://api.github.com/repos/{REPO}/releases/{release_id}",
            headers={
                "Authorization": f"Bearer {GH_TOKEN}",
                "Accept": "application/vnd.github+json",
            },
            json={"body": (release_body.rstrip() + "\n\n" + MARKER).strip()},
            timeout=30,
        )
        if not resp.ok:
            print("Mark release failed:", resp.status_code, resp.text[:200])
    except Exception as error:
        print("Mark release failed:", error)


def extract_bullets(body):
    if not body:
        return []
    english = re.search(
        r"<!--\s*update-notes:en\s*-->(.*?)<!--\s*/update-notes:en\s*-->",
        body,
        re.S,
    )
    if english:
        section = english.group(1)
    else:
        text = re.sub(r"<!--.*?-->", "", body, flags=re.S)
        lines = text.splitlines()
        heading = re.compile(
            r"^#{1,4}\s*(?:what'?s new|changelog|highlights|new in|features|update)",
            re.I,
        )
        start = None
        level = 0
        for index, line in enumerate(lines):
            stripped = line.strip()
            if heading.search(stripped):
                start = index + 1
                level = len(stripped) - len(stripped.lstrip("#"))
                break
        if start is None:
            section = text
        else:
            collected = []
            for line in lines[start:]:
                stripped = line.strip()
                if level and re.match(r"^#{1,%d}\s" % level, stripped):
                    break
                collected.append(line)
            section = "\n".join(collected)

    bullets = []
    for raw in section.splitlines():
        line = raw.strip()
        if not line.startswith(("- ", "* ")):
            continue
        line = line[2:].strip()
        if not line or line.startswith("http"):
            continue
        if re.match(r"^(signed with|version:|build:|consistent signing)", line, re.I):
            continue
        bullets.append(line)
    return bullets


def md_to_html(text):
    text = html.escape(text, quote=False)
    text = re.sub(
        r"\[([^\]]+)\]\((https?://[^)\s]+)\)",
        lambda m: f'<a href="{m.group(2)}">{m.group(1)}</a>',
        text,
    )
    text = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", text)
    text = re.sub(r"__([^_]+)__", r"<b>\1</b>", text)
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    return text


release = fetch_release()
release_body = release.get("body") or ""
if NOTES_FILE and os.path.isfile(NOTES_FILE):
    with open(NOTES_FILE, encoding="utf-8", errors="replace") as fh:
        notes_source = fh.read()
else:
    notes_source = release_body

if MARKER in release_body and not FORCE_POST:
    print("Release already announced on Telegram; skipping (set force to resend).")
    sys.exit(0)

apk = find_apk()
release_url = f"https://github.com/{REPO}/releases/tag/{TAG}"
apk_url = release_url
file_line = ""
sha_line = ""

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
    file_line = f"📦 <b>File:</b> <code>{html.escape(name)}</code> ({size_label})"
    sha_line = f"🔐 <b>SHA-256:</b> <code>{sha[:24]}…</code>"
else:
    file_line = "APK is not available on the runner — check the GitHub release."

header = f"<b>🚀 {html.escape(APP_NAME)} {html.escape(TAG)} Released!</b>"
footer = f'🔗 <a href="{html.escape(release_url)}">View release notes on GitHub</a>'

tail_lines = [line for line in (file_line, sha_line) if line]
tail = "\n".join(tail_lines + ["", footer])

MAX_CAPTION = 1024
notes_heading = "<b>🆕 What's New</b>"
budget = MAX_CAPTION - len(header) - len(tail) - len(notes_heading) - 8

notes_block = ""
bullets = extract_bullets(notes_source)
if bullets and budget > 80:
    rendered = []
    used = 0
    for bullet in bullets[:8]:
        line = "• " + md_to_html(bullet)
        if len(line) > 320:
            line = line[:319].rstrip() + "…"
        cost = len(line) + 1
        if used + cost > budget:
            if not rendered:
                rendered.append(line[: max(40, budget - 2)].rstrip() + "…")
            break
        rendered.append(line)
        used += cost
    if rendered:
        notes_block = notes_heading + "\n" + "\n".join(rendered)

if notes_block:
    caption = f"{header}\n\n{notes_block}\n\n{tail}"
else:
    caption = f"{header}\n\n{tail}"

if len(caption) > MAX_CAPTION:
    caption = caption[: MAX_CAPTION - 1] + "…"

if need("DRY_RUN").lower() in ("1", "true", "yes"):
    print("=== DRY RUN (not sent) ===")
    print(caption)
    print("=== length:", len(caption), "/", MAX_CAPTION, "===")
    sys.exit(0)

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

mark_release()
