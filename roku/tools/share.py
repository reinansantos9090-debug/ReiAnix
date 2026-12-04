"""Read-only, explicitly started LAN share for one chosen folder (Termux or desktop)."""
import argparse
import hashlib
import ipaddress
import json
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
        title = rel.parts[0] if len(rel.parts) > 1 else real.stem
        album = root / rel.parts[0] if len(rel.parts) > 1 else root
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

def handler_for(root, token, entries, lookup):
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
        def serve(self, head):
            path = urlsplit(self.path).path
            if not path.startswith(prefix):
                self.send_error(404)
                return
            action = path[len(prefix):]
            if action == "catalog":
                self.send_response(200)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.send_header("Content-Length", str(len(payload)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                if not head:
                    self.wfile.write(payload)
                return
            if action.startswith("media/"):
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
    with ThreadingHTTPServer((address, args.port), handler_for(root, token, entries, lookup)) as server:
        print(f"{len(entries)} vídeos disponíveis. Digite na Roku:", flush=True)
        print(f"http://{address}:{args.port}/{token}", flush=True)
        print("Mantenha aberto. Ctrl+C encerra o compartilhamento.", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass

if __name__ == "__main__":
    main()
