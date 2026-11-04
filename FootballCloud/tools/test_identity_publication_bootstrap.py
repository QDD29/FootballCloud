import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch
import publish_player_identities as publisher


class IdentityPublicationBootstrapTest(unittest.TestCase):
    def run_publication(self, apply):
        temporary = tempfile.TemporaryDirectory(dir=os.environ['TEMP'])
        self.addCleanup(temporary.cleanup)
        root = Path(temporary.name)
        manifest = root / 'review.json'
        manifest.write_text(json.dumps({'notVerifiedByNameAlone': True, 'verified': [{
            'gamePlayerId': 'GAME:FC26:PLAYER:1', 'realPlayerId': 'REAL:PL:PLAYER:1',
            'rawFcBirthDate': '2000-01-01', 'officialBirthDate': '2000-01-01',
            'officialSources': ['https://example.com/player/1'], 'bodySha256': 'fixture'}]}), encoding='utf-8')
        password = root / 'password.txt'
        password.write_text('fixture-only', encoding='utf-8')
        client = Mock()
        def request(method, path, body=None):
            if path == '/releases/active':
                return {'data': {'identityMappingVersion': 'UNMATCHED_V1'}}
            raise RuntimeError('stop-before-publishing')
        client.call.side_effect = request
        argv = ['publisher', '--target', 'test', '--manifest', str(manifest)]
        if apply:
            argv.append('--apply')
        with patch.object(publisher, 'ROOT', root), patch.object(publisher, 'Client', return_value=client), \
             patch.object(publisher, 'guard', return_value=({'url': 'http://127.0.0.1:18098/football-portal/',
                          'adminPasswordFile': str(password)}, {})), patch('sys.argv', argv):
            if apply:
                with self.assertRaisesRegex(RuntimeError, 'stop-before-publishing'):
                    publisher.main()
            else:
                publisher.main()
        return root, client

    def test_first_apply_creates_private_receipt_directory(self):
        root, client = self.run_publication(True)
        report = json.loads((root / '.runtime/player-identity-review/publish-test.json').read_text(encoding='utf-8'))
        self.assertEqual(report['status'], 'PREPARING')
        self.assertEqual(report['reviewedPairs'], 1)
        client.login.assert_called_once()

    def test_read_only_plan_creates_no_private_output(self):
        root, client = self.run_publication(False)
        self.assertFalse((root / '.runtime').exists())
        client.login.assert_not_called()
