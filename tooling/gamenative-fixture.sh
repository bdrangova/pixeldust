#!/usr/bin/env bash
# Build an isolated launcher and an AVD-only receiver. Never use a real client's package.
set -euo pipefail
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/build-tools/36.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p build/gamenative-fixture
cd build/gamenative-fixture
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
(
    cd ../../apps/launcher
    cp -R gradle gradlew gradle.properties settings.gradle.kts "$work/"
    if [[ -f VERSION ]]; then cp VERSION "$work/"; fi
    mkdir "$work/app"
    cp -R app/src app/build.gradle.kts "$work/app/"
)
(
    cd "$work"
    python3 - <<'PY'
from pathlib import Path
def replace(file, old, new):
    path = Path(file)
    text = path.read_text()
    if text.count(old) != 1:
        raise ValueError(f"Check the test substitution in {file}")
    path.write_text(text.replace(old, new))
replace('app/build.gradle.kts', 'applicationIdSuffix = ".dev"', 'applicationIdSuffix = ".gncheck"')
replace('app/src/debug/res/values/strings.xml', 'Pixeldust Dev', 'Pixeldust PC Test')
replace('app/src/main/java/io/github/bdrangova/pixeldust/library/SteamLink.kt',
        '"com.xiaoji.egggame"', '"test.pixeldust.hub"')
replace('app/src/main/AndroidManifest.xml', '"app.gamenative"', '"test.pixeldust.pc"')
replace('app/src/main/java/io/github/bdrangova/pixeldust/launch/GameNative.kt',
        'PACKAGE = "app.gamenative"', 'PACKAGE = "test.pixeldust.pc"')
PY
    ./gradlew :app:assembleDebug
)
cp "$work/app/build/outputs/apk/debug/app-debug.apk" launcher.apk
cat > Marker.java <<'JAVA'
package test.pixeldust.pc;
import android.app.Activity;
import android.content.Intent;
import android.widget.TextView;

public class Marker extends Activity {
    private int count = 0;
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        showRequest(getIntent(), "Cold");
    }
    @Override protected void onNewIntent(Intent request) {
        super.onNewIntent(request);
        showRequest(request, "Warm");
    }
    private void showRequest(Intent request, String start) {
        int id = request.getIntExtra("app_id", -1);
        boolean valid = "app.gamenative.LAUNCH_GAME".equals(request.getAction())
            && id > 0 && "STEAM".equals(request.getStringExtra("game_source"))
            && request.getData() == null && request.getClipData() == null;
        String result = valid ? "STEAM " + id : Intent.ACTION_MAIN.equals(request.getAction())
            && !request.hasExtra("app_id") && !request.hasExtra("game_source")
            && request.getData() == null && request.getClipData() == null
            ? "Client only" : "Invalid request";
        TextView view = new TextView(this);
        view.setTextSize(24);
        view.setGravity(android.view.Gravity.CENTER);
        view.setText(start + " · " + result + " · Request " + (++count));
        setContentView(view);
    }
}
JAVA
cat > AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="test.pixeldust.pc" android:versionCode="1" android:versionName="Test 1">
    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="36" />
    <application android:label="PC test receiver" android:appCategory="game">
        <activity android:name=".Marker" android:exported="true" android:launchMode="singleTop">
            <intent-filter>
                <action android:name="app.gamenative.LAUNCH_GAME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>
        <activity-alias android:name=".Icon" android:targetActivity=".Marker" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
    </application>
</manifest>
XML
javac --release 17 -classpath "$jar" Marker.java
d8 --min-api 33 --lib "$jar" Marker.class
# The second package exposes only a launcher icon, with no game action.
sed -e 's/package="test.pixeldust.pc"/package="test.pixeldust.hub"/' \
    -e 's/PC test receiver/Hub test receiver/' -e 's/".Marker"/"test.pixeldust.pc.Marker"/g' \
    -e '/<activity /,/<\/activity>/ { /<intent-filter>/,/<\/intent-filter>/d; }' \
    AndroidManifest.xml > Hub.xml
for name in receiver hub; do
    manifest=AndroidManifest.xml
    if [[ "$name" == hub ]]; then manifest=Hub.xml; fi
    aapt2 link -o "$name.apk" -I "$jar" --manifest "$manifest"
    zip -q "$name.apk" classes.dex
    apksigner sign --ks "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" \
        --ks-pass pass:android --key-pass pass:android "$name.apk"
    apksigner verify "$name.apk"
done
apksigner verify launcher.apk
echo "Verified $PWD/launcher.apk, receiver.apk and hub.apk"
