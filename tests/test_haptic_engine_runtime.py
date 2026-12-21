"""Verify HapticEngine defaults, PowerSaver interop, and SettingsActivity wiring."""
import pathlib
import shutil
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / "inject/java/dev/tikflow"

STUBS = {
    "android/content/SharedPreferences.java": """package android.content;
import java.util.*;
public class SharedPreferences {
    public static final SharedPreferences ONE = new SharedPreferences();
    public final Map<String, Object> map = new HashMap<>();
    public boolean getBoolean(String k, boolean d) { Object v = map.get(k); return v instanceof Boolean ? (Boolean) v : d; }
    public int getInt(String k, int d) { Object v = map.get(k); return v instanceof Integer ? (Integer) v : d; }
    public Editor edit() { return new Editor(); }
    public class Editor {
        public Editor putBoolean(String k, boolean v) { map.put(k, v); return this; }
        public Editor putInt(String k, int v) { map.put(k, v); return this; }
        public void apply() {}
    }
}""",
    "android/content/Context.java": """package android.content;
public class Context {
    public static final int MODE_PRIVATE = 0;
    public static final String VIBRATOR_SERVICE = "vibrator";
    public SharedPreferences getSharedPreferences(String n, int m) { return SharedPreferences.ONE; }
    public Context getApplicationContext() { return this; }
    public Object getSystemService(String name) { return null; }
}""",
    "android/os/Build.java": "package android.os; public class Build { public static String MANUFACTURER = \"Google\", BRAND = \"google\"; public static class VERSION { public static int SDK_INT = 34; } }",
    "android/os/Handler.java": "package android.os; public class Handler {}",
    "android/os/PowerManager.java": "package android.os; public class PowerManager { public static class WakeLock { public void acquire(){} public void acquire(long t){} } }",
    "android/os/SystemClock.java": "package android.os; public class SystemClock { public static long now = 1000L; public static long uptimeMillis() { return now; } }",
    "android/os/VibrationEffect.java": "package android.os; public class VibrationEffect { public static final int DEFAULT_AMPLITUDE = -1, EFFECT_CLICK = 0, EFFECT_DOUBLE_CLICK = 1, EFFECT_HEAVY_CLICK = 5, EFFECT_TICK = 2; public static VibrationEffect createOneShot(long ms, int amp){ return new VibrationEffect(); } public static VibrationEffect createWaveform(long[] t, int r){ return new VibrationEffect(); } public static VibrationEffect createWaveform(long[] t, int[] a, int r){ return new VibrationEffect(); } public static VibrationEffect createPredefined(int id){ return new VibrationEffect(); } }",
    "android/os/Vibrator.java": "package android.os; import android.media.AudioAttributes; public class Vibrator { public int calls; public boolean hasVibrator(){return false;} public boolean hasAmplitudeControl(){return false;} public void vibrate(long ms){calls++;} public void vibrate(long[] p, int r){calls++;} public void vibrate(VibrationEffect e){} public void vibrate(VibrationEffect e, AudioAttributes a){} }",
    "android/media/AudioAttributes.java": "package android.media; public class AudioAttributes { public static final int USAGE_ASSISTANCE_SONIFICATION = 13, CONTENT_TYPE_SONIFICATION = 4; public static class Builder { public Builder setUsage(int u){return this;} public Builder setContentType(int c){return this;} public AudioAttributes build(){return new AudioAttributes();} } }",
    "android/hardware/Sensor.java": "package android.hardware; public class Sensor {}",
    "android/hardware/SensorEventListener.java": "package android.hardware; public interface SensorEventListener {}",
    "android/hardware/SensorManager.java": "package android.hardware; import android.os.Handler; public class SensorManager { public boolean registerListener(SensorEventListener l, Sensor s, int p){return true;} public boolean registerListener(SensorEventListener l, Sensor s, int p, int m){return true;} public boolean registerListener(SensorEventListener l, Sensor s, int p, Handler h){return true;} public boolean registerListener(SensorEventListener l, Sensor s, int p, int m, Handler h){return true;} }",
    "android/view/HapticFeedbackConstants.java": "package android.view; public class HapticFeedbackConstants { public static final int LONG_PRESS = 0, VIRTUAL_KEY = 1, FLAG_IGNORE_GLOBAL_SETTING = 2, KEYBOARD_TAP = 3, CLOCK_TICK = 4, CONTEXT_CLICK = 6; }",
    "android/view/View.java": "package android.view; import android.content.Context; public class View { public int haptics; public Context getContext(){ return new Context(); } public boolean performHapticFeedback(int c){ haptics++; return true; } public boolean performHapticFeedback(int c, int f){ haptics++; return true; } }",
    "dev/tikflow/TikFlow.java": "package dev.tikflow; import android.content.Context; public class TikFlow { public static final String PREFS = \"tikflow\"; static Context ctx = new Context(); public static Context context(){ return ctx; } }",
    "dev/tikflow/Flags.java": "package dev.tikflow; class Flags { static void resetCache(){} }",
    "dev/tikflow/MotionBlur.java": "package dev.tikflow; class MotionBlur { static void set(boolean b){} }",
    "dev/tikflow/Feed.java": "package dev.tikflow; class Feed { static final String KEY_LIVE = \"hide_live\"; static boolean hides(String k){return true;} static void setHides(String k, boolean b){} }",
    "dev/tikflow/Local.java": "package dev.tikflow; class Local { static String of(String s){return s;} }",
}

HARNESS = """package dev.tikflow;
import android.content.SharedPreferences;
import android.view.HapticFeedbackConstants;
import android.view.View;
public class HapticTest {
    static void ck(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
    public static void main(String[] args) {
        // 1. Default state: off and does not run
        ck(!HapticEngine.isEnabled(), "HapticEngine must be OFF by default");
        ck(!HapticEngine.play(new android.content.Context(), HapticEngine.TAP_CRISP), "play() must no-op when OFF");
        View v = new View();
        PowerSaver.performHapticFeedback(v, HapticFeedbackConstants.KEYBOARD_TAP);
        ck(v.haptics == 1, "native haptic passes through when PowerSaver and HapticEngine are both OFF");

        // 2. Case A: PowerSaver disableHaptics was false -> stays false on enable & disable
        ck(!PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics initially false");
        HapticEngine.setEnabled(true);
        ck(HapticEngine.isEnabled(), "HapticEngine enabled");
        ck(!PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics stays false");
        HapticEngine.setEnabled(false);
        ck(!HapticEngine.isEnabled(), "HapticEngine disabled");
        ck(!PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics stays false after disable");

        // 3. Case B: PowerSaver disableHaptics was true -> paused while engine ON, restored on engine OFF
        PowerSaver.setDisableHaptics(true);
        ck(PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics turned on");
        HapticEngine.setEnabled(true);
        ck(HapticEngine.isEnabled(), "HapticEngine enabled");
        ck(!PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics must be turned OFF when HapticEngine turns ON");
        HapticEngine.setEnabled(false);
        ck(!HapticEngine.isEnabled(), "HapticEngine disabled");
        ck(PowerSaver.isDisableHaptics(), "PowerSaver disableHaptics must be restored to ON when HapticEngine turns OFF");

        // 4. Case C: User manually disables haptics in PowerSaver while HapticEngine is ON
        HapticEngine.setEnabled(true);
        ck(!PowerSaver.isDisableHaptics(), "PowerSaver paused again");
        PowerSaver.setDisableHaptics(true);
        ck(PowerSaver.isDisableHaptics(), "PowerSaver manually re-enabled");
        ck(!HapticEngine.isEnabled(), "HapticEngine turns OFF when user enables PowerSaver disable-haptics");
        ck(!SharedPreferences.ONE.getBoolean(HapticEngine.KEY_RESTORE_POWER_HAPTICS, false), "restore flag cleared on manual override");
    }
}
"""


class HapticEngineRuntimeTest(unittest.TestCase):
    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_haptic_engine_defaults_and_power_saver_interop(self):
        with tempfile.TemporaryDirectory() as folder:
            root = pathlib.Path(folder)
            files = dict(STUBS)
            files["dev/tikflow/HapticEngine.java"] = (JAVA / "HapticEngine.java").read_text(encoding="utf-8")
            files["dev/tikflow/PowerSaver.java"] = (JAVA / "PowerSaver.java").read_text(encoding="utf-8")
            files["dev/tikflow/HapticTest.java"] = HARNESS
            paths = []
            for rel, src in files.items():
                p = root / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(src, encoding="utf-8")
                paths.append(str(p))
            built = subprocess.run(["javac", "-encoding", "UTF-8", "-d", str(root)] + paths, capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            ran = subprocess.run(["java", "-cp", str(root), "dev.tikflow.HapticTest"], capture_output=True, text=True)
            self.assertEqual(0, ran.returncode, ran.stderr)

    def test_settings_activity_has_optimization_and_extras(self):
        settings = (JAVA / "SettingsActivity.java").read_text(encoding="utf-8")
        self.assertIn('Local.of("Оптимизация")', settings)
        self.assertIn('Local.of("Extras")', settings)
        self.assertIn("private void extrasPage()", settings)
        self.assertIn('Local.of("Премиальный виброотклик")', settings)
        self.assertIn("HapticEngine.isEnabled()", settings)


if __name__ == "__main__":
    unittest.main()
