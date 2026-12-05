"""Validate feature evidence structure without changing the ledger or running checks."""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[4]
PARITY = {'present', 'partial', 'not_found', 'needs_review', 'not_applicable'}
READINESS = {'unverified', 'planned', 'in_progress', 'implemented', 'verified', 'blocked', 'not_applicable'}
KINDS = {'static', 'build', 'unit', 'device'}


def validate(data, config_map=None):
    errors = []
    if not isinstance(data, dict) or data.get('schema_version') != 1:
        return ['schema_version must be 1 in a JSON object']
    snapshot = data.get('snapshot')
    if not isinstance(snapshot, dict) or not all(isinstance(snapshot.get(k), str) and snapshot[k].strip() for k in ('donor_commit', 'target_commit')):
        errors.append('snapshot requires donor_commit and target_commit')
    features = data.get('features')
    if not isinstance(features, list) or not features:
        return errors + ['features must be a nonempty list']
    ids = set()
    for number, feature in enumerate(features, 1):
        if not isinstance(feature, dict):
            errors.append(f'entry {number}: must be an object')
            continue
        fid = feature.get('id')
        prefix = str(fid or f'entry {number}')
        if not isinstance(fid, str) or not re.fullmatch(r'[A-Z]+\d+', fid):
            errors.append(f'{prefix}: invalid feature ID')
        elif fid in ids:
            errors.append(f'{prefix}: duplicate ID')
        else:
            ids.add(fid)
        for key in ('title', 'area', 'parity_note', 'target_revision'):
            if not isinstance(feature.get(key), str) or not feature[key].strip():
                errors.append(f'{prefix}: missing {key}')
        parity = feature.get('parity')
        if not isinstance(parity, str) or parity not in PARITY:
            errors.append(f'{prefix}: invalid parity')
        state = feature.get('readiness')
        if not isinstance(state, str) or state not in READINESS:
            errors.append(f'{prefix}: invalid readiness')
        lists = {}
        for key in ('target_evidence', 'acceptance', 'checks', 'related_ids'):
            value = feature.get(key)
            if not isinstance(value, list):
                errors.append(f'{prefix}: {key} must be a list')
                value = []
            lists[key] = value
        for condition in lists['acceptance']:
            if not isinstance(condition, str) or not condition.strip():
                errors.append(f'{prefix}: acceptance requires nonempty descriptions')
        for related in lists['related_ids']:
            if not isinstance(related, str):
                errors.append(f'{prefix}: related ID must be a string')
        for evidence in lists['target_evidence']:
            if not isinstance(evidence, dict) or not all(isinstance(evidence.get(k), str) and evidence[k].strip() for k in ('path', 'symbol', 'summary')):
                errors.append(f'{prefix}: source evidence requires path, symbol and summary')
                continue
            path = evidence['path'].replace('\\', '/')
            if path.startswith('/') or re.match(r'^[A-Za-z]:', path) or '..' in path.split('/'):
                errors.append(f'{prefix}: source path must be relative to target checkout')
        current_passes = set()
        current_failed = False
        for check in lists['checks']:
            if not isinstance(check, dict) or not all(isinstance(check.get(k), str) and check[k].strip() for k in ('kind', 'result', 'revision', 'detail')):
                errors.append(f'{prefix}: check requires kind, result, revision and detail')
                continue
            if check['kind'] not in KINDS or check['result'] not in {'pass', 'fail'}:
                errors.append(f'{prefix}: invalid check kind or result')
            if check['revision'] == feature.get('target_revision'):
                if check['result'] == 'pass':
                    current_passes.add(check['kind'])
                else:
                    current_failed = True
        if isinstance(state, str) and state in {'implemented', 'verified'}:
            if not lists['target_evidence']:
                errors.append(f'{prefix}: {state} requires source evidence of actual application')
            if not isinstance(parity, str) or parity not in {'present', 'partial'}:
                errors.append(f'{prefix}: {state} conflicts with target parity')
        if state == 'verified':
            if not lists['acceptance']:
                errors.append(f'{prefix}: verified requires acceptance scenarios')
            if not {'build', 'device'} <= current_passes:
                errors.append(f'{prefix}: verified requires build and device passes for target_revision')
            if current_failed:
                errors.append(f'{prefix}: verified conflicts with a current failed check')
    for feature in features:
        if not isinstance(feature, dict) or not isinstance(feature.get('related_ids'), list):
            continue
        for related in feature['related_ids']:
            if isinstance(related, str) and (related not in ids or related == feature.get('id')):
                errors.append(f'{feature.get("id")}: invalid related ID {related}')
    if config_map is not None:
        if not isinstance(config_map, dict) or any(not isinstance(k, str) or not isinstance(v, str) for k, v in config_map.items()):
            errors.append('config map must map field names to feature IDs')
        else:
            for field, fid in config_map.items():
                if fid not in ids:
                    errors.append(f'config field {field}: unknown feature ID {fid}')
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('registry', nargs='?', type=Path, default=ROOT/'docs/features/registry.json')
    parser.add_argument('--config-map', type=Path)
    args = parser.parse_args()
    try:
        data = json.loads(args.registry.read_text(encoding='utf-8'))
        mapping = json.loads(args.config_map.read_text(encoding='utf-8')) if args.config_map else None
        errors = validate(data, mapping)
    except (OSError, ValueError) as error:
        print(f'Invalid registry: {error}', file=sys.stderr)
        return 1
    if errors:
        print('\n'.join(errors), file=sys.stderr)
        return 1
    print(f'Valid registry: {len(data["features"])} features')
    print('Readiness: '+json.dumps(dict(Counter(f['readiness'] for f in data['features'])), ensure_ascii=False))
    print('Parity: '+json.dumps(dict(Counter(f['parity'] for f in data['features'])), ensure_ascii=False))
    return 0


if __name__ == '__main__':
    sys.exit(main())
