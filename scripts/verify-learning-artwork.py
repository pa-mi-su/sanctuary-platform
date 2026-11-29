#!/usr/bin/env python3
"""Prevent mismatched learning art across the three shipped clients."""
from pathlib import Path
import hashlib,json
root=Path(__file__).resolve().parents[1]
manifest=json.loads((root/'docs/learning/artwork.json').read_text())
for asset in manifest['assets']:
    for relative in asset['paths']:
        path=root/relative
        assert path.is_file(),f'Missing learning illustration: {relative}'
        assert hashlib.sha256(path.read_bytes()).hexdigest()==asset['sha256'],f'Learning artwork drift: {relative}'
print('All four original learning illustrations match across iOS, Android and web.')
