"""Builds the player modpack downloads from scripts/modpack/pack.json.

Outputs (default: .local/modpack/dist):
  pyundle-kit-<version>.exe    the kit: installer window for the official launcher
                               (scripts/kit, with the pack lock and client mod jar inside)
  pyundle-setup-<version>.bat  bridge for installers before 0.6, which only look for this name:
                               downloads the kit of the same release and starts it
  pyundle-<version>.mrpack     Modrinth App / Prism Launcher pack

Usage: python scripts/modpack/build.py [out_dir]
"""
import hashlib
import io
import json
import shutil
import struct
import subprocess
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

    # The kit: a WPF exe built with the .NET SDK, with the lock and the client jar as resources.
    lock = json.dumps(pack, ensure_ascii=False, separators=(",", ":"))
    payload = ROOT / ".local" / "kit-payload"
    payload.mkdir(parents=True, exist_ok=True)
    (payload / "lock.json").write_text(lock, encoding="utf-8")
    (payload / "client.jar").write_bytes(jar)
    kit_dir = ROOT / "scripts" / "kit"
    subprocess.run(["dotnet", "build", str(kit_dir / "PyundleKit.csproj"), "-c", "Release", "-nologo", "-v", "q",
                    f"-p:KitVersion={version}", f"-p:KitPayload={payload}"], check=True)
    exe = out / f"pyundle-kit-{version}.exe"
    shutil.copyfile(kit_dir / "bin" / "Release" / "net48" / "pyundle-kit.exe", exe)

    # Bridge .bat: installers before 0.6 only update to pyundle-setup-X.Y.Z.bat. This one fetches the kit
    # from the same release and starts it; the kit then replaces the old installer file the player kept.
    short = version[:-2] if version.endswith(".0") else version
    url = f"https://github.com/shyunku/minecraft-pyundlekit/releases/download/v{short}-beta/{exe.name}"
    bridge = "\r\n".join([
        "@echo off",
        "chcp 65001 >nul",
        'set "PYUNDLE_ORIGIN=%~f0"',
        'if defined PYUNDLE_UPDATE_ORIGIN set "PYUNDLE_ORIGIN=%PYUNDLE_UPDATE_ORIGIN%"',
        "echo.",
        f"echo   편들 마크 서버 키트 {short} 받는 중...",
        f'if not defined PYUNDLE_KIT_URL set "PYUNDLE_KIT_URL={url}"',
        f'set "PYUNDLE_KIT=%TEMP%\\pyundle-kit-%RANDOM%%RANDOM%\\{exe.name}"',
        "powershell -NoProfile -ExecutionPolicy Bypass -Command \"[Net.ServicePointManager]::SecurityProtocol="
        "[Net.SecurityProtocolType]::Tls12; $ProgressPreference='SilentlyContinue';"
        " New-Item -ItemType Directory -Force (Split-Path $env:PYUNDLE_KIT) | Out-Null;"
        " Invoke-WebRequest -UseBasicParsing -Uri $env:PYUNDLE_KIT_URL -OutFile $env:PYUNDLE_KIT\"",
        "if errorlevel 1 goto failed",
        'start "" "%PYUNDLE_KIT%" --updated --origin "%PYUNDLE_ORIGIN%"',
        "exit /b 0",
        ":failed",
        "echo.",
        "echo   키트를 받지 못했어요. 인터넷 연결을 확인하거나",
        "echo   위키(mc-pyundle.shyunku.com)의 다운로드에서 키트를 새로 받아 주세요.",
        "echo.",
        "if not defined PYUNDLE_NO_PAUSE pause",
        "exit /b 1",
        "",
    ])
    bat = out / f"pyundle-setup-{version}.bat"
    bat.write_bytes(bridge.encode("utf-8"))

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

    for path in (exe, bat, mrpack):
        print(f"{path}  {path.stat().st_size:,} bytes")


if __name__ == "__main__":
    main()
