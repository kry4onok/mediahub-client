"""Exercise the demonstration proxy against a real local HTTP server."""

import http.client
import json
import threading
import time
import unittest
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from fault_proxy import make_servers, State


@contextmanager
def running(server):
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield server.server_address[1]
    finally:
        server.shutdown()
        server.server_close()
        thread.join()


class FaultProxyTest(unittest.TestCase):
    def setUp(self):
        self.received = []
        received = self.received

        class Upstream(BaseHTTPRequestHandler):
            def do_POST(self):
                body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
                received.append((self.path, body, self.headers.get('Authorization')))
                self.send_response(201)
                self.send_header('Content-Type', 'application/json')
                self.send_header('Content-Length', str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def log_message(self, *_):
                pass

        self.upstream = ThreadingHTTPServer(('127.0.0.1', 0), Upstream)
        self.up_context = running(self.upstream)
        upstream_port = self.up_context.__enter__()
        self.data, self.control = make_servers(f'http://127.0.0.1:{upstream_port}', 0, 0)
        self.data_context = running(self.data)
        self.control_context = running(self.control)
        self.port = self.data_context.__enter__()
        self.control_port = self.control_context.__enter__()

    def tearDown(self):
        self.control_context.__exit__(None, None, None)
        self.data_context.__exit__(None, None, None)
        self.up_context.__exit__(None, None, None)

    def configure(self, mode, **kwargs):
        connection = http.client.HTTPConnection('127.0.0.1', self.control_port, timeout=2)
        connection.request('POST', '/rule', json.dumps(dict(mode=mode, **kwargs)),
                           {'Content-Type': 'application/json'})
        response = connection.getresponse()
        result = json.loads(response.read())
        connection.close()
        return response.status, result

    def post(self, path='/items'):
        connection = http.client.HTTPConnection('127.0.0.1', self.port, timeout=2)
        try:
            connection.request('POST', path, b'{"value":42}',
                               {'Content-Type': 'application/json', 'Authorization': 'Bearer test-fixture'})
            response = connection.getresponse()
            return response.status, response.read()
        finally:
            connection.close()

    def test_event_ids_survive_buffer_rotation(self):
        state=State()
        for _ in range(201):
            _,event=state.begin('PATCH','/items')
            state.update(event,active=False)
        cursor=max(event['id'] for event in state.snapshot()['events'])
        for _ in range(4):
            _,event=state.begin('PATCH','/items')
            state.update(event,active=False)
        events=state.snapshot()['events']
        self.assertEqual(len(events),200)
        self.assertEqual([event['id'] for event in events if event['id']>cursor],[202,203,204,205])

    def test_passes_real_body_authorization_and_status(self):
        self.assertEqual(self.post('/items?q=a%20b'), (201, b'{"value":42}'))
        self.assertEqual(self.received, [('/items?q=a%20b', b'{"value":42}', 'Bearer test-fixture')])

    def test_slow_failure_does_not_forward_and_is_consumed_once(self):
        self.assertEqual(self.configure('slow-drop', method='POST', path='/items', delay=0.15)[0], 200)
        start = time.monotonic()
        with self.assertRaises(http.client.RemoteDisconnected):
            self.post()
        self.assertGreaterEqual(time.monotonic() - start, 0.14)
        self.assertEqual(self.received, [])
        self.assertEqual(self.post()[0], 201)
        self.assertEqual(len(self.received), 1)

    def test_lost_response_commits_once_and_never_retries(self):
        self.configure('drop-response', method='POST', path='/items')
        self.assertEqual(self.post('/other')[0], 201)  # Different path cannot consume the rule.
        with self.assertRaises(http.client.RemoteDisconnected):
            self.post()
        self.assertEqual([path for path, *_ in self.received], ['/other', '/items'])
        connection = http.client.HTTPConnection('127.0.0.1', self.control_port)
        connection.request('GET', '/state')
        state = json.loads(connection.getresponse().read())
        connection.close()
        self.assertEqual(state['events'][-1]['forwarded'], True)
        self.assertEqual(state['events'][-1]['mode'], 'drop-response')
        self.assertNotIn('test-fixture', json.dumps(state))

    def test_unavailable_is_a_one_shot_error_without_forwarding(self):
        self.assertEqual(self.configure('unavailable', method='POST', path='/items')[0], 200)
        status, body = self.post()
        self.assertEqual(status, 503)
        self.assertEqual(json.loads(body)['code'], 'service_unavailable')
        self.assertEqual(self.received, [])
        self.assertEqual(self.post()[0], 201)
        self.assertEqual(len(self.received), 1)

    def test_rejects_invalid_rule_without_changing_traffic(self):
        self.assertEqual(self.configure('unknown')[0], 400)
        self.assertEqual(self.configure('slow-drop', delay=-1)[0], 400)
        self.assertEqual(self.post()[0], 201)


if __name__ == '__main__':
    unittest.main()
