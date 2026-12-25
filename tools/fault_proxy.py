#!/usr/bin/env python3
"""Local, one-shot failures around real HTTP traffic; never fabricates API success."""

import argparse
import http.client
import json
import threading
import time
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

HOP_HEADERS = {'connection', 'keep-alive', 'proxy-authenticate', 'proxy-authorization',
               'te', 'trailer', 'transfer-encoding', 'upgrade', 'host', 'content-length'}
METHODS = {'GET', 'POST', 'PATCH', 'PUT', 'DELETE', 'OPTIONS', 'HEAD'}
MAX_BODY = 1024 * 1024


class State:
    def __init__(self):
        self.lock = threading.Lock()
        self.rule = {'mode': 'pass'}
        self.events = deque(maxlen=200)
        self.sequence = 0

    def begin(self, method, path):
        with self.lock:
            rule = self.rule
            matched = (rule.get('method', method) == method and
                       rule.get('path', path) == path)
            selected = dict(rule) if matched else {'mode': 'pass'}
            if matched:
                self.rule = {'mode': 'pass'}
            self.sequence += 1
            event = dict(id=self.sequence, method=method, path=path,
                         mode=selected['mode'], forwarded=False, active=True)
            self.events.append(event)
            return selected, event

    def update(self, event, **values):
        with self.lock:
            event.update(values)

    def snapshot(self):
        with self.lock:
            return {'rule': dict(self.rule), 'events': [dict(event) for event in self.events]}


class Handler(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'

    def log_message(self, *_):
        # Never log headers, bodies, JWTs or credentials.
        pass

    def reply(self, status, body, headers=()):
        self.close_connection = True
        self.send_response(status)
        for key, value in headers:
            if key.lower() not in HOP_HEADERS:
                self.send_header(key, value)
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Connection', 'close')
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(body)

    def json_reply(self, status, value):
        self.reply(status, json.dumps(value).encode(), [('Content-Type', 'application/json')])

    def body(self):
        if self.headers.get('Transfer-Encoding'):
            raise ValueError('Chunked requests are unsupported by this development tool')
        size = int(self.headers.get('Content-Length', 0))
        if not 0 <= size <= MAX_BODY:
            raise ValueError('Request exceeds development tool body limit')
        result = self.rfile.read(size)
        if len(result) != size:
            raise ValueError('Incomplete body')
        return result


def make_servers(upstream, data_port=18080, control_port=18081):
    target = urlsplit(upstream)
    if (target.scheme != 'http' or target.hostname not in {'localhost', '127.0.0.1'} or
            target.username or target.password or target.path not in {'', '/'} or
            target.query or target.fragment):
        raise ValueError('Upstream must be a local HTTP origin, for example http://127.0.0.1:8080')
    state = State()

    class Proxy(Handler):
        def forward(self):
            # Only origin-form paths are accepted; the upstream is fixed at startup.
            if not self.path.startswith('/') or self.path.startswith('//'):
                self.json_reply(400, {'error': 'Expected relative request path'})
                return
            self.connection.settimeout(15)
            try:
                body = self.body()
            except (ValueError, OSError):
                self.json_reply(400, {'error': 'Invalid or incomplete request body'})
                return
            path = urlsplit(self.path).path
            rule, event = state.begin(self.command, path)
            connection = None
            try:
                if rule['mode'] == 'unavailable':
                    # A deterministic error response lets clients exercise fallback even when
                    # their HTTP stack safely repeats disconnected GET requests.
                    state.update(event, status=503)
                    self.json_reply(503, {'code': 'service_unavailable', 'message': 'Development upstream unavailable'})
                    return
                if rule['mode'] == 'slow-drop':
                    time.sleep(rule.get('delay', 8))
                    self.close_connection = True
                    return
                connection = http.client.HTTPConnection(target.hostname, target.port or 80, timeout=15)
                excluded = HOP_HEADERS | {s.strip().lower() for s in self.headers.get('Connection', '').split(',')}
                headers = {key: value for key, value in self.headers.items() if key.lower() not in excluded}
                headers['Connection'] = 'close'
                state.update(event, forwarded=True)
                connection.request(self.command, self.path, body, headers)
                response = connection.getresponse()
                response_body = response.read()
                state.update(event, status=response.status)
                if rule['mode'] == 'drop-response':
                    # The real backend has responded. Lose only this response, never replay the write.
                    self.close_connection = True
                    return
                self.reply(response.status, response_body, response.getheaders())
            except (OSError, http.client.HTTPException):
                self.close_connection = True
                try:
                    self.json_reply(502, {'error': 'Development proxy could not complete upstream exchange'})
                except OSError:
                    pass
            finally:
                if connection:
                    connection.close()
                state.update(event, active=False)

        do_GET = do_POST = do_PATCH = do_PUT = do_DELETE = do_OPTIONS = do_HEAD = forward

    class Control(Handler):
        def do_GET(self):
            if self.path == '/state':
                self.json_reply(200, state.snapshot())
            else:
                self.json_reply(404, {'error': 'Use GET /state or POST /rule'})

        def do_POST(self):
            if self.path != '/rule':
                self.json_reply(404, {'error': 'Use POST /rule'})
                return
            try:
                rule = json.loads(self.body())
                if not isinstance(rule, dict) or set(rule) - {'mode', 'method', 'path', 'delay'}:
                    raise ValueError('Unknown rule field')
                if rule.get('mode') not in {'pass', 'slow-drop', 'drop-response', 'unavailable'}:
                    raise ValueError('Unsupported failure mode')
                if 'method' in rule and rule['method'] not in METHODS:
                    raise ValueError('Invalid HTTP method')
                if 'path' in rule and (not isinstance(rule['path'], str) or not rule['path'].startswith('/')):
                    raise ValueError('Path must start with /')
                delay = rule.get('delay', 8)
                if not isinstance(delay, (int, float)) or not 0 <= delay <= 30:
                    raise ValueError('Delay must be between 0 and 30 seconds')
                with state.lock:
                    state.rule = dict(rule)
                self.json_reply(200, {'rule': rule})
            except (ValueError, TypeError, OSError):
                self.json_reply(400, {'error': 'Invalid rule'})

    data = ThreadingHTTPServer(('127.0.0.1', data_port), Proxy)
    try:
        control = ThreadingHTTPServer(('127.0.0.1', control_port), Control)
    except Exception:
        data.server_close()
        raise
    return data, control


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--upstream', default='http://127.0.0.1:8080')
    parser.add_argument('--port', type=int, default=18080)
    parser.add_argument('--control-port', type=int, default=18081)
    args = parser.parse_args()
    data, control = make_servers(args.upstream, args.port, args.control_port)
    thread = threading.Thread(target=control.serve_forever, daemon=True)
    thread.start()
    print(f'Real API proxy: http://127.0.0.1:{data.server_port}; control: http://127.0.0.1:{control.server_port}', flush=True)
    try:
        data.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        control.shutdown()
        control.server_close()
        data.server_close()
        thread.join()


if __name__ == '__main__':
    main()
