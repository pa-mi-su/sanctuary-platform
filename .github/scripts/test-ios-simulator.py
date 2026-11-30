#!/usr/bin/env python3
import importlib.util
import pathlib
import unittest
import sys
sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location('selector', pathlib.Path(__file__).with_name('ios-select-simulator.py'))
selector = importlib.util.module_from_spec(spec)
spec.loader.exec_module(selector)

class SimulatorSelectionTest(unittest.TestCase):
    def choose(self, sdk='26.2', available=True, phones=True):
        runtimes = [{'identifier': f'com.apple.CoreSimulator.SimRuntime.iOS-{v}', 'version': v.replace('-', '.'), 'isAvailable': available} for v in ['27-0', '26-2-0', '26-1']]
        devices = {r['identifier']: [{'name': 'iPhone 17 Pro Max', 'udid': 'large'+r['version'], 'isAvailable': True, 'state': 'Shutdown'}, {'name': 'iPhone 17', 'udid': 'small'+r['version'], 'isAvailable': phones, 'state': 'Shutdown'}] for r in runtimes}
        return selector.select({'runtimes': runtimes}, {'devices': devices}, sdk)

    def test_newest_supported_runtime_and_small_phone(self):
        runtime, phone = self.choose()
        self.assertEqual('26.2.0', runtime['version'])
        self.assertEqual('small26.2.0', phone['udid'])

    def test_unavailable_phone_is_not_selected(self):
        self.assertEqual('large26.2.0', self.choose(phones=False)[1]['udid'])

    def test_no_supported_runtime_fails_explicitly(self):
        with self.assertRaises(ValueError): self.choose(sdk='18.0')
        with self.assertRaises(ValueError): self.choose(available=False)

    def test_booted_phone_preferred_within_supported_runtime(self):
        r = {'identifier': 'com.apple.CoreSimulator.SimRuntime.iOS-26-2', 'version': '26.2', 'isAvailable': True}
        phones = [{'name': 'iPhone 17', 'udid': 'cold', 'isAvailable': True, 'state': 'Shutdown'}, {'name': 'iPhone 17 Pro Max', 'udid': 'warm', 'isAvailable': True, 'state': 'Booted'}]
        self.assertEqual('warm', selector.select({'runtimes': [r]}, {'devices': {r['identifier']: phones}}, '26.2')[1]['udid'])

if __name__ == '__main__': unittest.main()
