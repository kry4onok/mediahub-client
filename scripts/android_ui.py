"""Accessibility-based driver for the dedicated MediaHub Android emulator."""
import json
from pathlib import Path
import re
import subprocess
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

SDK = Path.home() / 'Library/Android/sdk'
ADB = SDK / 'platform-tools/adb'
CLI = SDK / 'cmdline-tools/latest/bin/android'
APP = 'io.github.kry4onok.mediahub.client'
PERMISSION_PACKAGES = {'com.android.permissioncontroller', 'com.google.android.permissioncontroller',
                       'com.android.packageinstaller', 'com.google.android.packageinstaller'}


class Android:
    def __init__(self, serial, output):
        self.serial, self.output = serial, output
        self.output.mkdir(parents=True, exist_ok=True)
        self.steps = []

    def adb(self, *args):
        return subprocess.run([str(ADB), '-s', self.serial, *args], capture_output=True, check=True, timeout=30).stdout

    def tree(self):
        # Android CLI owns the accessibility connection for both reads and text input.
        # Starting a second uiautomator connection would kill the first one (exit 137).
        result = subprocess.run([str(CLI), 'layout', '--device', self.serial, '--full'],
                                capture_output=True, check=True, timeout=30)
        windows = json.loads(result.stdout)
        root = ET.Element('hierarchy')
        apps = [w for w in windows if w.get('package') == APP]
        if apps:
            self.viewport = tuple(map(int, re.findall(r'-?\d+', apps[-1]['bounds'])))
            keys = [w for w in windows if w.get('type') == 'INPUT_METHOD']
            if keys:
                k = tuple(map(int, re.findall(r'-?\d+', keys[0]['bounds'])))
                self.viewport = (*self.viewport[:3], min(self.viewport[3], k[1]-24))
        def append(parent, value, package):
            attrs = {key: str(v).lower() if isinstance(v, bool) else str(v)
                     for key, v in value.items() if key != 'children'}
            attrs['package'] = package
            for flag in value.get('interactions', []):
                attrs[flag.lower().replace('_', '-')] = 'true'
            for flag in value.get('state', []):
                attrs[flag.lower().replace('_', '-')] = 'true'
            if 'DISABLED' in value.get('state', []): attrs['enabled'] = 'false' 
            node = ET.SubElement(parent, 'node', attrs)
            for child in value.get('children', []):
                append(node, child, package)
        for window in windows:
            package = window.get('package', '')
            if package == APP or package in PERMISSION_PACKAGES or window.get('type') == 'INPUT_METHOD' or 'inputmethod' in package:
                for node in window.get('content', []):
                    append(root, node, package)
        return root

    def ensure_network_permission(self, capture=False):
        """Handle our local explanation and the actual Android permission window."""
        for _ in range(12):
            root = self.tree()
            # The app explanation remains in the tree behind the modal: the system window wins.
            node = next((n for n in root.iter('node')
                         if n.get('package') in PERMISSION_PACKAGES
                         and (self.text(n) in {'Allow', 'Разрешить', 'While using the app', 'При использовании приложения'}
                              or str(n.get('resource-id', n.get('id', ''))).endswith('/permission_allow_button'))), None)
            phase = 'system-dialog'
            if node is None:
                explanation = self.find('Разрешить доступ', root=root)
                if explanation is not None and explanation.get('package') == APP:
                    node, phase = explanation, 'explanation'
            if node is None:
                return
            if capture:
                self.screenshot('permission-' + phase)
            x1,y1,x2,y2 = self.bounds(node)
            self.adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
            self.steps.append('allow local network: ' + phase)
            time.sleep(.6)
        raise AssertionError('Local network permission did not settle')

    def wait_startup(self, timeout=30):
        end=time.monotonic()+timeout
        while time.monotonic()<end:
            root=self.tree()
            if any(self.find(label,root=root) is not None for label in ['Профиль','Рады видеть вас','Войти в другой аккаунт']):
                return root
            if self.find('Разрешить доступ',root=root) is not None or any(n.get('package') in PERMISSION_PACKAGES for n in root.iter('node')):
                self.ensure_network_permission(capture=True)
            time.sleep(.3)
        self.screenshot('startup-failure')
        raise AssertionError('App did not finish restoring its session')

    @staticmethod
    def bounds(node):
        return tuple(map(int, re.findall(r'-?\d+', node.get('bounds', ''))))

    @staticmethod
    def text(node):
        return ' '.join(dict.fromkeys(filter(None, (node.get('text'), node.get('content-desc'), node.get('hint')))))

    def visible(self, node):
        x1,y1,x2,y2 = self.bounds(node)
        left,top,right,bottom = getattr(self, 'viewport', (0,0,1080,2400))
        return left+8 < (x1+x2)/2 < right-8 and top+48 < (y1+y2)/2 < bottom-48

    def find(self, label, contains=False, root=None):
        root = root if root is not None else self.tree()
        for node in root.iter('node'):
            text = self.text(node)
            if (label in text if contains else label == text):
                b = self.bounds(node)
                if len(b) == 4 and b[2] > b[0] and b[3] > b[1]:
                    return node
        return None

    def scroll(self, reverse=False):
        root = self.tree()
        regions = [self.bounds(n) for n in root.iter('node') if n.get('scrollable') == 'true']
        regions = [r for r in regions if len(r) == 4 and r[3] - r[1] > 150]
        if not regions:
            time.sleep(.4)
            return False
        x1, y1, x2, y2 = max(regions, key=lambda r: (r[2] - r[0]) * (r[3] - r[1]))
        # Avoid keyboard and system bars; operate inside the observed scrolling region.
        y2 = min(y2, getattr(self, 'viewport', (0,0,1080,2400))[3])
        start, end = int(y1 + (y2-y1)*.8), int(y1 + (y2-y1)*.25)
        if reverse:
            start, end = end, start
        self.adb('shell', 'input', 'swipe', str(int(x1+(x2-x1)*.9)), str(start),
                 str(int(x1+(x2-x1)*.9)), str(end), '350')
        time.sleep(.4)

    def tap(self, label, contains=False):
        for attempt in range(12):
            node = self.find(label, contains)
            if node is not None and node.get('enabled', 'true') == 'true' and self.visible(node):
                x1, y1, x2, y2 = self.bounds(node)
                self.adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
                time.sleep(.5)
                self.steps.append('tap: ' + label)
                print('tap: ' + label, flush=True)
                return
            if node is not None and not self.visible(node):
                self.scroll()
            elif node is not None:
                time.sleep(.5)
            else:
                if attempt < 2:
                    time.sleep(.5)
                else:
                    self.scroll(reverse=attempt >= 8)
        self.screenshot('failure')
        raise AssertionError('Unreachable action: ' + label)

    def fill(self, label, value):
        for attempt in range(12):
            root = self.tree()
            for node in root.iter('node'):
                if node.get('class') != 'android.widget.EditText':
                    continue
                if label in ' '.join(self.text(child) for child in node.iter('node')) and self.visible(node):
                    x1, y1, x2, y2 = self.bounds(node)
                    self.adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
                    result = subprocess.run([str(CLI), 'input', '--device', self.serial, 'text', value,
                                    'clz=android.widget.EditText,focused=true', '--wait=5000'],
                                   capture_output=True, timeout=20)
                    assert result.returncode == 0, 'Text input failed: ' + label
                    self.steps.append('fill: ' + label)
                    print('fill: ' + label, flush=True)
                    return
            self.scroll(reverse=attempt >= 8)
        raise AssertionError('Unreachable field: ' + label)

    def wait(self, label, timeout=20, contains=False):
        end = time.monotonic() + timeout
        while time.monotonic() < end:
            if self.find(label, contains) is not None:
                return
            time.sleep(.3)
        self.screenshot('failure')
        raise AssertionError('Missing UI text: ' + label)

    def screenshot(self, name):
        (self.output / (name + '.png')).write_bytes(self.adb('exec-out', 'screencap', '-p'))

    def record(self):
        (self.output / 'steps.json').write_text(json.dumps(self.steps, ensure_ascii=False, indent=2) + '\n')


def api(method, path, body=None, token=None, expected=200, origin='http://127.0.0.1:8080'):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    request = urllib.request.Request(origin + path, method=method, headers=headers,
        data=None if body is None else json.dumps(body).encode())
    try:
        response = urllib.request.urlopen(request, timeout=15)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        raw = response.read()
        allowed = {expected} if isinstance(expected, int) else set(expected)
        assert response.status in allowed, (method, path, response.status, allowed)
        return json.loads(raw) if raw else None


def control(method, path, body=None):
    return api(method, path, body, origin='http://127.0.0.1:18081')


def prepare_demo_catalog(origin='http://127.0.0.1:8080'):
    """Prepare documented snapshot records through REST only if absent; preserve all existing data."""
    expected=json.loads((Path(__file__).resolve().parents[1]/'tools/demo-catalog.json').read_text())
    existing=[]
    offset=0
    while True:
        page=api('GET','/api/v1/catalog/items?limit=100&offset='+str(offset),origin=origin)
        existing.extend(page)
        if len(page)<100: break
        offset+=len(page)
    def reference(item):
        return item['provider'],item['type'],item['externalId'].split(':')[-1]
    known={reference(item) for item in existing}
    missing=[item for item in expected if reference(item) not in known]
    if not missing: return
    import uuid
    email='catalog-setup-'+uuid.uuid4().hex+'@example.com'
    password=uuid.uuid4().hex
    api('POST','/api/v1/identity/register',dict(email=email,password=password,displayName='Catalog setup'),expected=201,origin=origin)
    token=api('POST','/api/v1/identity/login',dict(email=email,password=password),origin=origin)['accessToken']
    for item in missing:
        payload={key:value for key,value in item.items() if key not in {'source','episodesSource'}}
        api('POST','/api/v1/catalog/items',payload,token=token,expected=[201,409],origin=origin)
    print('Prepared missing catalogue snapshot records through real REST',flush=True)
