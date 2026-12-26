"""Regression tests for permission windows and reproducible catalogue setup."""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from android_ui import Android, APP, prepare_demo_catalog


class AndroidDriverTest(unittest.TestCase):
    def test_includes_permission_window_without_unrelated_apps(self):
        windows=[{'package':APP,'bounds':'[0,0][1080,2400]','content':[]},
                 {'package':'com.android.permissioncontroller','bounds':'[0,0][1080,2400]',
                  'content':[{'text':'Allow','bounds':'[100,100][300,200]'}]},
                 {'package':'unrelated.app','content':[{'text':'Other','bounds':'[0,0][100,100]'}]}]
        with tempfile.TemporaryDirectory() as output, patch('android_ui.subprocess.run') as run:
            run.return_value=subprocess.CompletedProcess([],0,json.dumps(windows).encode())
            ui=Android('emulator-fixture',Path(output));root=ui.tree()
            self.assertIsNotNone(ui.find('Allow',root=root))
            self.assertIsNone(ui.find('Other',root=root))

    def test_system_permission_takes_priority_over_explanation_behind_it(self):
        import xml.etree.ElementTree as ET
        root=ET.Element('hierarchy')
        ET.SubElement(root,'node',{'package':APP,'text':'Разрешить доступ','bounds':'[0,100][100,200]'})
        ET.SubElement(root,'node',{'package':'com.android.permissioncontroller','text':'Allow','bounds':'[200,300][400,500]'})
        with tempfile.TemporaryDirectory() as output, patch('android_ui.time.sleep'):
            ui=Android('emulator-fixture',Path(output))
            with patch.object(ui,'tree',side_effect=[root,ET.Element('hierarchy')]), patch.object(ui,'adb') as adb:
                ui.ensure_network_permission()
                adb.assert_called_once_with('shell','input','tap','300','400')
                self.assertEqual(ui.steps,['allow local network: system-dialog'])

    def test_already_prepared_catalogue_makes_no_writes(self):
        records=json.loads((Path(__file__).resolve().parents[1]/'tools/demo-catalog.json').read_text())
        # Canonical TMDB IDs and legacy IDs refer to the same snapshot record.
        for item in records:
            if item['provider']=='TMDB':
                item['externalId']=('movie:' if item['type']=='MOVIE' else 'tv:')+item['externalId']
        with patch('android_ui.api',return_value=records) as api:
            prepare_demo_catalog()
            self.assertEqual(api.call_count,1)
            self.assertEqual(api.call_args.args[0],'GET')

    def test_empty_catalogue_is_prepared_through_rest_without_overwriting_records(self):
        calls=[]
        def api(method,path,body=None,**kwargs):
            calls.append((method,path,body))
            if method=='GET':return []
            if path.endswith('/login'):return {'accessToken':'fixture'}
            return {}
        with patch('android_ui.api',side_effect=api):prepare_demo_catalog()
        writes=[body for method,path,body in calls if method=='POST' and path=='/api/v1/catalog/items']
        self.assertEqual(len(writes),6)
        self.assertTrue(all('source' not in body and 'episodesSource' not in body for body in writes))
        self.assertFalse(any(method in {'DELETE','PATCH','PUT'} for method,_,_ in calls))


if __name__=='__main__':unittest.main()
