#!/bin/bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
device="${1:?Pass a booted iOS simulator UDID}"
qa_dir="$(mktemp -d /tmp/sanctuary-calendar-layout-qa.XXXXXX)"
bundle=com.pamisu.Sanctuary.CalendarLayoutQA
app="$qa_dir/CalendarLayoutQA.app"
mkdir -p "$app"
python3 - "$root" "$qa_dir/CalendarCells.swift" <<'PYMODELS'
from pathlib import Path
import sys
source=(Path(sys.argv[1])/'apps/ios/Sanctuary/Features/Calendar/CalendarViews.swift').read_text()
parts=[]
for name in ['CalendarDateCell','DayCard']:
 start=source.index('private struct '+name+':')
 brace=source.index('{',start); depth=1; end=brace+1
 while depth:
  if source[end]=='{':depth+=1
  elif source[end]=='}':depth-=1
  end+=1
 parts.append(source[start:end].replace('private struct '+name, 'struct '+name, 1))
Path(sys.argv[2]).write_text('import SwiftUI\n'+ '\n'.join(parts))
PYMODELS
xcrun --sdk iphonesimulator swiftc -parse-as-library -sdk "$(xcrun --sdk iphonesimulator --show-sdk-path)" \
 -target "$(uname -m)-apple-ios16.6-simulator" -module-cache-path "$qa_dir/module-cache" \
 "$root/apps/ios/Sanctuary/Core/Domain/Entities.swift" \
 "$root/apps/ios/Sanctuary/UI/AppTheme.swift" "$root/apps/ios/Sanctuary/UI/Localization.swift" \
 "$qa_dir/CalendarCells.swift" "$root/apps/ios/Scripts/CalendarLayoutHarness.swift" -o "$app/CalendarLayoutQA"
python3 - "$app/Info.plist" <<'PY'
import plistlib,sys
with open(sys.argv[1],'wb') as f:
 plistlib.dump({'CFBundleIdentifier':'com.pamisu.Sanctuary.CalendarLayoutQA','CFBundleExecutable':'CalendarLayoutQA',
 'CFBundleName':'CalendarLayoutQA','CFBundlePackageType':'APPL','CFBundleVersion':'1','CFBundleShortVersionString':'1.0',
 'MinimumOSVersion':'16.6','UIDeviceFamily':[1,2],'UILaunchScreen':{},
 'UIApplicationSceneManifest':{'UIApplicationSupportsMultipleScenes':False,'UISceneConfigurations':{}}},f)
PY
codesign --force --sign - "$app" > /dev/null
xcrun simctl install "$device" "$app"
trap 'xcrun simctl terminate "$device" "$bundle" >/dev/null 2>&1 || true; xcrun simctl uninstall "$device" "$bundle" >/dev/null 2>&1 || true' EXIT
xcrun simctl launch "$device" "$bundle"
container="$(xcrun simctl get_app_container "$device" "$bundle" data)"
for ((attempt=0;attempt<120;attempt++)); do
  if [[ -f "$container/Documents/layout-results.json" ]]; then break; fi
  sleep 0.25
done
python3 - "$container/Documents/layout-results.json" <<'PY'
import json,sys
with open(sys.argv[1]) as f: result=json.load(f)
print(json.dumps(result,indent=2))
if not result['passed']:sys.exit(1)
PY
