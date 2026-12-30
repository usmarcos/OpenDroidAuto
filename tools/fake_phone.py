"""Fake Android Auto phone for lifecycle tests against the emulator (see README).

Listens on TCP 5277, completes the real handshake, streams video and audio and then
ends each session the way the next scenario says:

  drop     cable pulled: the socket closes in the middle of the stream
  silent   the phone freezes but the link stays up
  bye      the phone closes the session politely
  garbage  corrupted data
  refuse   the phone closes before the handshake
  stay     streams until the head unit closes

usage: python fake_phone.py drop silent bye ...   (repeats the last one forever)
VIDEO_FILE streams a real H.264 file (Annex B, one slice per frame, under 16 KB each).
SECONDS_EACH changes how long each session streams; TRACE=1 prints every message received.
FRAMES_PER_SECOND=1000 floods the head unit, to catch threads that race at the end of a session.
"""
import itertools
import os
import random
import re
import socket
import ssl
import struct
import subprocess
import sys
import tempfile
import threading
import time

VERSION_REQUEST, VERSION_RESPONSE, SSL_HANDSHAKE, AUTH_COMPLETE = 1, 2, 3, 4
DISCOVERY_REQUEST, DISCOVERY_RESPONSE, OPEN_REQUEST, OPEN_RESPONSE = 5, 6, 7, 8
PING_REQUEST, PING_RESPONSE, SHUTDOWN_REQUEST, SHUTDOWN_RESPONSE = 11, 12, 15, 16
AV_SETUP, AV_START, AV_SETUP_RESPONSE = 0x8000, 0x8001, 0x8003
VIDEO, MEDIA_AUDIO, SPEECH_AUDIO, MEDIA_STATUS = 3, 4, 5, 10
PLAYBACK, METADATA = 0x8001, 0x8003
BULK, CONTROL, ENCRYPTED = 3, 4, 8


def certificate():
    folder = tempfile.mkdtemp()
    cert, key = os.path.join(folder, "c.pem"), os.path.join(folder, "k.pem")
    subprocess.run(["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "2", "-subj", "/CN=phone",
                    "-keyout", key, "-out", cert], check=True, capture_output=True, env={**os.environ, "MSYS_NO_PATHCONV": "1"})
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    # The head unit sizes its reads for the AES-GCM record overhead real phones use.
    context.set_ciphers("AESGCM:@SECLEVEL=0")
    context.maximum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(cert, key)
    return context


def field(number, value):
    if isinstance(value, str):
        data = value.encode()
        return bytes([number << 3 | 2, len(data)]) + data
    out = bytes([number << 3])
    while value > 127:
        out += bytes([value & 127 | 128])
        value >>= 7
    return out + bytes([value])


def video_frames():
    """Frames of the H.264 file named by VIDEO_FILE, in a loop, or noise that only exercises the link."""
    if not os.environ.get("VIDEO_FILE"):
        for tick in itertools.count():
            kind = b"\x65" if tick % 60 == 0 else b"\x41"
            yield b"\0\0\0\1" + kind + os.urandom(random.randint(500, 9000))
    with open(os.environ["VIDEO_FILE"], "rb") as file:
        units = [unit for unit in re.split(b"\0\0\0?\1", file.read()) if unit]
    while True:
        frame = b""
        for unit in units:
            frame += b"\0\0\0\1" + unit
            if unit[0] & 0x1F in (1, 5):
                yield frame
                frame = b""


class Phone:
    def __init__(self, sock, context, scenario):
        self.sock, self.scenario = sock, scenario
        self.incoming, self.outgoing = ssl.MemoryBIO(), ssl.MemoryBIO()
        self.tls = context.wrap_bio(self.incoming, self.outgoing, server_side=True)
        self.lock = threading.Lock()
        self.started = threading.Event()
        self.closed = threading.Event()
        self.answering = True

    def read(self, size):
        data = b""
        while len(data) < size:
            part = self.sock.recv(size - len(data))
            if not part:
                raise ConnectionError("head unit closed")
            data += part
        return data

    def frame(self):
        channel, flags = self.read(2)
        size = struct.unpack(">H", self.read(2))[0]
        if flags & BULK == 1:
            self.read(4)
        payload = self.read(size)
        if flags & ENCRYPTED:
            with self.lock:
                self.incoming.write(payload)
                payload = b""
                while True:
                    try:
                        payload += self.tls.read(65536)
                    except ssl.SSLWantReadError:
                        break
        return channel, payload

    def send(self, channel, message, body=b"", encrypted=True, control=False):
        payload = struct.pack(">H", message) + body
        with self.lock:
            if encrypted:
                self.tls.write(payload)
                payload = self.outgoing.read()
            flags = BULK | (ENCRYPTED if encrypted else 0) | (CONTROL if control else 0)
            self.sock.sendall(bytes([channel, flags]) + struct.pack(">H", len(payload)) + payload)

    def reader(self):
        try:
            while True:
                channel, payload = self.frame()
                if os.environ.get("TRACE"):
                    print("  <", channel, payload[:12].hex(), len(payload), self.tls.version(), self.tls.cipher(), flush=True)
                if self.answering and len(payload) >= 2:
                    self.handle(channel, struct.unpack(">H", payload[:2])[0], payload[2:])
        except Exception as error:
            self.reason = repr(error)
        self.closed.set()
        self.started.set()

    def handle(self, channel, message, body):
        if message == VERSION_REQUEST:
            self.send(0, VERSION_RESPONSE, struct.pack(">HHH", 1, 6, 0), encrypted=False)
        elif message == SSL_HANDSHAKE:
            self.incoming.write(body)
            try:
                self.tls.do_handshake()
            except ssl.SSLWantReadError:
                pass
            self.send(0, SSL_HANDSHAKE, self.outgoing.read(), encrypted=False)
        elif message == AUTH_COMPLETE:
            self.send(0, DISCOVERY_REQUEST, field(4, "Fake phone") + field(5, "Test"))
        elif message == DISCOVERY_RESPONSE:
            for target in (VIDEO, MEDIA_AUDIO, SPEECH_AUDIO, MEDIA_STATUS):
                self.send(target, OPEN_REQUEST, field(1, 1) + field(2, target), control=True)
        elif message == OPEN_RESPONSE and channel in (VIDEO, MEDIA_AUDIO, SPEECH_AUDIO):
            self.send(channel, AV_SETUP, field(1, 0))
        elif message == AV_SETUP_RESPONSE:
            self.send(channel, AV_START, field(1, 1) + field(2, 0))
            if channel == VIDEO:
                self.started.set()
        elif message == PING_REQUEST:
            self.send(0, PING_RESPONSE, body)
        elif message == SHUTDOWN_REQUEST:
            self.send(0, SHUTDOWN_RESPONSE)

    def stream(self, seconds):
        end, tick, frames = time.time() + seconds, 0, video_frames()
        while time.time() < end and not self.closed.is_set():
            stamp = struct.pack(">q", int(time.time() * 1e6))
            self.send(VIDEO, 0, stamp + next(frames))
            self.send(MEDIA_AUDIO, 0, stamp + bytes(6400))
            if tick % 300 == 0:
                # Before the playback state on purpose: real phones do not keep an order.
                song = field(1, "Song %d with a name too long for the notice" % (tick // 300 + 1))
                self.send(MEDIA_STATUS, METADATA, song)  # incomplete: must be ignored
                self.send(MEDIA_STATUS, METADATA, song + field(2, "Artist") + field(3, "Album with a long name")
                          + field(6, 200) + field(7, 0))
            if tick % 30 == 15:
                self.send(MEDIA_STATUS, PLAYBACK, field(1, 2) + field(2, "Fake player") + field(3, tick // 30)
                          + field(4, 0) + field(5, 0) + field(6, 0))
            tick += 1
            time.sleep(1 / float(os.environ.get("FRAMES_PER_SECOND", 30)))

    def run(self):
        begin = time.time()
        self.reason = ""
        if self.scenario == "refuse":
            self.sock.close()
            return "refused"
        threading.Thread(target=self.reader, daemon=True).start()
        if not self.started.wait(15) or self.closed.is_set():
            return "never streamed: " + self.reason
        try:
            self.stream(3600 if self.scenario == "stay" else float(os.environ.get("SECONDS_EACH", 3)))
            if self.scenario == "bye":
                self.send(0, SHUTDOWN_REQUEST, field(1, 1))
            elif self.scenario == "garbage":
                self.sock.sendall(bytes([VIDEO, BULK | ENCRYPTED, 4, 0]) + os.urandom(1024))
            elif self.scenario == "silent":
                self.answering = False
            elif self.scenario == "drop":
                self.sock.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("hh", 1, 0))
                self.sock.close()
        except OSError as error:
            self.reason = repr(error)
        self.closed.wait(40)
        self.sock.close()
        return "streamed, head unit released the link after %.1fs" % (time.time() - begin)


def main():
    scenarios = sys.argv[1:] or ["stay"]
    context = certificate()
    server = socket.create_server(("127.0.0.1", 5277))
    print("waiting on 5277", flush=True)
    count = 0
    while True:
        sock, _ = server.accept()
        scenario = scenarios[min(count, len(scenarios) - 1)]
        count += 1
        print("#%d %-8s %s" % (count, scenario, Phone(sock, context, scenario).run()), flush=True)


if __name__ == "__main__":
    main()
