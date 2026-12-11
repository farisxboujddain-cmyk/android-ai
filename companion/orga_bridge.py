#!/usr/bin/env python3
"""
Pont Linux Orga (Jarvis) — compagnon PC.

Point d'entrée unique, volontairement minimal et auditable :
  POST /run   {"token": "...", "command": "..."}  -> {"returncode": int, "output": str, "error": str}
  GET  /health -> {"ok": true}

Sécurité :
- Jeton requis (variable d'environnement ORGA_BRIDGE_TOKEN, comparaison constante).
- Chaque commande est confirmée sur le téléphone (Orga) avant d'arriver ici.
- Une petite liste de denylist bloque les destructions évidentes, ce n'est PAS
  une sandbox : lance ce pont uniquement sur ton réseau local / Tailscale,
  jamais exposé directement sur Internet.
- Timeout par commande (ORGA_BRIDGE_TIMEOUT, défaut 120 s), sorties tronquées.

Usage :
  ORGA_BRIDGE_TOKEN='ton-jeton' python3 orga_bridge.py
  ORGA_BRIDGE_TOKEN='ton-jeton' ORGA_BRIDGE_PORT=8765 python3 orga_bridge.py
"""

import hmac
import json
import os
import re
import subprocess
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HOST = os.environ.get("ORGA_BRIDGE_HOST", "0.0.0.0")
PORT = int(os.environ.get("ORGA_BRIDGE_PORT", "8765"))
TOKEN = os.environ.get("ORGA_BRIDGE_TOKEN", "")
TIMEOUT = int(os.environ.get("ORGA_BRIDGE_TIMEOUT", "120"))
MAX_OUTPUT = 12_000

DENY_PATTERNS = [
    r"\brm\s+-[^\n]*r[^\n]*f[^\n]*/\s*$",      # rm -rf /
    r"\brm\s+-[^\n]*r[^\n]*\s+/\s*$",
    r"\bmkfs\b",
    r"\bdd\b[^\n]*of=/dev/",
    r"\bshutdown\b",
    r"\breboot\b",
    r"\bpoweroff\b",
    r">\s*/dev/sd",
    r":\(\)\s*\{",                              # fork bomb classique
]


def is_denied(command: str) -> bool:
    return any(re.search(pattern, command) for pattern in DENY_PATTERNS)


class Handler(BaseHTTPRequestHandler):
    server_version = "OrgaBridge/2.0"

    def _json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.path == "/health":
            self._json(200, {"ok": True, "service": "orga-bridge"})
        else:
            self._json(404, {"error": "not found"})

    def do_POST(self) -> None:
        if self.path != "/run":
            self._json(404, {"error": "not found"})
            return
        if not TOKEN:
            self._json(500, {"error": "ORGA_BRIDGE_TOKEN non défini côté serveur"})
            return
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length > 0 else b""
        try:
            data = json.loads(raw.decode("utf-8") or "{}")
        except Exception:
            self._json(400, {"error": "JSON invalide"})
            return
        token = str(data.get("token", ""))
        if not hmac.compare_digest(token, TOKEN):
            self._json(401, {"error": "jeton invalide"})
            return
        command = str(data.get("command", "")).strip()
        if not command:
            self._json(400, {"error": "commande vide"})
            return
        if is_denied(command):
            self._json(403, {"error": "commande refusée par la denylist du pont"})
            return
        try:
            proc = subprocess.run(
                command,
                shell=True,
                capture_output=True,
                text=True,
                timeout=TIMEOUT,
            )
            self._json(200, {
                "returncode": proc.returncode,
                "output": proc.stdout[-MAX_OUTPUT:],
                "error": proc.stderr[-MAX_OUTPUT:],
            })
        except subprocess.TimeoutExpired as exc:
            out = (exc.stdout or "")
            if isinstance(out, bytes):
                out = out.decode("utf-8", "replace")
            self._json(200, {
                "returncode": -1,
                "output": out[-MAX_OUTPUT:],
                "error": f"délai dépassé ({TIMEOUT}s)",
            })
        except Exception as exc:  # pragma: no cover - garde-fou
            self._json(500, {"error": f"erreur interne: {exc}"})

    def log_message(self, format: str, *args) -> None:
        sys.stderr.write("[orga-bridge] %s\n" % (format % args))


def main() -> None:
    if not TOKEN:
        sys.exit(
            "ORGA_BRIDGE_TOKEN requis. Exemple :\n"
            "  ORGA_BRIDGE_TOKEN='ton-secret' python3 orga_bridge.py"
        )
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"[orga-bridge] écoute sur http://{HOST}:{PORT} (POST /run, GET /health)")
    print("[orga-bridge] URL à configurer dans Orga : l'IP locale de ce PC, port", PORT)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.shutdown()


if __name__ == "__main__":
    main()
