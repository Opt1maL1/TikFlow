import pathlib
import shutil
import subprocess
import tempfile
import unittest

from tikflow import dexpatch

ROOT = pathlib.Path(__file__).resolve().parents[1]


class SettingsRowHookTests(unittest.TestCase):
    def test_fragile_compose_settings_row_hook_removed(self):
        self.assertFalse(hasattr(dexpatch, "rewrite_settings_row"))
        self.assertFalse(hasattr(dexpatch, "SETTINGS_LABEL"))
        targets = "\n".join(dexpatch.rewrite_targets())
        self.assertNotIn("SettingsCell", targets)

    def test_settings_cell_is_safe_noop_without_obfuscated_lookups(self):
        source = (ROOT / "inject/java/dev/tikflow/SettingsCell.java").read_text(encoding="utf-8")
        self.assertNotIn("X.", source)
        self.assertNotIn("Class.forName", source)

    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_settings_cell_runtime_noop_behavior(self):
        with tempfile.TemporaryDirectory() as folder:
            work = pathlib.Path(folder)
            pkg = work / "dev/tikflow"
            pkg.mkdir(parents=True)
            (pkg / "SettingsCell.java").write_text(
                (ROOT / "inject/java/dev/tikflow/SettingsCell.java").read_text(encoding="utf-8"),
                encoding="utf-8",
            )
            (pkg / "Version.java").write_text(
                'package dev.tikflow; final class Version { static final String BRAND = "TikFlow"; }',
                encoding="utf-8",
            )
            (pkg / "Check.java").write_text(
                '''package dev.tikflow;
public class Check {
    public static void main(String[] args) {
        if (SettingsCell.drawn() || SettingsCell.likely()) throw new AssertionError("should stay off");
        if (!"TikFlow".equals(SettingsCell.title())) throw new AssertionError("unexpected title");
        if (!SettingsCell.draw(true, null) || SettingsCell.draw(false, null)) throw new AssertionError("draw changed flag");
        if (SettingsCell.again(null, true, false, 0) != null) throw new AssertionError("again must return null");
    }
}''',
                encoding="utf-8",
            )
            sources = [str(p) for p in pkg.glob("*.java")]
            built = subprocess.run(["javac", "-d", str(work)] + sources, capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            ran = subprocess.run(["java", "-cp", str(work), "dev.tikflow.Check"], capture_output=True, text=True)
            self.assertEqual(0, ran.returncode, ran.stderr)


if __name__ == "__main__":
    unittest.main()
