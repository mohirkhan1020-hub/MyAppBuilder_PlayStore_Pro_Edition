package com.myappbuilder.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.SecureRandom;

public class SigningKeystoreManager {
    private final SharedPreferences prefs;

    public SigningKeystoreManager(Context context) {
        prefs = context.getSharedPreferences("playstore_signing_vault", Context.MODE_PRIVATE);
    }

    // Get or permanently create a deterministic Signing Keystore ID per Package Name
    public String getOrCreatePermanentKeystoreBase64(String packageName) {
        String key = "ks_b64_" + packageName;
        String existing = prefs.getString(key, "");
        if (!existing.isEmpty()) return existing;

        byte[] seed = new byte[64];
        new SecureRandom().nextBytes(seed);
        String created = Base64.encodeToString(seed, Base64.NO_WRAP);
        prefs.edit()
                .putString(key, created)
                .putString("ks_alias_" + packageName, "playstore_release_key")
                .putString("ks_pass_" + packageName, "WevloSign@2026")
                .putInt("ver_code_" + packageName, 1)
                .putString("ver_name_" + packageName, "1.0.0")
                .apply();
        return created;
    }

    public String getKeyAlias(String packageName) {
        return prefs.getString("ks_alias_" + packageName, "playstore_release_key");
    }

    public String getKeyPassword(String packageName) {
        return prefs.getString("ks_pass_" + packageName, "WevloSign@2026");
    }

    public int getCurrentVersionCode(String packageName) {
        return prefs.getInt("ver_code_" + packageName, 1);
    }

    public String getCurrentVersionName(String packageName) {
        return prefs.getString("ver_name_" + packageName, "1.0.0");
    }

    // Auto-increment versionCode (+1) for seamless in-place update without uninstalling!
    public int bumpVersionForUpdate(String packageName) {
        int nextCode = getCurrentVersionCode(packageName) + 1;
        String nextName = "1.0." + (nextCode - 1);
        prefs.edit()
                .putInt("ver_code_" + packageName, nextCode)
                .putString("ver_name_" + packageName, nextName)
                .apply();
        return nextCode;
    }

    // Generates a complete Play Store + In-Place Update GitHub Actions Workflow YAML
    public String generatePlayStoreWorkflowYaml(String appName, String packageName, int versionCode, String versionName) {
        String alias = getKeyAlias(packageName);
        String pass = getKeyPassword(packageName);
        return "name: Wevlo PlayStore & Auto-Update Build\n\n" +
                "on:\n" +
                "  push:\n" +
                "    branches: [ main ]\n" +
                "  workflow_dispatch:\n\n" +
                "permissions:\n" +
                "  contents: write\n\n" +
                "jobs:\n" +
                "  build-release:\n" +
                "    runs-on: ubuntu-latest\n" +
                "    steps:\n" +
                "      - uses: actions/checkout@v4\n" +
                "      - name: Set up JDK 17\n" +
                "        uses: actions/setup-java@v4\n" +
                "        with:\n" +
                "          java-version: '17'\n" +
                "          distribution: 'temurin'\n" +
                "      - name: Generate Persistent Release Keystore\n" +
                "        run: |\n" +
                "          if [ ! -f release.jks ]; then\n" +
                "            keytool -genkey -v -keystore release.jks -alias " + alias + " -keyalg RSA -keysize 2048 -validity 10000 -storepass " + pass + " -keypass " + pass + " -dname \"CN=" + appName + ", OU=Mobile, O=Wevlo, L=Dhaka, S=BD, C=BD\"\n" +
                "          fi\n" +
                "      - name: Build Signed APK & Play Store AAB (v" + versionName + " / code " + versionCode + ")\n" +
                "        run: |\n" +
                "          chmod +x gradlew || true\n" +
                "          gradle assembleRelease bundleRelease\n" +
                "      - name: Upload APK & AAB Artifacts\n" +
                "        uses: actions/upload-artifact@v4\n" +
                "        with:\n" +
                "          name: " + appName.replace(" ", "_") + "_v" + versionName + "_PlayStore\n" +
                "          path: |\n" +
                "            app/build/outputs/apk/release/*.apk\n" +
                "            app/build/outputs/bundle/release/*.aab\n" +
                "      - name: Publish Public Release for Direct QR Install\n" +
                "        uses: softprops/action-gh-release@v2\n" +
                "        with:\n" +
                "          tag_name: v" + versionName + "." + versionCode + "\n" +
                "          files: |\n" +
                "            app/build/outputs/apk/release/*.apk\n" +
                "            app/build/outputs/bundle/release/*.aab\n";
    }
}
