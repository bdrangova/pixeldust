#!/usr/bin/env bash
# Synthetic VIEW receivers for a disposable AVD. Only read the short test marker.
set -euo pipefail
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/build-tools/36.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p build/runner-fixture
cd build/runner-fixture
cat > Marker.java <<'JAVA'
package test.pixeldust.runner;

import android.app.Activity;
import android.widget.TextView;
import java.io.InputStream;

public class Marker extends Activity {
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        TextView view = new TextView(this);
        view.setTextSize(24);
        view.setGravity(android.view.Gravity.CENTER);
        try (InputStream input = getContentResolver().openInputStream(getIntent().getData())) {
            String text = new String(input.readNBytes(16), java.nio.charset.StandardCharsets.UTF_8);
            view.setText(getPackageName() + " · " + (text.startsWith("PIXELDUST-") ? text : "Unexpected file"));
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
