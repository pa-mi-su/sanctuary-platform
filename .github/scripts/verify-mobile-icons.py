#!/usr/bin/env python3
"""Retain the approved blue-and-gold app artwork in every shipped icon size."""
import hashlib
import json
import re
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "apps/android/app/src/main"
IOS = ROOT / "apps/ios"
contract = json.loads(Path(__file__).with_name("mobile-icon-hashes.json").read_text())
for name, expected in contract.items():
    assert hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == expected, (
        f"{name}: approved app artwork changed; review all platform icon sizes together"
    )

catalog = IOS / "Sanctuary/Assets.xcassets/AppIcon.appiconset"
for entry in json.loads((catalog / "Contents.json").read_text())["images"]:
    assert str((catalog / entry["filename"]).relative_to(ROOT)) in contract

project = (IOS / "Sanctuary.xcodeproj/project.pbxproj").read_text()
for key in ("ASSETCATALOG_COMPILER_APPICON_NAME", "INFOPLIST_KEY_CFBundleIconName"):
    values = re.findall(rf"{key} = ([^;]+);", project)
    assert len(values) == 6 and set(values) == {"AppIcon"}, f"Unexpected iOS icon configuration: {key}"

ns = "{http://schemas.android.com/apk/res/android}"
application = ET.parse(ANDROID / "AndroidManifest.xml").getroot().find("application")
assert application.get(ns + "icon") == "@mipmap/ic_launcher"
assert application.get(ns + "roundIcon") == "@mipmap/ic_launcher_round"
metadata = {e.get(ns + "name"): e for e in application.findall("meta-data")}
assert metadata["com.google.firebase.messaging.default_notification_icon"].get(ns + "resource") == "@drawable/ic_notification"
for name in ("ic_launcher", "ic_launcher_round"):
    icon = ET.parse(ANDROID / f"res/mipmap-anydpi-v26/{name}.xml").getroot()
    assert icon.find("foreground").get(ns + "drawable") == "@drawable/ic_launcher_foreground"

# All app-owned alert builders must use the shared brand helper.
for name in ("AndroidReminderScheduler.kt", "AndroidPushNotifications.kt"):
    source = (ANDROID / f"java/app/sanctuary/android/{name}").read_text()
    assert source.count("NotificationCompat.Builder(") == source.count(".sanctuaryIcons(context)"), name
    assert ".setSmallIcon(" not in source, name
print("Approved iOS/Android app artwork and notification icon routing verified.")
