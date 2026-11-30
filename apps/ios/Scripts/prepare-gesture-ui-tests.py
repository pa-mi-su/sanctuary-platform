#!/usr/bin/env python3
"""Create an isolated simulator-only XCTest project; never alter the real app's account.

Usage: python3 apps/ios/Scripts/prepare-gesture-ui-tests.py /tmp/sanctuary-gesture-qa
Then: xcodebuild -project <output>/Sanctuary.xcodeproj -scheme EdgeBackQA
      -configuration Debug-Dev -destination 'platform=iOS Simulator,id=<UDID>'
      CODE_SIGNING_ALLOWED=YES CODE_SIGN_IDENTITY=- test
"""
import pathlib
import re
import textwrap
import plistlib
import shutil
import subprocess
import sys
import uuid
import xml.etree.ElementTree as ET

source = pathlib.Path(__file__).resolve().parents[1]
out = pathlib.Path(sys.argv[1]).resolve()
out.mkdir(parents=True, exist_ok=True)
project = out / 'Sanctuary.xcodeproj'
shutil.copytree(source / 'Sanctuary.xcodeproj', project, dirs_exist_ok=True,
                ignore=shutil.ignore_patterns('xcodecloud', 'xcuserdata'))
for name in ['Sanctuary', 'SanctuaryLaunchInfo.plist']:
    link = out / name
    if not link.exists(): link.symlink_to(source / name)
pbx = project / 'project.pbxproj'
subprocess.run(['plutil', '-convert', 'xml1', str(pbx)], check=True)
p = plistlib.loads(pbx.read_bytes())
o = p['objects']
root = o[p['rootObject']]
app_id = next(k for k, v in o.items() if v.get('isa') == 'PBXNativeTarget' and v.get('name') == 'Sanctuary')
app = o[app_id]
version = None
for key in o[app['buildConfigurationList']]['buildConfigurations']:
    settings = o[key]['buildSettings']
    version = version or settings.get('MARKETING_VERSION')
    settings['PRODUCT_BUNDLE_IDENTIFIER'] = 'com.pamisu.Sanctuary.EdgeQA.dev'
    settings['INFOPLIST_KEY_CFBundleDisplayName'] = 'Sanctuary Edge QA'
    settings['INFOPLIST_KEY_SanctuaryAPIBaseURL'] = 'https://dev-api.mydailysanctuary.com'
assert version, 'App marketing version is required to seed isolated QA consent.'
test_source = out / 'EdgeBackUITests.swift'
suites = [pathlib.Path(arg).resolve() for arg in sys.argv[2:]] or [source / 'Scripts/GestureUITests.swift']
test_text = '\n\n'.join(suite.read_text() for suite in suites).replace('__APP_VERSION__', str(version))
if '__LEARNING_FIXTURES__' in test_text:
    fixtures = source.parent.parent / 'contracts/learning/v1/examples.json'
    test_text = re.sub(r'(?m)^([ \t]*)__LEARNING_FIXTURES__$', lambda match: textwrap.indent(fixtures.read_text(), match[1]), test_text)
test_source.write_text(test_text)
generated_id = 0
def add(isa, **fields):
    global generated_id
    generated_id += 1
    # Stable target IDs let Xcode reuse cached objects across regenerated QA projects.
    key = uuid.uuid5(uuid.NAMESPACE_URL, f'sanctuary-edge-qa/{generated_id}/{isa}').hex[:24].upper()
    assert key not in o, 'Generated QA identifier collides with the application project'
    o[key] = dict(isa=isa, **fields)
    return key
ref = add('PBXFileReference', lastKnownFileType='sourcecode.swift', path=str(test_source), sourceTree='<absolute>')
build = add('PBXBuildFile', fileRef=ref)
product = add('PBXFileReference', explicitFileType='wrapper.cfbundle', includeInIndex=0, path='EdgeBackUITests.xctest', sourceTree='BUILT_PRODUCTS_DIR')
phases = [add('PBXSourcesBuildPhase', buildActionMask=2147483647, files=[build], runOnlyForDeploymentPostprocessing=0),
          add('PBXFrameworksBuildPhase', buildActionMask=2147483647, files=[], runOnlyForDeploymentPostprocessing=0)]
configs = [add('XCBuildConfiguration', name=name, buildSettings={
    'GENERATE_INFOPLIST_FILE': 'YES', 'PRODUCT_BUNDLE_IDENTIFIER': 'com.pamisu.Sanctuary.EdgeQATests',
    'PRODUCT_NAME': '$(TARGET_NAME)', 'SWIFT_VERSION': '5.0', 'IPHONEOS_DEPLOYMENT_TARGET': '16.6',
    'TARGETED_DEVICE_FAMILY': '1,2', 'TEST_TARGET_NAME': 'Sanctuary', 'CODE_SIGN_STYLE': 'Automatic',
    'ENABLE_TESTING_SEARCH_PATHS': 'YES'}) for name in dict.fromkeys(o[key]['name'] for key in o[app['buildConfigurationList']]['buildConfigurations'])]
config = add('XCConfigurationList', buildConfigurations=configs, defaultConfigurationIsVisible=0, defaultConfigurationName='Debug-Dev')
proxy = add('PBXContainerItemProxy', containerPortal=p['rootObject'], proxyType=1, remoteGlobalIDString=app_id, remoteInfo='Sanctuary')
dep = add('PBXTargetDependency', target=app_id, targetProxy=proxy)
target = add('PBXNativeTarget', name='EdgeBackUITests', productName='EdgeBackUITests', productReference=product,
             productType='com.apple.product-type.bundle.ui-testing', buildConfigurationList=config,
             buildPhases=phases, buildRules=[], dependencies=[dep])
root['targets'].append(target)
o[root['productRefGroup']]['children'].append(product)
pbx.write_bytes(plistlib.dumps(p))
scheme_dir = project / 'xcshareddata/xcschemes'
scheme = ET.parse(scheme_dir / 'Sanctuary-Dev.xcscheme')
def reference(parent):
    ET.SubElement(parent, 'BuildableReference', BuildableIdentifier='primary', BlueprintIdentifier=target,
                  BuildableName='EdgeBackUITests.xctest', BlueprintName='EdgeBackUITests', ReferencedContainer='container:Sanctuary.xcodeproj')
entry = ET.SubElement(scheme.getroot().find('BuildAction/BuildActionEntries'), 'BuildActionEntry',
                      buildForTesting='YES', buildForRunning='NO', buildForProfiling='NO', buildForArchiving='NO', buildForAnalyzing='YES')
reference(entry)
action = scheme.getroot().find('TestAction')
testables = action.find('Testables')
if testables is None: testables = ET.SubElement(action, 'Testables')
reference(ET.SubElement(testables, 'TestableReference', skipped='NO'))
scheme.write(scheme_dir / 'EdgeBackQA.xcscheme', encoding='utf-8', xml_declaration=True)
print(project)
