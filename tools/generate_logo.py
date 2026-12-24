#!/usr/bin/env python3
"""Generate NIDA's original Android vector logo and adaptive launcher icons.

This deliberately uses programmatic vector paths rather than downloaded artwork.
Run from the repository root: python3 tools/generate_logo.py
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"

LOGO = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="128dp" android:height="128dp"
    android:viewportWidth="128" android:viewportHeight="128">
    <path android:fillColor="#FF081321"
        android:pathData="M64,3 C97.69,3 125,30.31 125,64 C125,97.69 97.69,125 64,125 C30.31,125 3,97.69 3,64 C3,30.31 30.31,3 64,3 Z"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.4" android:strokeLineCap="round"
        android:strokeColor="#FFFF85B8"
        android:pathData="M64,8 C88,8 109,23 117,44"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.4" android:strokeLineCap="round"
        android:strokeColor="#FFFFC77E"
        android:pathData="M117,44 C125,65 117,91 99,108"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.4" android:strokeLineCap="round"
        android:strokeColor="#FF7BE4C5"
        android:pathData="M99,108 C80,124 53,125 32,112"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.4" android:strokeLineCap="round"
        android:strokeColor="#FF74CFFF"
        android:pathData="M32,112 C10,98 2,72 10,49"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.4" android:strokeLineCap="round"
        android:strokeColor="#FFA99AFF"
        android:pathData="M10,49 C19,24 39,8 64,8"/>
    <path android:fillColor="#FF132840"
        android:pathData="M64,22 C87,22 106,41 106,64 C106,87 87,106 64,106 C41,106 22,87 22,64 C22,41 41,22 64,22 Z"/>
    <path android:fillColor="#00000000" android:strokeWidth="1.4"
        android:strokeColor="#66FFFFFF"
        android:pathData="M64,25 C85,25 103,43 103,64 C103,85 85,103 64,103 C43,103 25,85 25,64 C25,43 43,25 64,25 Z"/>
    <path android:fillColor="#00000000" android:strokeWidth="2" android:strokeLineCap="round"
        android:strokeColor="#BFFFFFFF"
        android:pathData="M43,47 C48,34 65,30 78,38"/>
    <path android:fillColor="#00000000" android:strokeWidth="7.5" android:strokeLineCap="round"
        android:strokeLineJoin="round" android:strokeColor="#FFF8FCFF"
        android:pathData="M44,83 L44,46 L84,83 L84,46"/>
    <path android:fillColor="#FFFFFFFF"
        android:pathData="M91,35 C93.2,35 95,36.8 95,39 C95,41.2 93.2,43 91,43 C88.8,43 87,41.2 87,39 C87,36.8 88.8,35 91,35 Z"/>
    <path android:fillColor="#FFFFFFFF"
        android:pathData="M36,91 C37.7,91 39,92.3 39,94 C39,95.7 37.7,97 36,97 C34.3,97 33,95.7 33,94 C33,92.3 34.3,91 36,91 Z"/>
</vector>
"""

BACKGROUND = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FF081321" android:pathData="M0,0 H108 V108 H0 Z"/>
    <path android:fillColor="#FF142A43" android:pathData="M54,6 C80.5,6 102,27.5 102,54 C102,80.5 80.5,102 54,102 C27.5,102 6,80.5 6,54 C6,27.5 27.5,6 54,6 Z"/>
</vector>
"""

FOREGROUND = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#00000000" android:strokeWidth="3.2"
        android:strokeLineCap="round" android:strokeColor="#FFFF85B8"
        android:pathData="M54,8 C75,8 93,21 99,40"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.2"
        android:strokeLineCap="round" android:strokeColor="#FFFFC77E"
        android:pathData="M99,40 C106,60 99,82 83,97"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.2"
        android:strokeLineCap="round" android:strokeColor="#FF7BE4C5"
        android:pathData="M83,97 C65,110 42,110 25,96"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.2"
        android:strokeLineCap="round" android:strokeColor="#FF74CFFF"
        android:pathData="M25,96 C7,82 2,60 9,40"/>
    <path android:fillColor="#00000000" android:strokeWidth="3.2"
        android:strokeLineCap="round" android:strokeColor="#FFA99AFF"
        android:pathData="M9,40 C17,21 34,8 54,8"/>
    <path android:fillColor="#FF17344F"
        android:pathData="M54,22 C72,22 86,36 86,54 C86,72 72,86 54,86 C36,86 22,72 22,54 C22,36 36,22 54,22 Z"/>
    <path android:fillColor="#00000000" android:strokeWidth="1.4"
        android:strokeColor="#77FFFFFF"
        android:pathData="M54,25 C70,25 83,38 83,54 C83,70 70,83 54,83 C38,83 25,70 25,54 C25,38 38,25 54,25 Z"/>
    <path android:fillColor="#00000000" android:strokeWidth="6.4"
        android:strokeLineCap="round" android:strokeLineJoin="round"
        android:strokeColor="#FFFFFFFF" android:pathData="M38,69 L38,39 L70,69 L70,39"/>
    <path android:fillColor="#FFFFFFFF"
        android:pathData="M76,30 C78.2,30 80,31.8 80,34 C80,36.2 78.2,38 76,38 C73.8,38 72,36.2 72,34 C72,31.8 73.8,30 76,30 Z"/>
</vector>
"""

ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/nida_icon_background"/>
    <foreground android:drawable="@drawable/nida_icon_foreground"/>
</adaptive-icon>
"""

def write(relative: str, content: str) -> None:
    path = ROOT / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")

def main() -> None:
    write("drawable/nida_logo.xml", LOGO)
    write("drawable/nida_icon_background.xml", BACKGROUND)
    write("drawable/nida_icon_foreground.xml", FOREGROUND)
    write("mipmap-anydpi-v26/ic_launcher.xml", ADAPTIVE)
    write("mipmap-anydpi-v26/ic_launcher_round.xml", ADAPTIVE)
    print("Generated NIDA vector logo and Android adaptive launcher icons.")

if __name__ == "__main__":
    main()
