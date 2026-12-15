"""Check the real bundled covers for unique content and native-platform parity."""
import hashlib
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
manifest = json.loads((root / "docs/design/home-artwork-v2.json").read_text())
digests = set()
for asset in manifest["assets"]:
    ios = (root / asset["iosPath"]).read_bytes()
    android = (root / asset["androidPath"]).read_bytes()
    assert ios == android, f"Different native artwork for {asset['name']}"
    digest = hashlib.sha256(ios).hexdigest()
    assert digest == asset["sha256"], f"Unexpected artwork modification: {asset['name']}"
    assert digest not in digests, f"Repeated cover: {asset['name']}"
    digests.add(digest)
daily = (root / "apps/ios/Sanctuary/Assets.xcassets/HomeEditorialScripture.imageset/scripture.png").read_bytes()
assert hashlib.sha256(daily).hexdigest() not in digests, "Daily Readings repeats another shelf cover"
print("Home artwork: eight distinct shelf covers; all seven new assets match across iOS and Android")
