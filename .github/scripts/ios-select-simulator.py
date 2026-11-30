#!/usr/bin/env python3
"""Choose an available iPhone on a runtime supported by the selected Xcode SDK."""
import argparse
import json
import re
import sys


def version(value):
    parts = [int(n) for n in re.findall(r'\d+', value)]
    return tuple((parts + [0, 0, 0])[:3])


def select(runtimes, devices, sdk):
    supported = [r for r in runtimes['runtimes']
                 if '.iOS-' in r['identifier'] and r.get('isAvailable', False)
                 and version(r['version']) <= version(sdk)]
    supported.sort(key=lambda r: version(r['version']), reverse=True)
    for runtime in supported:
        phones = [d for d in devices['devices'].get(runtime['identifier'], [])
                  if d.get('isAvailable', False) and d['name'].startswith('iPhone')]
        if phones:
            phones.sort(key=lambda d: (d.get('state') != 'Booted', 'Pro Max' in d['name'],
                                      'Plus' in d['name'], d['name']))
            return runtime, phones[0]
    raise ValueError(f'No available iPhone runtime supported by simulator SDK {sdk}')


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('--runtimes', required=True)
    p.add_argument('--devices', required=True)
    p.add_argument('--sdk', required=True)
    args = p.parse_args()
    with open(args.runtimes) as f:
        runtimes = json.load(f)
    with open(args.devices) as f:
        devices = json.load(f)
    runtime, device = select(runtimes, devices, args.sdk)
    print(f"Selected {device['name']} · iOS {runtime['version']}", file=sys.stderr)
    print(device['udid'])
