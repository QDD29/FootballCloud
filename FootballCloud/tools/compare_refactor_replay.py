# 用途：逐项对照隔离环境中的接口、页面、业务和数据库验收记录。
"""Read and compare two manifests. Relative report paths resolve beside each manifest."""

import argparse
import json
import re
from pathlib import Path


GENERATED_ID = re.compile(
    r'(?:scenario|offer|sim-player|lineup|obligation|loan|event|clause|training|copy|usr|injury)'
    r'-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}'
)
WORKFLOWS = ('trade', 'lineup', 'training', 'injury')


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def reports(manifest):
    home = manifest.resolve().parent
    files = read(manifest)
    return {key: read(home / value) for key, value in files.items()}


def equivalent(left, right, forward, reverse):
    if type(left) is not type(right):
        return False
    if isinstance(left, dict):
        return left.keys() == right.keys() and all(equivalent(left[key], right[key], forward, reverse) for key in left)
    if isinstance(left, list):
        return len(left) == len(right) and all(equivalent(a, b, forward, reverse) for a, b in zip(left, right))
    if isinstance(left, str):
        if GENERATED_ID.sub('<generated>', left) != GENERATED_ID.sub('<generated>', right):
            return False
        return all(
            a[:-36] == b[:-36] and forward.setdefault(a, b) == b and reverse.setdefault(b, a) == a
            for a, b in zip(GENERATED_ID.findall(left), GENERATED_ID.findall(right))
        )
    return left == right


def workflow_checks(report):
    checks = report['checks']
    if isinstance(checks, dict):
        return checks
    if any(item['result'] != 'PASS' for item in checks):
        raise ValueError('Workflow report contains a failed assertion')
    return [[item['name'], item['result'], item.get('detail')] for item in checks]


def compare(before, after, images):
    failures = []

    def check(ok, name):
        if not ok:
            failures.append(name)

    for name in ('http', 'liveBrowser', 'marketDraft', 'database', 'restart'):
        check(bool(before[name]) and before[name] == after[name], name)
    check(isinstance(before['restart'], dict) and all(value is True for value in before['restart'].values()),
          'restart assertions')
    workflow_totals = {}
    for domain in WORKFLOWS:
        left, right = (workflow_checks(report[domain]) for report in (before, after))
        check(bool(left) and equivalent(left, right, {}, {}), domain)
        workflow_totals[domain] = len(left)
    first, second = before['browser'], after['browser']
    check(bool(first) and first.keys() == second.keys(), 'browser scenario set')
    differences = set()
    screenshot_count = 0
    for scenario in first.keys() & second.keys():
        control, candidate = first[scenario], second[scenario]
        for part in ('observations', 'calls', 'errors'):
            check(control[part] == candidate[part], f'{scenario} {part}')
        check(not control['errors'] and not candidate['errors'], f'{scenario} runtime errors')
        check(control['screens'].keys() == candidate['screens'].keys(), f'{scenario} screenshot set')
        screenshot_count += len(control['screens'])
        differences.update(
            f'{scenario}-{shot}.png' for shot, digest in control['screens'].items()
            if digest != candidate['screens'].get(shot)
        )
    proof = {row['file']: row for row in images}
    unexplained = sorted(name for name in differences if name not in proof or proof[name]['outsideBaselineRepeats'] > 0)
    check(not unexplained, 'browser pixel differences outside baseline repeats')
    return {
        'result': 'FAIL' if failures else 'PASS',
        'httpCases': len(before['http']),
        'workflowChecks': workflow_totals,
        'browserScenarios': len(first),
        'screenshots': screenshot_count,
        'unexplainedScreenshots': unexplained,
        'failures': failures,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('before', type=Path)
    parser.add_argument('after', type=Path)
    parser.add_argument('--pixel-proof', type=Path, help='JSON array of differences compared with repeated baseline captures')
    args = parser.parse_args()
    proof = read(args.pixel_proof) if args.pixel_proof else []
    result = compare(reports(args.before), reports(args.after), proof)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return int(result['result'] != 'PASS')


if __name__ == '__main__':
    raise SystemExit(main())
