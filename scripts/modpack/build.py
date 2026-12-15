"""Builds the player modpack downloads from scripts/modpack/pack.json.

Outputs (default: .local/modpack/dist):
  pyundle-setup-<version>.bat  one-click installer for the official launcher
                               (setup.ps1 + pack lock + client mod jar in one file)
  pyundle-<version>.mrpack     Modrinth App / Prism Launcher pack

Usage: python scripts/modpack/build.py [out_dir]
"""
import base64
import hashlib
import io
import json
import struct
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent


def nbt_string(value: str) -> bytes:
    data = value.encode("utf-8")
    return struct.pack(">H", len(data)) + data


def servers_dat(name: str, address: str) -> bytes:
    entry = b"\x08" + nbt_string("ip") + nbt_string(address) + b"\x08" + nbt_string("name") + nbt_string(name) + b"\x00"
    return b"\x0a" + nbt_string("") + b"\x09" + nbt_string("servers") + b"\x0a" + struct.pack(">i", 1) + entry + b"\x00"


def main() -> None:
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / ".local" / "modpack" / "dist"
    out.mkdir(parents=True, exist_ok=True)
    pack = json.loads((HERE / "pack.json").read_text(encoding="utf-8"))
    jar = (ROOT / pack["client"]["path"]).read_bytes()
    pack["client"]["sha512"] = hashlib.sha512(jar).hexdigest()
    version = pack["packVersion"]

    # One-click installer: a .bat that runs the PowerShell part of its own file.
    lock = json.dumps({k: v for k, v in pack.items()}, ensure_ascii=False, separators=(",", ":"))
    script = (HERE / "setup.ps1").read_text(encoding="utf-8").replace("'__LOCK_JSON__'", "'" + lock.replace("'", "''") + "'")
    b64 = base64.b64encode(jar).decode("ascii")
    b64_lines = "\n".join(b64[i:i + 120] for i in range(0, len(b64), 120))
    header = "\n".join([
        "@echo off",
        "chcp 65001 >nul",
        'set "PYUNDLE_SELF=%~f0"',
        "powershell -NoProfile -ExecutionPolicy Bypass -Command \"$s=[IO.File]::ReadAllText($env:PYUNDLE_SELF,[Text.Encoding]::UTF8);"
        " $i=$s.IndexOf('#PS'+'-START'); & ([ScriptBlock]::Create($s.Substring($i)))\"",
        'set "PYUNDLE_RC=%errorlevel%"',
        # 10: handed over to a newer installer in its own window.
        'if "%PYUNDLE_RC%"=="10" exit /b 0',
        "echo.",
        "if not defined PYUNDLE_NO_PAUSE pause",
        "exit /b %PYUNDLE_RC%",
        "",
    ])
    body = "#PS-START\n" + script + "\n<#\n#JAR-BEGIN\n" + b64_lines + "\n#JAR-END\n#>\n"
    bat = out / f"pyundle-setup-{version}.bat"
    bat.write_bytes((header + body).replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8"))

    # Modrinth pack: outside mods are download references, our jar and the server list are overrides.
    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": version,
        "name": pack["profile"]["name"],
        "summary": f"{pack['server']['address']}",
        "files": [
            {
                "path": f"mods/{mod['filename']}",
                "hashes": {"sha1": mod["sha1"], "sha512": mod["sha512"]},
                "env": {"client": "required", "server": "unsupported"},
                "downloads": [mod["url"]],
                "fileSize": mod["size"],
            }
            for mod in pack["mods"]
        ],
        "dependencies": {"minecraft": pack["minecraft"], "fabric-loader": pack["fabricLoader"]},
    }
    mrpack = out / f"pyundle-{version}.mrpack"
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("modrinth.index.json", json.dumps(index, ensure_ascii=False, indent=2))
        z.writestr(f"overrides/mods/{pack['client']['filename']}", jar)
        z.writestr("overrides/servers.dat", servers_dat(pack["server"]["name"], pack["server"]["address"]))
    mrpack.write_bytes(buffer.getvalue())

    for path in (bat, mrpack):
        print(f"{path}  {path.stat().st_size:,} bytes")


if __name__ == "__main__":
    main()
