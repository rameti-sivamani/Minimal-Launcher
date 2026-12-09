"""Check the launcher's declared privacy boundaries from any working directory."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

MAIN = Path(__file__).resolve().parents[1] / 'app/src/main'
XML = MAIN / 'res/xml'
ANDROID = '{http://schemas.android.com/apk/res/android}'


class SecurityConfig(unittest.TestCase):
    def test_no_network_or_broad_package_access(self):
        manifest = ET.parse(MAIN / 'AndroidManifest.xml')
        permissions = {p.get(ANDROID + 'name') for p in manifest.findall('uses-permission')}
        for name in ('INTERNET', 'QUERY_ALL_PACKAGES'):
            self.assertNotIn('android.permission.' + name, permissions)

    def test_only_home_activity_exported(self):
        app = ET.parse(MAIN / 'AndroidManifest.xml').find('application')
        exported = [c.get(ANDROID + 'name') for c in app
                    if c.get(ANDROID + 'exported') == 'true']
        self.assertEqual(['.ui.launcher.LauncherActivity'], exported)

    def test_recap_sharing_is_confined(self):
        provider = ET.parse(MAIN / 'AndroidManifest.xml').find('application/provider')
        self.assertEqual('false', provider.get(ANDROID + 'exported'))
        self.assertEqual('true', provider.get(ANDROID + 'grantUriPermissions'))
        self.assertEqual('@xml/file_paths', provider.find('meta-data').get(ANDROID + 'resource'))
        paths = ET.parse(XML / 'file_paths.xml').getroot()
        self.assertEqual([('cache-path', 'shared/')], [(p.tag, p.get('path')) for p in paths])

    def test_cloud_backup_excludes_wellbeing_history(self):
        modern = ET.parse(XML / 'data_extraction_rules.xml').find('cloud-backup')
        legacy = ET.parse(XML / 'backup_rules.xml').getroot()
        for rules in (legacy, modern):
            with self.subTest(format=rules.tag):
                self.assertIsNotNone(rules.find("exclude[@domain='sharedpref'][@path='wellbeing_prefs.xml']"))


if __name__ == '__main__':
    unittest.main()
