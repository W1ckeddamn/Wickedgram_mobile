"""Behavior checks for the registry validator; fixtures never change the real ledger."""
import copy
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

VALIDATOR = Path(__file__).with_name('validate_registry.py')


def fixture():
    return {
        'schema_version': 1,
        'snapshot': {'donor_commit': 'a' * 40, 'target_commit': 'b' * 40},
        'features': [{
            'id': 'MUS01', 'title': 'Local music library', 'area': 'Music',
            'parity': 'not_found', 'parity_note': 'Not found in inspected target.',
            'target_revision': 'b' * 40, 'readiness': 'unverified',
            'target_evidence': [], 'acceptance': [], 'checks': [], 'related_ids': [],
        }],
    }


class ValidateRegistry(unittest.TestCase):
    def run_validator(self, data):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / 'registry.json'
            path.write_text(json.dumps(data), encoding='utf-8')
            return subprocess.run([sys.executable, str(VALIDATOR), str(path)],
                text=True, capture_output=True, encoding='utf-8')

    def test_unverified_missing_feature_is_valid(self):
        result = self.run_validator(fixture())
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_duplicate_ids_are_rejected(self):
        data = fixture()
        data['features'].append(copy.deepcopy(data['features'][0]))
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def test_config_and_build_do_not_prove_verified(self):
        data = fixture()
        feature = data['features'][0]
        feature.update(parity='present', readiness='verified')
        feature['checks'] = [{'kind': 'build', 'result': 'pass', 'revision': 'b' * 40, 'detail': 'assembleFullArm64Debug passed'}]
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def verified_fixture(self):
        data = fixture()
        feature = data['features'][0]
        feature.update(parity='present', readiness='verified',
            target_evidence=[{'path': 'TMessagesProj/src/main/java/example/Library.java', 'symbol': 'openLibrary', 'summary': 'Applies selected source'}],
            acceptance=['Selecting another source changes the library and survives restart.'])
        feature['checks'] = [
            {'kind': 'build', 'result': 'pass', 'revision': 'b' * 40, 'detail': 'Full assemble command and APK evidence in log'},
            {'kind': 'device', 'result': 'pass', 'revision': 'b' * 40, 'detail': 'Scenario performed on test phone; result captured'},
        ]
        return data

    def test_source_build_device_and_acceptance_allow_verified(self):
        result = self.run_validator(self.verified_fixture())
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_stale_device_check_is_rejected(self):
        data = self.verified_fixture()
        data['features'][0]['checks'][1]['revision'] = 'c' * 40
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def test_failed_check_prevents_verified(self):
        data = self.verified_fixture()
        data['features'][0]['checks'][1]['result'] = 'fail'
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def test_missing_source_prevents_implemented(self):
        data = fixture()
        data['features'][0].update(readiness='implemented', parity='present')
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def test_unknown_related_id_is_rejected(self):
        data = fixture()
        data['features'][0]['related_ids'] = ['DOESNOTEXIST01']
        self.assertNotEqual(self.run_validator(data).returncode, 0)

    def test_malformed_enum_is_reported_without_traceback(self):
        data = fixture()
        data['features'][0].update(parity=[], readiness=[])
        result = self.run_validator(data)
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn('Traceback', result.stderr)
        self.assertIn('invalid parity', result.stderr)


if __name__ == '__main__':
    unittest.main()
