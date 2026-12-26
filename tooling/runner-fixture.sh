#!/usr/bin/env bash
# Synthetic emulator receivers for a disposable AVD. Only read the short test marker.
set -euo pipefail
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/build-tools/36.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p build/runner-fixture
cd build/runner-fixture
cat > Marker.java <<'JAVA'
package test.pixeldust.runner;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;
import java.io.InputStream;

public class Marker extends Activity {
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        TextView view = new TextView(this);
        view.setTextSize(24);
        view.setGravity(android.view.Gravity.CENTER);
        Intent request = getIntent();
        try {
            String result;
            if (request.hasExtra("ROM") || request.hasExtra("ROM_PATH")) {
                boolean core = request.hasExtra("ROM");
                String path = request.getStringExtra(core ? "ROM" : "ROM_PATH");
                String expected = getApplicationInfo().dataDir + "/cores/mgba_libretro_android.so";
                boolean ok = path.startsWith("/storage/") && path.endsWith(".gba")
                    && request.getData() == null && request.getClipData() == null
                    && (request.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0
                    && (core ? Intent.ACTION_MAIN.equals(request.getAction())
                        && expected.equals(request.getStringExtra("LIBRETRO"))
                        : Intent.ACTION_VIEW.equals(request.getAction()));
                result = ok ? (core ? "RetroArch mgba" : "PathExtra") : "Unexpected path request";
            } else {
                Uri uri = request.getData();
                boolean extra = request.hasExtra("bootPath");
                boolean main = Intent.ACTION_MAIN.equals(request.getAction());
                if (extra && uri == null) uri = Uri.parse(request.getStringExtra("bootPath"));
                if (uri == null || !uri.equals(request.getClipData().getItemAt(0).getUri())
                    || (main && !extra) || (!main && !Intent.ACTION_VIEW.equals(request.getAction())))
                    throw new IllegalArgumentException();
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    String text = new String(input.readNBytes(16), java.nio.charset.StandardCharsets.UTF_8);
                    String route = extra ? (main ? "MainUriExtra" : "UriExtra") : "View";
                    result = text.startsWith("PIXELDUST-") ? text + " · " + route : "Unexpected file";
                }
            }
            view.setText(getPackageName() + " · " + result);
        } catch (Exception problem) {
            view.setText("File unavailable");
        }
        setContentView(view);
    }
}
JAVA
javac --release 17 -classpath "$jar" Marker.java
d8 --min-api 33 --lib "$jar" Marker.class
for name in alpha beta; do
    cat > AndroidManifest.xml <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="test.pixeldust.runner.$name" android:versionCode="1">
    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="36" />
    <application android:label="Runner $name">
        <activity android:name="test.pixeldust.runner.Marker" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:scheme="content" android:mimeType="application/octet-stream" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF
    aapt2 link -o "$name.apk" -I "$jar" --manifest AndroidManifest.xml
    zip -q "$name.apk" classes.dex
    apksigner sign --ks "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" \
        --ks-pass pass:android --key-pass pass:android "$name.apk"
    apksigner verify "$name.apk"
    echo "Verified $PWD/$name.apk"
done


# Import these from Settings → Emulators on the test AVD.
for profile in alpha beta; do
    route='{"method":"MainUriExtra","extra":"bootPath"}'
    if [[ "$profile" == beta ]]; then route='{"method":"RetroArch"}'; fi
    cat > "$profile.json" <<EOF
{
  "name": "Sample $profile",
  "packageName": "test.pixeldust.runner.$profile",
  "activity": "test.pixeldust.runner.Marker",
  "games": {"Game Boy Advance": ["gba"]},
  "route": $route
}
EOF
done
