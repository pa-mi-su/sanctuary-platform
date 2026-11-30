#!/bin/bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
fixture="${1:?Pass a disposable DEV learner fixture JSON}"
[[ -f "$fixture" ]]
qa_dir="$(mktemp -d /tmp/sanctuary-live-learning.XXXXXX)"
trap 'rm -rf "$qa_dir"' EXIT
# The API's announcement DTOs currently live with their SwiftUI view. Compile the
# unchanged DTO declarations without pulling a complete app UI into this check.
python3 - "$root" "$qa_dir/AnnouncementDTOs.swift" <<'PY'
from pathlib import Path
import sys
source=(Path(sys.argv[1])/'apps/ios/Sanctuary/Features/Announcements/AnnouncementInboxView.swift').read_text()
models=source[source.index('struct SanctuaryAnnouncement:'):source.index('@MainActor final class AnnouncementInboxStore:')]
Path(sys.argv[2]).write_text('import Foundation\n'+models)
PY
xcrun swiftc -module-cache-path "$qa_dir/modules" \
 "$root/apps/ios/Sanctuary/Core/Domain/Entities.swift" \
 "$root/apps/ios/Sanctuary/Core/Domain/RepositoryProtocols.swift" \
 "$root/apps/ios/Sanctuary/Core/Domain/AccountContentReminder.swift" \
 "$root/apps/ios/Sanctuary/Core/Domain/AnnouncementInboxState.swift" \
 "$root/apps/ios/Sanctuary/Core/Application/PlatformConfiguration.swift" \
 "$qa_dir/AnnouncementDTOs.swift" \
 "$root/apps/ios/Sanctuary/Core/Data/API/SanctuaryAPIClient.swift" \
 "$root/apps/ios/Sanctuary/Core/Domain/Learning.swift" \
 "$root/apps/ios/Scripts/verify-live-learning.swift" -o "$qa_dir/check"
"$qa_dir/check" "$fixture"
