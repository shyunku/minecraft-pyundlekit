"""Discord alerts of the Minecraft host. Installed to /usr/local/lib/pyundle-ops and used by the mc-* scripts.

An alert says what happened, why, how things are now and whether the owner has to do anything. Everything
sent goes through clean(), which drops addresses, web hooks and passwords and cuts paths to file names.
"""
import ipaddress
import json
import os
import re
import shlex
import subprocess
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone

ENV_FILE = os.environ.get("MC_DISCORD_ENV", "/etc/mc-discord.env")
SERVER = "/opt/minecraft/server"
BACKUPS = "/opt/minecraft/backups"
STATE = "/var/lib/mc-watch"
KST = timezone(timedelta(hours=9))
COLORS = {"bad": 15158332, "warn": 15105570, "ok": 3066993, "info": 3447003}


# ---- sending ----

def clean(text):
    text = str(text).replace("\x1b", "")
    text = re.sub(r"\[[0-9;]*m", "", text)
    text = re.sub(r"https?://\S*(?:webhook|token|key)\S*", "<주소>", text, flags=re.I)
    text = re.sub(r"(?i)\b(password|passwd|secret|token)\b\s*[=:]\s*\S+", r"\1=<숨김>", text)
    text = re.sub(r"/?\b(?:\d{1,3}\.){3}\d{1,3}\b(?::\d+)?", "<주소>", text)
    text = re.sub(r"\[?(?<![\w:.])[0-9a-f:]*:[0-9a-f:]*:[0-9a-f:]*(?![\w])\]?(?::\d+)?", hide_v6, text, flags=re.I)
    # /opt/a/b.txt and world/a/b.mca become b.txt and b.mca
    return re.sub(r"(?<![\w/:])/?(?:[\w.@+-]+/){2,}([\w.@+-]+)", r"\1", text)


def hide_v6(match):
    """Replaces an IPv6 address; a time like 09:00:00 stays."""
    found = match[0]
    try:
        ipaddress.IPv6Address(re.sub(r"^\[|\](?::\d+)?$", "", found))
    except ValueError:
        return found
    return "<주소>"


def cut(text, limit):
    text = clean(text).strip()
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"


def build(title, text, fields=(), color=COLORS["bad"]):
    """The web hook's JSON, inside Discord's limits (title 256, text 4096, field 256/1024, 25 fields, 6000 in all)."""
    embed = {"color": color, "timestamp": datetime.now(timezone.utc).isoformat(timespec="seconds")}
    left = 5900
    if title:
        embed["title"] = cut(title, 256)
        left -= len(embed["title"])
    if text:
        embed["description"] = cut(text, 4096 if not fields else 2000)
        left -= len(embed["description"])
    shown = []
    for name, value in list(fields)[:25]:
        name, value = cut(name, 256) or "-", str(value)
        room = min(1024, left - len(name))
        if room < 20:
            break
        value = cut_block(value, room) if value.startswith("```") else cut(value, room) or "-"
        left -= len(name) + len(value)
        # short facts sit next to each other, long ones get their own line
        shown.append({"name": name, "value": value, "inline": len(value) <= 40 and "\n" not in value})
    if shown:
        embed["fields"] = shown
    return {"username": "편들 서버", "allowed_mentions": {"parse": []}, "embeds": [embed]}


def code(lines, most=10, first=False):
    """The last lines of a program's output (or the first ones) as a code block that fits into a field;
    empty when there are none."""
    lines = [clean(line).rstrip().replace("```", "'''").replace("\t", "  ") for line in lines if line.strip()]
    lines = [line if len(line) <= 240 else line[:239] + "…" for line in lines]
    lines = lines[:most] if first else lines[-most:]
    while sum(len(line) + 1 for line in lines) > 1000:
        lines.pop(-1 if first else 0)
    return "```\n" + "\n".join(lines) + "\n```" if lines else ""


def cut_block(value, limit):
    inner = clean(value[3:-3].strip("\n"))
    room = limit - 9
    return "```\n" + (inner if len(inner) <= room else inner[: room - 1] + "…") + "\n```"


def web_hook():
    try:
        with open(ENV_FILE, encoding="utf-8") as file:
            for line in file:
                name, _, value = line.strip().removeprefix("export ").partition("=")
                if name == "DISCORD_WEBHOOK":
                    return "".join(shlex.split(value))
    except OSError:
        pass
    return ""


def send(title, text, fields=(), level="bad", color=None, tries=3):
    """Returns whether Discord took it. Never raises: an alert must not break what it reports on."""
    url = web_hook()
    if not url:
        return False
    body = json.dumps(build(title, text, fields, color or COLORS[level])).encode()
    request = urllib.request.Request(url, body, {"Content-Type": "application/json", "User-Agent": "pyundle-ops"})
    problem = ""
    for attempt in range(tries):
        if attempt:
            time.sleep(2 * attempt)
        try:
            with urllib.request.urlopen(request, timeout=8):
                return True
        except urllib.error.HTTPError as error:
            problem = f"HTTP {error.code}"
            if error.code not in (429, 500, 502, 503, 504):
                break
        except Exception as error:  # no network, time out, bad address
            problem = type(error).__name__
    log(f"Discord alert not sent ({problem}): {cut(title or text, 120)}")
    return False


def log(line):
    """One line in the journal, also when the caller throws its output away."""
    try:
        subprocess.run(["logger", "-t", "mc-notify", line], timeout=5, check=False)
    except (OSError, subprocess.SubprocessError):
        print(line, flush=True)


# ---- facts about the server ----

def run(*command, timeout=10):
    try:
        return subprocess.run(command, capture_output=True, text=True, errors="replace", timeout=timeout,
                              stdin=subprocess.DEVNULL, check=False).stdout
    except (OSError, subprocess.SubprocessError):
        return ""


def show(*names, unit="minecraft"):
    """systemd properties of a unit; times are epoch seconds."""
    out = run("systemctl", "show", unit, "--timestamp=unix", *(f"--property={name}" for name in names))
    return dict(line.split("=", 1) for line in out.splitlines() if "=" in line)


def epoch(value):
    return int(value[1:]) if re.fullmatch(r"@\d+", value or "") else 0


def server_log(invocation, count=20000):
    """[(time, line)] of one run of the server."""
    if not invocation:
        return []
    out = run("journalctl", f"_SYSTEMD_INVOCATION_ID={invocation}", "-n", str(count), "-o", "short-unix", "--no-pager", timeout=20)
    lines = []
    for raw in out.splitlines():
        match = re.match(r"(\d+)\.\d+ \S+ \S+?: (.*)", raw)
        if match:
            lines.append((int(match[1]), match[2]))
    return lines


def message(line):
    """A log line without its "[12:34:56 INFO]: " head."""
    return re.sub(r"^\[\d\d:\d\d:\d\d [A-Z]+\]: ", "", line)


def players_in(lines):
    """Who was online when the server began to stop (or at the last line)."""
    online = []
    for _, line in lines:
        text = message(line)
        if text == "Stopping server":
            break
        if match := re.fullmatch(r"(\w{1,16}) joined the game", text):
            online.append(match[1])
        elif (match := re.fullmatch(r"(\w{1,16}) left the game", text)) and match[1] in online:
            online.remove(match[1])
    return online


def mc(command):
    return clean(run("/usr/local/bin/mc", command))


def now_playing():
    match = re.search(r"There are (\d+)", mc("list"))
    return int(match[1]) if match else None


def tps():
    """(1, 5, 15 minute average) or None while the server is off."""
    values = re.findall(r"\d+(?:\.\d+)?", mc("tps").rpartition(":")[2])
    return tuple(float(value) for value in values[:3]) if len(values) >= 3 else None


def disk():
    """(free bytes, used percent) of the system disk, counted like df."""
    values = run("df", "-B1", "--output=avail,pcent", "/").split()[-2:]
    return (int(values[0]), int(values[1].rstrip("%"))) if len(values) == 2 and values[0].isdigit() else (0, 0)


def condition():
    """"켜짐 · 접속자 2명 · TPS 20.0" for "지금 서버"."""
    if show("ActiveState").get("ActiveState") != "active":
        return "꺼짐"
    playing, speed = now_playing(), tps()
    if playing is None and speed is None:
        return "켜져 있지만 대답이 없음"
    parts = ["켜짐"]
    if playing is not None:
        parts.append(f"접속자 {playing}명")
    if speed:
        parts.append(f"TPS {speed[0]:.1f}")
    return " · ".join(parts)


def facts(disk_too=True):
    """The fields every error alert ends with: when, how the server is, and the disk."""
    fields = [("시각", stamp()), ("지금 서버", condition())]
    if disk_too:
        free, used = disk()
        if free:
            fields.append(("디스크 남은 용량", f"{size(free)} ({used}% 사용)"))
    return fields


def version():
    """The version every player needs, "0.13"."""
    try:
        with open(f"{SERVER}/plugins/PyundleKit/config.yml", encoding="utf-8") as file:
            match = re.search(r"^\s*minVersion:\s*[\"']?(\d+\.\d+)", file.read(), re.M)
            return match[1] if match else ""
    except OSError:
        return ""


# ---- wording ----

def span(seconds):
    seconds = max(0, int(seconds))
    days, hours, minutes = seconds // 86400, seconds % 86400 // 3600, seconds % 3600 // 60
    if days:
        return f"{days}일 {hours}시간" if hours else f"{days}일"
    if hours:
        return f"{hours}시간 {minutes}분" if minutes else f"{hours}시간"
    if minutes:
        return f"{minutes}분" if minutes >= 5 or not seconds % 60 else f"{minutes}분 {seconds % 60}초"
    return f"{seconds}초"


def size(count):
    return f"{count / 1024 ** 3:.1f} GB" if count >= 1024 ** 3 else f"{count / 1024 ** 2:.0f} MB"


def clock(when):
    """"오늘 09:00", "어제 23:00", "12월 20일 09:00" in Korean time."""
    then, today = datetime.fromtimestamp(when, KST), datetime.now(KST).date()
    days = (today - then.date()).days
    day = {0: "오늘", 1: "어제", -1: "내일"}.get(days, f"{then.month}월 {then.day}일")
    return f"{day} {then:%H:%M}"


def stamp(when=None):
    then = datetime.fromtimestamp(time.time() if when is None else when, KST)
    return f"{then.month}월 {then.day}일 {then:%H:%M:%S} (한국 시간)"


def names(players):
    if not players:
        return "0명"
    more = f" 외 {len(players) - 8}명" if len(players) > 8 else ""
    return f"{len(players)}명 ({', '.join(players[:8])}{more})"


def read_number(path):
    try:
        with open(path, encoding="utf-8") as file:
            return int(file.read().split()[0])
    except (OSError, ValueError, IndexError):
        return 0


def read_file_time(name):
    """A time the backup scripts keep next to the archives, or 0."""
    return read_number(os.path.join(BACKUPS, name))


def read_state(name):
    return read_number(os.path.join(STATE, name))


def clear_state(name):
    try:
        os.unlink(os.path.join(STATE, name))
    except OSError:
        pass


def write_state(name, value):
    os.makedirs(STATE, exist_ok=True)
    with open(os.path.join(STATE, name), "w", encoding="utf-8") as file:
        file.write(f"{int(value)}\n")
