"""LAN media share; optional backup endpoint explicitly enabled by --backup-dir."""
import argparse
import hashlib
import ipaddress
import json
import os
import tempfile
import re
import secrets
import socket
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

FORMATS = {".mp4": "video/mp4", ".m4v": "video/mp4", ".mov": "video/quicktime", ".mkv": "video/x-matroska"}
MAX_FILES = 2000
ASSETS = {".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".srt": "application/x-subrip"}
MIMES = {**FORMATS, **ASSETS}

def safe_asset(root, directory, names):
    for name in names:
        candidate = directory / name
        if candidate.is_symlink() or not candidate.is_file():
            continue
        resolved = candidate.resolve()
        if resolved.is_relative_to(root) and resolved.stat().st_size <= 12 * 1024 * 1024:
            return resolved
    return None


GENERIC = {"anime", "animes", "videos", "video", "media", "library", "biblioteca", "downloads"}

def anime_folder(root, rel):
    folder = root
    parts = rel.parts[:-1]
    for index, part in enumerate(parts):
        folder = folder / part
        is_season = re.fullmatch(r"(?:season|temporada|s)[ _.-]*\d{1,3}", part, re.I)
        if is_season:
            return root.name, root
        if part.strip().lower() not in GENERIC:
            return part, folder
        # A generic folder can also be a legitimate album name. Preserve it
        # when it directly owns videos or a season, instead of treating that
        # season as an anime title.
        next_part = parts[index + 1] if index + 1 < len(parts) else ""
        if not next_part or re.fullmatch(r"(?:season|temporada|s)[ _.-]*\d{1,3}", next_part, re.I):
            return part, folder
    stem = Path(rel.name).stem
    stem = re.sub(r"^\[[^]]+\][ ._-]*", "", stem)
    stem = re.split(r"[ ._-]+(?:s\d{1,3}[ ._-]*e\d{1,4}|ep[ ._-]*\d{1,4}|e\d{1,4}|\d{1,3})(?:[ ._\[(-]|$)", stem, maxsplit=1, flags=re.I)[0].strip()
    return stem or Path(rel.name).stem, folder

def catalog(root):
    entries = []
    lookup = {}
    for path in sorted(root.rglob("*")):
        if len(entries) >= MAX_FILES:
            break
        if path.suffix.lower() not in FORMATS or path.is_symlink() or not path.is_file():
            continue
        real = path.resolve()
        if not real.is_relative_to(root):
            continue
        rel = real.relative_to(root)
        if any(part.startswith(".") for part in rel.parts):
            continue
        key = hashlib.sha256(rel.as_posix().encode()).hexdigest()[:32]
        title, album = anime_folder(root, rel)
        poster = safe_asset(root, album, ("poster.jpg", "poster.png", "cover.jpg", "cover.png", "folder.jpg"))
        banner = safe_asset(root, album, ("banner.jpg", "banner.png", "fanart.jpg", "background.jpg"))
        subtitle = safe_asset(root, real.parent, (real.stem + ".srt",))
        entries.append({"id": key, "title": title, "episode": rel.name,
                        "seasonFolder": rel.parts[-2] if len(rel.parts) > 2 else "",
                        "added": int(real.stat().st_mtime),
                        "poster": poster is not None, "banner": banner is not None,
                        "subtitle": subtitle is not None})
        lookup[key] = real
        for kind, asset in (("poster", poster), ("banner", banner), ("subtitle", subtitle)):
            if asset is not None:
                lookup[kind + "/" + key] = asset
    return entries, lookup

def byte_range(header, size):
    if not header:
        return 0, size - 1, False
    match = re.fullmatch(r"bytes=(\d*)-(\d*)", header)
    if not match or size <= 0:
        raise ValueError("invalid range")
    first, last = match.groups()
    if not first:
        if not last or int(last) <= 0:
            raise ValueError("invalid suffix")
        start, end = max(0, size - int(last)), size - 1
    else:
        start = int(first)
        end = min(size - 1, int(last)) if last else size - 1
    if start >= size or end < start:
        raise ValueError("unsatisfiable range")
    return start, end, True

def handler_for(root, token, entries, lookup, backup_dir=None):
    payload = json.dumps({"version": 2, "items": entries}, ensure_ascii=False).encode()
    prefix = "/" + token + "/"

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.0"
        def log_message(self, *_):
            pass  # Never log the access token or personal filenames.
        def do_GET(self):
            self.serve(False)
        def do_HEAD(self):
            self.serve(True)
        def send_json(self, body, head=False):
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            if not head:
                self.wfile.write(data)
        def do_POST(self):
            if backup_dir is None or urlsplit(self.path).path != prefix + "backup":
                self.send_error(404)
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if not 1 <= length <= 512 * 1024:
                    raise ValueError("invalid length")
                document = json.loads(self.rfile.read(length))
                if not isinstance(document, dict) or document.get("format") != "reianix-roku" or document.get("version") != 1:
                    raise ValueError("invalid backup")
                state = document.get("state")
                if not isinstance(state, dict):
                    raise ValueError("invalid state")
                # Exclude credentials and source-specific paths from top-level state.
                for key in ("base", "source", "usb"):
                    state.pop(key, None)
                dest = backup_dir / "ReiAnix-TV-backup.json"
                with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=backup_dir, delete=False) as output:
                    temp = Path(output.name)
                    json.dump(document, output, ensure_ascii=False, separators=(",", ":"))
                try:
                    os.replace(temp, dest)
                finally:
                    temp.unlink(missing_ok=True)
            except (ValueError, OSError, UnicodeError):
                self.send_error(400)
                return
            self.send_json({"ok": True})
        def serve(self, head):
            path = urlsplit(self.path).path
            if not path.startswith(prefix):
                self.send_error(404)
                return
            action = path[len(prefix):]
            if action == "backup":
                if backup_dir is None:
                    self.send_error(404)
                    return
                path = backup_dir / "ReiAnix-TV-backup.json"
                try:
                    if path.is_symlink() or path.stat().st_size > 512 * 1024:
                        raise OSError("invalid backup")
                    document = json.loads(path.read_text(encoding="utf-8"))
                except (OSError, ValueError):
                    self.send_error(404)
                    return
                self.send_json(document, head)
                return
            if action == "catalog":
                self.send_response(200)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.send_header("Content-Length", str(len(payload)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                if not head:
                    self.wfile.write(payload)
                return
            if re.fullmatch(r"media/[a-f0-9]{32}", action):
                file = lookup.get(action[6:])
            elif action.startswith(("poster/", "banner/", "subtitle/")):
                key = action.removesuffix(".srt") if action.startswith("subtitle/") else action
                file = lookup.get(key)
            else:
                self.send_error(404)
                return
            if file is None or file.is_symlink() or not file.resolve().is_relative_to(root):
                self.send_error(404)
                return
            try:
                stream = file.open("rb")
            except OSError:
                self.send_error(404)
                return
            with stream:
                import os
                size = os.fstat(stream.fileno()).st_size
                try:
                    start, end, partial = byte_range(self.headers.get("Range"), size)
                except ValueError:
                    self.send_response(416)
                    self.send_header("Content-Range", f"bytes */{size}")
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                count = max(0, end - start + 1)
                self.send_response(206 if partial else 200)
                self.send_header("Content-Type", MIMES[file.suffix.lower()])
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Length", str(count))
                self.send_header("Cache-Control", "no-store")
                if partial:
                    self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
                self.end_headers()
                if head:
                    return
                try:
                    stream.seek(start)
                    while count:
                        chunk = stream.read(min(count, 256 * 1024))
                        if not chunk:
                            break
                        self.wfile.write(chunk)
                        count -= len(chunk)
                except (BrokenPipeError, ConnectionResetError, TimeoutError):
                    pass
    return Handler

def local_ip():
    # UDP connect selects an interface without transmitting a packet.
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        sock.connect(("192.168.1.1", 80))
        return sock.getsockname()[0]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("folder", type=Path)
    parser.add_argument("--ip", help="Endereço IPv4 do celular na rede Wi-Fi")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--backup-dir", type=Path, help="Habilitar backup em uma pasta separada")
    args = parser.parse_args()
    root = args.folder.expanduser().resolve(strict=True)
    if not root.is_dir():
        parser.error("Selecione uma pasta de animes")
    address = args.ip or local_ip()
    ip = ipaddress.IPv4Address(address)
    if not any(ip in ipaddress.IPv4Network(net) for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")):
        parser.error("Use somente um IP privado da rede Wi-Fi")
    token = secrets.token_hex(12)
    entries, lookup = catalog(root)
    backup_dir = None
    if args.backup_dir is not None:
        backup_dir = args.backup_dir.expanduser().resolve()
        if backup_dir.is_relative_to(root) or root.is_relative_to(backup_dir):
            parser.error("Selecione uma pasta de backup separada da biblioteca")
        backup_dir.mkdir(parents=True, exist_ok=True)
    with ThreadingHTTPServer((address, args.port), handler_for(root, token, entries, lookup, backup_dir)) as server:
        print(f"{len(entries)} vídeos disponíveis. Digite na Roku:", flush=True)
        print(f"http://{address}:{args.port}/{token}", flush=True)
        print("Mantenha aberto. Ctrl+C encerra o compartilhamento.", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass

if __name__ == "__main__":
    main()
