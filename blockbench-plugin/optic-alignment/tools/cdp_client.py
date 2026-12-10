#!/usr/bin/env python3
"""Minimal Chrome DevTools Protocol client (no third-party packages).

Used to drive a real Blockbench (Electron) instance for the live tests.
"""
from __future__ import annotations

import base64
import json
import os
import socket
import struct
import time
import urllib.request
from urllib.parse import urlparse


class WebSocket:
    def __init__(self, url: str, timeout: float = 900.0):
        parsed = urlparse(url)
        self.host = parsed.hostname
        self.port = parsed.port or 80
        self.path = parsed.path + (('?' + parsed.query) if parsed.query else '')
        self.sock = socket.create_connection((self.host, self.port), timeout=timeout)
        key = base64.b64encode(os.urandom(16)).decode('ascii')
        request = (
            f"GET {self.path} HTTP/1.1\r\n"
            f"Host: {self.host}:{self.port}\r\n"
            "Upgrade: websocket\r\n"
            "Connection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\n"
            "Sec-WebSocket-Version: 13\r\n\r\n"
        )
        self.sock.sendall(request.encode('ascii'))
        response = b''
        while b'\r\n\r\n' not in response:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise RuntimeError('WebSocket handshake failed')
            response += chunk
        if b'101' not in response.split(b'\r\n', 1)[0]:
            raise RuntimeError('WebSocket handshake rejected')
        self.buffer = b''
        self.next_id = 1

    def _read_exact(self, size: int) -> bytes:
        while len(self.buffer) < size:
            chunk = self.sock.recv(65536)
            if not chunk:
                raise RuntimeError('WebSocket closed')
            self.buffer += chunk
        data, self.buffer = self.buffer[:size], self.buffer[size:]
        return data

    def _read_frame(self):
        header = self._read_exact(2)
        first, second = header[0], header[1]
        fin = bool(first & 0x80)
        opcode = first & 0x0f
        masked = bool(second & 0x80)
        length = second & 0x7f
        if length == 126:
            length = struct.unpack('>H', self._read_exact(2))[0]
        elif length == 127:
            length = struct.unpack('>Q', self._read_exact(8))[0]
        mask = self._read_exact(4) if masked else None
        payload = self._read_exact(length)
        if mask:
            payload = bytes(byte ^ mask[index % 4] for index, byte in enumerate(payload))
        return fin, opcode, payload

    def _send_frame(self, opcode: int, payload: bytes):
        mask = os.urandom(4)
        header = bytes([0x80 | opcode])
        length = len(payload)
        if length < 126:
            header += bytes([0x80 | length])
        elif length < 65536:
            header += bytes([0x80 | 126]) + struct.pack('>H', length)
        else:
            header += bytes([0x80 | 127]) + struct.pack('>Q', length)
        masked = bytes(byte ^ mask[index % 4] for index, byte in enumerate(payload))
        self.sock.sendall(header + mask + masked)

    def send_text(self, text: str):
        self._send_frame(0x1, text.encode('utf-8'))

    def recv_message(self) -> str:
        parts = []
        while True:
            fin, opcode, payload = self._read_frame()
            if opcode == 0x8:
                raise RuntimeError('WebSocket closed by peer')
            if opcode == 0x9:
                self._send_frame(0xA, payload)
                continue
            if opcode in (0x1, 0x0):
                parts.append(payload)
                if fin:
                    return b''.join(parts).decode('utf-8')
            elif opcode == 0xA:
                continue

    def call(self, method: str, params: dict | None = None, timeout: float = 180.0):
        message_id = self.next_id
        self.next_id += 1
        self.send_text(json.dumps({'id': message_id, 'method': method, 'params': params or {}}))
        deadline = time.time() + timeout
        while time.time() < deadline:
            data = json.loads(self.recv_message())
            if data.get('id') == message_id:
                if 'error' in data:
                    raise RuntimeError(f"CDP error in {method}: {data['error']}")
                return data.get('result', {})
        raise TimeoutError(method)

    def evaluate(self, expression: str, await_promise: bool = True, timeout: float = 300.0):
        result = self.call('Runtime.evaluate', {
            'expression': expression,
            'returnByValue': True,
            'awaitPromise': await_promise,
            'allowUnsafeEvalBlockedByCSP': True,
        }, timeout=timeout)
        if 'exceptionDetails' in result:
            details = result['exceptionDetails']
            text = details.get('exception', {}).get('description') or details.get('text')
            raise RuntimeError('JavaScript exception: ' + str(text))
        return result.get('result', {}).get('value')

    def close(self):
        try:
            self._send_frame(0x8, b'')
        except Exception:
            pass
        try:
            self.sock.close()
        except Exception:
            pass


def wait_for_debugger(port: int, timeout: float = 90.0) -> str:
    deadline = time.time() + timeout
    last_error = None
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{port}/json/list', timeout=2) as response:
                targets = json.load(response)
            pages = [target for target in targets
                     if target.get('type') == 'page' and target.get('webSocketDebuggerUrl')]
            if pages:
                return pages[0]['webSocketDebuggerUrl']
        except Exception as error:  # noqa: BLE001 - keep polling while the app boots
            last_error = error
        time.sleep(0.25)
    raise TimeoutError(f'Blockbench debugger did not appear on port {port}: {last_error}')
