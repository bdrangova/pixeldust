#!/usr/bin/env bash
# Build two versions of an emulator-only fixture. Neither installation nor device access is required.
set -euo pipefail
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
tools="$sdk/build-tools/36.0.0"
out="$PWD/build/launcher-fixture"
mkdir -p "$out"
export PATH="$JAVA_HOME/bin:$PATH"
cd "$out"
# Use the Android debug key for both versions, never a distribution key.
for version in 1 2; do
    label="Aardvark"
    icon="ic_menu_camera"
    if [[ $version == 2 ]]; then
        label="Zebra"
        icon="ic_menu_compass"
    fi
    cat > AndroidManifest.xml <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="test.pixeldust.fixture" android:versionCode="$version">
    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="36" />
    <application android:hasCode="false" android:label="Fixture">
        <activity android:name="android.app.Activity" android:exported="true" />
        <activity-alias android:name=".First" android:exported="true"
            android:targetActivity="android.app.Activity"
            android:label="A Very Long Title to Check Text Scaling, Selection and Full Detail Readability in Pixeldust">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
        <activity-alias android:name=".Second" android:exported="true"
            android:targetActivity="android.app.Activity" android:label="Atlas $version">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
EOF
    # Stable components with a rename, an icon-only update and enough rows to scroll.
    for index in {1..36}; do
        title="Sample $index"
        if [[ $index == 1 ]]; then title="$label"; fi
        if [[ $index == 2 ]]; then title="Badge"; fi
        cat >> AndroidManifest.xml <<EOF
        <activity-alias android:name=".Sample$index" android:exported="true"
            android:targetActivity="android.app.Activity" android:label="$title"
            android:icon="@android:drawable/$icon">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
EOF
    done
    cat >> AndroidManifest.xml <<EOF
    </application>
</manifest>
EOF
    "$tools/aapt2" link -o "$version.apk" -I "$sdk/platforms/android-36/android.jar" --manifest AndroidManifest.xml
    "$tools/apksigner" sign --ks "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" \
        --ks-pass pass:android --key-pass pass:android "$version.apk"
    "$tools/apksigner" verify "$version.apk"
    echo "Verified $out/$version.apk"
done
