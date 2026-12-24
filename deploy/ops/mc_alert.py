"""Discord alerts of the Minecraft host. Installed to /usr/local/lib/pyundle-ops and used by the mc-* scripts.

Every alert has the same shape: a short title, the error as the program wrote it, and how the server is now.
Everything sent goes through clean(), which drops addresses, web hooks and passwords and cuts paths to file names.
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
from datetime import datetime, timezone

ENV_FILE = os.environ.get("MC_DISCORD_ENV", "/etc/mc-discord.env")
SERVER = "/opt/minecraft/server"
BACKUPS = "/opt/minecraft/backups"
STATE = "/var/lib/mc-watch"
COLORS = {"bad": 15158332, "warn": 15105570, "ok": 3066993, "info": 3447003}


# ---- sending ----

def clean(text):
    text = str(text).replace("\x1b", "")
    text = re.sub(r"\[[0-9;]*m", "", text)
    text = re.sub(r"https?://\S*(?:webhook|token|key)\S*", "<hidden>", text, flags=re.I)
    text = re.sub(r"(?i)\b(password|passwd|secret|token)\b\s*[=:]\s*\S+", r"\1=<hidden>", text)
    text = re.sub(r"/?\b(?:\d{1,3}\.){3}\d{1,3}\b(?::\d+)?", "<hidden>", text)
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
    return "<hidden>"


def cut(text, limit):
    text = clean(text).strip()
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"


def code(lines, limit=3500):
    """Program output as a code block. Of a long one the beginning and the end stay: Java names the real
    cause last, and so do most programs."""
    lines = [clean(line).rstrip().replace("```", "'''").replace("\t", "  ") for line in lines if line.strip()]
    lines = [line if len(line) <= 400 else line[:399] + "…" for line in lines]
    head, tail, room = [], [], limit
    while lines:
        # two lines of the end for each line of the beginning
        first = len(tail) >= 2 * (len(head) + 1)
        line = lines[0] if first else lines[-1]
        if len(line) + 1 > room:
            break
        room -= len(line) + 1
        if first:
            head.append(lines.pop(0))
        else:
            tail.insert(0, lines.pop())
    cut_out = [f"… {len(lines)} more lines …"] if lines else []
    shown = [*head, *cut_out, *tail]
    return "```\n" + "\n".join(shown) + "\n```" if shown else ""


def build(title, detail, state, color):
    """The web hook's JSON. Discord takes 256 characters of title, 4096 of text and 1024 in a field."""
    embed = {"title": cut(title, 256), "color": color, "timestamp": datetime.now(timezone.utc).isoformat(timespec="seconds"),
             "fields": [{"name": "서버 상태", "value": cut(state, 1024)}]}
    if text := code(detail):
        embed["description"] = text
    return {"username": "편들 서버", "allowed_mentions": {"parse": []}, "embeds": [embed]}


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


def send(title, detail=(), level="bad", color=None, tries=3, state=None):
    """detail: the lines of the error, unchanged. Returns whether Discord took it. Never raises: an alert
    must not break what it reports on."""
    url = web_hook()
    if not url:
        return False
    body = json.dumps(build(title, detail, state or server_state(), color or COLORS[level])).encode()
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
    log(f"Discord alert not sent ({problem}): {cut(title, 120)}")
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
        # PyundleKit hides "joined the game" and "left the game", so Paper's own lines are read. The address is hidden by now.
        if match := re.match(r"(\w{1,16})\[\S*\] logged in with entity id ", text):
            online.append(match[1])
        elif (match := re.match(r"(\w{1,16}) lost connection: ", text)) and match[1] in online:
            online.remove(match[1])
    return online


def mc(command):
    return clean(run("/usr/local/bin/mc", command))


def now_playing():
    """"3명 (A, B, C)", or "" when the server does not answer."""
    match = re.search(r"There are \d+ of a max of \d+ players online:(.*)", mc("list"))
    return names([name.strip() for name in match[1].split(",") if name.strip()]) if match else ""


def tps():
    """(1, 5, 15 minute average) or None while the server is off."""
    values = re.findall(r"\d+(?:\.\d+)?", mc("tps").rpartition(":")[2])
    return tuple(float(value) for value in values[:3]) if len(values) >= 3 else None


def disk():
    """(free bytes, used percent) of the system disk, counted like df."""
    values = run("df", "-B1", "--output=avail,pcent", "/").split()[-2:]
    return (int(values[0]), int(values[1].rstrip("%"))) if len(values) == 2 and values[0].isdigit() else (0, 0)


def memory():
    """(used by Minecraft, free on the machine) in bytes."""
    def read(path, name):
        try:
            with open(path, encoding="utf-8") as file:
                match = re.search(rf"^{name}:\s+(\d+) kB", file.read(), re.M)
                return int(match[1]) * 1024 if match else 0
        except OSError:
            return 0
    return read(f"/proc/{show('MainPID').get('MainPID') or 0}/status", "VmRSS"), read("/proc/meminfo", "MemAvailable")


def server_state(stopped=""):
    """How the server is now, one fact per line. stopped: what to say about a server that just went down."""
    unit = show("ActiveState", "ExecMainStartTimestamp")
    running = not stopped and unit.get("ActiveState") == "active"
    started = epoch(unit.get("ExecMainStartTimestamp"))
    lines = [f"켜짐 · {span(time.time() - started)}째" if running and started else "켜짐" if running else stopped or "꺼짐"]
    if running:
        playing, speed = now_playing(), tps()
        lines.append(f"접속자 {playing}" if playing else "명령에 대답 없음")
        if speed:
            lines.append(f"TPS {speed[0]:.1f} · 5분 평균 {speed[1]:.1f}")
    used, free = memory()
    parts = [f"마크 {size(used)}"] if used else []
    if free:
        parts.append(f"여유 {size(free)}")
    if parts:
        lines.append("메모리 " + " · ".join(parts))
    room, percent = disk()
    if room:
        lines.append(f"디스크 {percent}% 사용 · 여유 {size(room)}")
    return "\n".join(lines)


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
