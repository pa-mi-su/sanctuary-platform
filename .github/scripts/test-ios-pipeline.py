#!/usr/bin/env python3
"""Regression tests for simulator selection, reusable QA projects and phase failure propagation."""
import importlib.util
import json
import os
import plistlib
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('selector', Path(__file__).with_name('ios-select-simulator.py'))
selector = importlib.util.module_from_spec(spec)
spec.loader.exec_module(selector)

class SimulatorSelectionTest(unittest.TestCase):
    def fixtures(self):
        runtimes = {'runtimes': [dict(identifier='com.apple.CoreSimulator.SimRuntime.iOS-' + v.replace('.', '-'), version=v, isAvailable=available) for v, available in [('18.2', True), ('18.6', True), ('26.2', True), ('27.0', True), ('26.1', False)]]}
        devices = {'devices': {r['identifier']: [dict(name='iPhone 17 Pro Max', udid=r['version']+'-max', isAvailable=True), dict(name='iPhone 17', udid=r['version']+'-phone', isAvailable=True)] for r in runtimes['runtimes']}}
        return runtimes, devices

    def test_matches_sdk_and_prefers_standard_phone(self):
        runtimes, devices = self.fixtures()
        self.assertEqual('26.2-phone', selector.select(runtimes, devices, '26.2', '26.2'))

    def test_preserves_pinned_baseline_even_when_newer_runtimes_exist(self):
        runtimes, devices = self.fixtures()
        self.assertEqual('18.6-phone', selector.select(runtimes, devices, '26.2', '18.6'))

    def test_rejects_missing_phone_on_pinned_runtime_without_fallback(self):
        runtimes, devices = self.fixtures()
        devices['devices']['com.apple.CoreSimulator.SimRuntime.iOS-18-6'] = []
        with self.assertRaisesRegex(ValueError, 'refusing to change runtime'):
            selector.select(runtimes, devices, '26.2', '18.6')

    def test_rejects_missing_pinned_runtime(self):
        runtimes, devices = self.fixtures()
        with self.assertRaisesRegex(ValueError, 'Pinned iOS 18.7'):
            selector.select(runtimes, devices, '26.2', '18.7')

    def test_rejects_runtime_newer_than_sdk(self):
        runtimes, devices = self.fixtures()
        with self.assertRaises(ValueError): selector.select(runtimes, devices, '17.0', '18.6')

class PhaseRunnerTest(unittest.TestCase):
    def test_preserves_success_and_failure_diagnostics(self):
        for code in [0, 7]:
            with self.subTest(code=code), tempfile.TemporaryDirectory() as directory:
                env = dict(os.environ, RUNNER_TEMP=directory, GITHUB_STEP_SUMMARY=directory+'/summary')
                result = subprocess.run(['bash', str(ROOT/'.github/scripts/ios-run-phase.sh'), 'fixture', 'bash', '-c', f'printf "phase diagnostic\\n"; exit {code}'], env=env, capture_output=True, text=True)
                self.assertEqual(code, result.returncode, result.stderr)
                self.assertIn('phase diagnostic', result.stdout)
                self.assertIn('phase diagnostic', Path(directory, 'ios-fixture.log').read_text())
                self.assertIn(f'| {code} |', Path(directory, 'summary').read_text())

    def test_passes_arguments_without_shell_evaluation(self):
        with tempfile.TemporaryDirectory() as directory:
            env = dict(os.environ, RUNNER_TEMP=directory)
            result = subprocess.run(['bash', str(ROOT/'.github/scripts/ios-run-phase.sh'), 'fixture', 'printf', '%s', '$(exit 8)'], env=env, capture_output=True, text=True)
            self.assertEqual(0, result.returncode)
            self.assertIn('$(exit 8)', result.stdout)

@unittest.skipUnless(shutil.which('plutil'), 'QA project generation requires macOS plutil')
class ProjectGenerationTest(unittest.TestCase):
    def test_combines_all_journeys_with_stable_target_ids(self):
        with tempfile.TemporaryDirectory() as directory:
            command = ['python3', str(ROOT/'apps/ios/Scripts/prepare-gesture-ui-tests.py'), directory, str(ROOT/'apps/ios/Scripts/GestureUITests.swift'), str(ROOT/'apps/ios/Scripts/LearningUITests.swift')]
            subprocess.run(command, check=True, capture_output=True)
            project = Path(directory, 'Sanctuary.xcodeproj/project.pbxproj').read_bytes()
            data = plistlib.loads(project)
            apps = [o for o in data['objects'].values() if o.get('isa') == 'XCBuildConfiguration' and o.get('buildSettings', {}).get('PRODUCT_BUNDLE_IDENTIFIER') == 'com.pamisu.Sanctuary.EdgeQA.dev']
            self.assertTrue(apps)
            self.assertTrue(all(o['buildSettings']['INFOPLIST_KEY_SanctuaryAPIBaseURL'] == 'https://dev-api.mydailysanctuary.com' for o in apps))
            tests = Path(directory, 'EdgeBackUITests.swift').read_text()
            self.assertIn('class EdgeBackUITests', tests)
            self.assertIn('class LearningUITests', tests)
            self.assertNotIn('__LEARNING_FIXTURES__', tests)
            self.assertEqual(5, tests.count('@MainActor func test'))
            subprocess.run(command, check=True, capture_output=True)
            self.assertEqual(project, Path(directory, 'Sanctuary.xcodeproj/project.pbxproj').read_bytes())

if __name__ == '__main__': unittest.main()
