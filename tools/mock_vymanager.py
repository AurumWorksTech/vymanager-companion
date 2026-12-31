#!/usr/bin/env python3
"""Tiny VyManager API mock for local UI/testing work."""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = "testtoken"
SITE_ID = "site-home"
INSTANCE_ID = "inst-edge"

SITES = [
    {"id": SITE_ID, "name": "Home Lab", "description": "Mock site", "role": "ADMIN"},
]
INSTANCES = [
    {
        "id": INSTANCE_ID,
        "site_id": SITE_ID,
        "name": "edge",
        "description": "Mock VyOS edge router",
        "host": "10.22.4.1",
        "port": 443,
        "protocol": "https",
        "vyos_version": "1.5",
        "is_active": True,
    }
]
INTERFACES = {
    "interfaces": [
        {"name": "eth0", "type": "ethernet", "description": "WAN"},
        {"name": "eth1", "type": "ethernet", "description": "LAN"},
        {"name": "wg0", "type": "wireguard", "description": "WireGuard tunnel"},
    ],
    "total": 3,
}
COUNTERS = {
    "interfaces": [
        {"interface": "eth0", "rx_packets": 1200000, "rx_bytes": 8589934592, "tx_packets": 900000, "tx_bytes": 4294967296, "rx_dropped": 0, "tx_dropped": 0, "rx_errors": 0, "tx_errors": 0},
        {"interface": "eth1", "rx_packets": 500000, "rx_bytes": 2147483648, "tx_packets": 600000, "tx_bytes": 3221225472, "rx_dropped": 0, "tx_dropped": 0, "rx_errors": 0, "tx_errors": 0},
        {"interface": "wg0", "rx_packets": 1000, "rx_bytes": 524288, "tx_packets": 800, "tx_bytes": 419430, "rx_dropped": 0, "tx_dropped": 0, "rx_errors": 0, "tx_errors": 0},
    ],
    "total": 3,
}
SENSORS = {
    "sensors": [
        {"name": "CPU", "value": "52.0 C", "status": "ok", "high": "80 C", "critical": "100 C"},
        {"name": "Board", "value": "38.0 C", "status": "ok", "high": "70 C", "critical": "85 C"},
    ],
    "raw": "",
    "error": None,
}


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, payload):
        body = json.dumps(payload).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.headers.get("Authorization") != f"Bearer {TOKEN}":
            return self._send(401, {"detail": "Invalid or expired API token"})
        path = self.path.split("?", 1)[0]
        if path == "/session/sites":
            return self._send(200, SITES)
        if path == f"/session/sites/{SITE_ID}/instances":
            return self._send(200, INSTANCES)
        if path == "/vyos/system/info":
            return self._send(200, {
                "instance_id": INSTANCE_ID,
                "instance_name": "edge",
                "site_name": "Home Lab",
                "vyos_version": "1.5",
                "connection_host": "10.22.4.1",
                "connected": True,
            })
        if path.startswith("/vyos/"):
            if self.headers.get("X-VyOS-Instance-Id") != INSTANCE_ID:
                return self._send(400, {"detail": "X-VyOS-Instance-Id required"})
            if path == "/vyos/show/all-interfaces":
                return self._send(200, INTERFACES)
            if path == "/vyos/show/interface-counters":
                return self._send(200, COUNTERS)
            if path == "/vyos/show/hardware-sensors":
                return self._send(200, SENSORS)
            if path == "/vyos/power/status":
                return self._send(200, {"scheduled": False, "cancelled": False})
        return self._send(404, {"detail": "Not found"})

    def log_message(self, fmt, *args):
        sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
    print(f"Mock VyManager API on http://0.0.0.0:{port} (token: {TOKEN})")
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()
