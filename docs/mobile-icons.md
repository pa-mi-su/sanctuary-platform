# Mobile app and notification icons

The approved icon is the blue-background, gold outlined arch and cross in
`apps/ios/Sanctuary/Assets.xcassets/AppIcon.appiconset`. Retain this artwork.
The retired green-background, rendered arch icon must not be reintroduced.

All six iOS build configurations use the same AppIcon catalog, including its
notification-size images. iOS chooses notification branding from the installed
app; there is no separate icon field in our APNs payload. If a device shows the
retired green artwork, first confirm the installed app's version and build and
update to a build containing this catalog. Existing delivered notifications or
system icon caches may need to refresh; changing the push payload will not
replace their icon. Avoid deleting an installation just to refresh an icon
without considering its locally stored data.

Android launcher icons use the same blue-and-gold artwork. App-created reminder
and announcement notifications share `NotificationBranding.kt`: a monochrome
arch-and-cross small icon (Android renders small icons using their alpha mask)
and the approved full-color artwork as the large icon. Firebase's automatic
background notifications use the same small icon through manifest metadata.
The OS controls the final layout and whether a large icon is displayed.

Run `python3 .github/scripts/verify-mobile-icons.py` to verify every approved
iOS/Android raster asset, all iOS icon build settings, and Android icon routing.
Both mobile pipelines run this check. Intentional future artwork changes must
review all icon sizes together and update `mobile-icon-hashes.json`.
