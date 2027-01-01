"""Fast offline checks for the community source tree. Run before assembling."""
import json
import struct
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / 'app/src/main'
ASSETS = MAIN / 'assets'
JAVA = MAIN / 'java/io/github/hughsspec/echo'


def load(name):
    return json.loads((ASSETS / name).read_text(encoding="utf-8"))


def png_size(name):
    with (ASSETS / name).open('rb') as f:
        header = f.read(24)
    if header[:8] != b"\x89PNG\r\n\x1a\n" or header[12:16] != b"IHDR":
        raise ValueError(f"{name} is not a PNG")
    return struct.unpack('>II', header[16:])


class Community(unittest.TestCase):
    def setUp(self):
        self.roles = load('roles.json')
        self.catalog = load('actions.json')
        self.pet = next(p for p in self.roles['roles'] if p['style'] == 'ripple')

    def test_offline_default(self):
        manifest = ET.parse(MAIN / 'AndroidManifest.xml')
        key = '{http://schemas.android.com/apk/res/android}name'
        permissions = {x.attrib[key] for x in manifest.findall('uses-permission')}
        for permission in ['INTERNET', 'REQUEST_INSTALL_PACKAGES']:
            self.assertNotIn('android.permission.' + permission, permissions)
        routes = (JAVA / 'Community.java').read_text(encoding='utf-8')
        for route in ['CHAT', 'SEARCH']:
            self.assertIn(f'{route} = "";', routes)

    def test_catalog(self):
        ids = {r['id'] for r in self.roles['roles']}
        self.assertEqual(len(ids), len(self.roles['roles']))
        self.assertNotIn(2, ids, 'reserved for the personal photo')
        self.assertIn(self.roles['defaultRole'], ids)
        for role in self.roles['roles']:
            self.assertIn(role['skin'], self.catalog['skins'])
            self.assertIn('idle', role['allow'])
            self.assertTrue(set(role['allow']).issubset(self.catalog['slots']))

    def test_ripple_binding(self):
        self.assertLessEqual(max(png_size(self.pet['art']['thumbnail'])), 512)
        rig = load(self.pet['sheet']['binding'])
        bones = load('bones.json')
        self.assertEqual(set(rig['sockets']), set(bones['joints']))
        w, h = png_size(rig['file'])
        for name, (x, y, right, bottom, px, py, scale) in rig['parts'].items():
            self.assertTrue(0 <= x < right <= w and 0 <= y < bottom <= h, name)
            self.assertGreater(scale, 0)
        for bone, part, *_ in rig['layers']:
            self.assertIn(bone, bones['joints'])
            self.assertIn(part, rig['parts'])

    def test_joined_activities(self):
        library = load('motives.json')
        style = self.pet['style']
        solo = {t[0] for t in library['_solo'][style]}
        episodes = library['_join'][style]
        self.assertTrue({'book', 'map', 'mail', 'tea', 'bubble'} <= solo)
        self.assertEqual(solo, {e['start'][0] for e in episodes})
        self.assertEqual(len(episodes), len(solo))
        for e in episodes:
            self.assertTrue(all(e['start']) and len(e['start']) == 5)
            self.assertNotEqual(e['left'][1], e['right'][1])
            for branch in ('left', 'right'):
                end = branch + 'End'
                self.assertNotEqual(e[branch][1], e[end][1])
                for field in (branch, end):
                    words, action, zh, ja = e[field]
                    self.assertTrue(words and zh and ja)
                    self.assertIn(action, self.catalog['tracks'])


if __name__ == '__main__':
    unittest.main(verbosity=2)
