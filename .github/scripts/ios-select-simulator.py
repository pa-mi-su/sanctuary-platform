#!/usr/bin/env python3
"""Select one available iPhone on the explicitly pinned runtime supported by the selected SDK."""
import argparse
import json

def version(value):
    return tuple(int(part) for part in value.split('.'))

def select(runtimes, devices, sdk, runtime_version):
    supported = [r for r in runtimes['runtimes'] if r.get('isAvailable') and r['identifier'].startswith('com.apple.CoreSimulator.SimRuntime.iOS-') and version(r['version']) == version(runtime_version) and version(r['version'])[:2] <= version(sdk)[:2]]
    for runtime in sorted(supported, key=lambda r: version(r['version']), reverse=True):
        phones = [d for d in devices['devices'].get(runtime['identifier'], []) if d.get('isAvailable') and d['name'].startswith('iPhone')]
        if phones:
            # Prefer a standard-size phone to reduce simulator memory pressure.
            phones.sort(key=lambda d: ('Max' in d['name'] or 'Plus' in d['name'], d['name']))
            return phones[0]['udid']
    raise ValueError(f'Pinned iOS {runtime_version} runtime has no available iPhone supported by SDK {sdk}; refusing to change runtime implicitly')

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--runtimes', required=True)
    parser.add_argument('--devices', required=True)
    parser.add_argument('--sdk', required=True)
    parser.add_argument('--runtime-version', required=True)
    args = parser.parse_args()
    print(select(json.load(open(args.runtimes)), json.load(open(args.devices)), args.sdk, args.runtime_version))
