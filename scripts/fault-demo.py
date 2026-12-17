#!/usr/bin/env python3
"""Arm a single local development fault, or inspect request counts without secrets."""

import argparse
import http.client
import json


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=['state', 'pass', 'slow-drop', 'drop-response'])
    parser.add_argument('--method', choices=['GET', 'POST', 'PATCH', 'PUT', 'DELETE'])
    parser.add_argument('--path', help='Exact API path, without query parameters')
    parser.add_argument('--delay', type=float, default=8)
    parser.add_argument('--control-port', type=int, default=18081)
    args = parser.parse_args()
    connection = http.client.HTTPConnection('127.0.0.1', args.control_port, timeout=5)
    try:
        if args.mode == 'state':
            connection.request('GET', '/state')
        else:
            rule = {'mode': args.mode, 'delay': args.delay}
            if args.method:
                rule['method'] = args.method
            if args.path:
                rule['path'] = args.path
            connection.request('POST', '/rule', json.dumps(rule), {'Content-Type': 'application/json'})
        response = connection.getresponse()
        print(json.dumps(json.loads(response.read()), ensure_ascii=False, indent=2))
        if response.status != 200:
            raise SystemExit(1)
    finally:
        connection.close()


if __name__ == '__main__':
    main()
