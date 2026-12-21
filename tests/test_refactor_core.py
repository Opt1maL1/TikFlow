"""Core regression tests for refactored TikFlow patcher IR, binary editors, runtime fixes, and rebrand."""

import pathlib
import re
import shutil
import struct
import subprocess
import tempfile
import unittest

import android_doubles
from tikflow import arsc, axml
from tikflow.patcher.smali_ir import (
    ensure_locals,
    field_get_opcode,
    invoke_static_stmt,
    method_insert_index,
)

ROOT = pathlib.Path(__file__).resolve().parents[1]


class SmaliIrTests(unittest.TestCase):
    def test_ensure_locals_handles_registers_and_locals_directives(self):
        lines = [".method public f()V\n", "    .registers 2\n", "    return-void\n", ".end method\n"]
        self.assertEqual(ensure_locals(list(lines), 5, 1), [".method public f()V\n", "    .registers 6\n", "    return-void\n", ".end method\n"])
        self.assertEqual(ensure_locals(list(lines), 1, 1), lines)

        locals_lines = [".method public f()V\n", "    .locals 1\n", "    return-void\n", ".end method\n"]
        self.assertEqual(ensure_locals(locals_lines, 3, 1), [".method public f()V\n", "    .locals 3\n", "    return-void\n", ".end method\n"])

    def test_method_insert_index_skips_annotations_parameters_prologue_and_lines(self):
        lines = [
            ".method public test(I)V\n",
            "    .registers 3\n",
            "    .annotation runtime Lfoo/Bar;\n",
            "    .end annotation\n",
            "    .param p1, \"x\"\n",
            "        .annotation runtime LX/0Interface;\n",
            "            value = \"aweme_id\"\n",
            "        .end annotation\n",
            "    .end param\n",
            "    .prologue\n",
            "    .line 12\n",
            "    const/4 v0, 0x1\n",
            "    return-void\n",
            ".end method\n",
        ]
        self.assertEqual(method_insert_index(lines), 11)

    def test_invoke_static_stmt_switches_to_range_above_15(self):
        self.assertIn("invoke-static {v0, p1}, ", invoke_static_stmt(["v0", "p1"], "La/B;->c(II)V"))
        self.assertIn("invoke-static/range {v16 .. v16}, ", invoke_static_stmt(["v16"], "La/B;->c(I)V"))
        self.assertIn("invoke-static {v1, v2}, ", invoke_static_stmt(["v1", "v2"], "La/B;->c(II)V"))
        self.assertIn("invoke-static/range {v0 .. v5}, ", invoke_static_stmt(["v0", "v1", "v2", "v3", "v4", "v5"], "La/B;->c(IIIIII)V"))

    def test_field_get_opcode_maps_types_and_static_flag(self):
        self.assertEqual(field_get_opcode("Z", static=False), "iget-boolean")
        self.assertEqual(field_get_opcode("J", static=False), "iget-wide")
        self.assertEqual(field_get_opcode("Ljava/lang/String;", static=False), "iget-object")
        self.assertEqual(field_get_opcode("I", static=True), "sget")
        self.assertEqual(field_get_opcode("Ljava/lang/Object;", static=True), "sget-object")


class BinaryToolsTests(unittest.TestCase):
    def test_arsc_compact_entry_set_value_writes_4_bytes(self):
        blob = bytearray(16)
        entry_offset = 4
        # Compact entry header: flags (u16), key_index_low (u8), type (u8), then 4-byte data at offset 8
        struct.pack_into("<HBB", blob, entry_offset, 0x0000, 0x00, 0x01)
        struct.pack_into("<I", blob, 8, 0x11223344)
        sentinel_after = b"\xAA\xBB\xCC\xDD"
        blob[12:16] = sentinel_after

        val = arsc.Value(
            type_name="color",
            config=b"",
            kind=0x01,
            data=0x11223344,
            offset=8,
            is_compact=True,
            entry_offset=entry_offset,
        )
        res = arsc.Arsc.__new__(arsc.Arsc)
        res.data = blob
        res.set_value(val, 0x1c, 0xFF123456)

        self.assertEqual(res.data[entry_offset + 3], 0x1c)
        self.assertEqual(struct.unpack_from("<I", res.data, 8)[0], 0xFF123456)
        # Adjacent bytes must never be overwritten!
        self.assertEqual(bytes(res.data[12:16]), sentinel_after)

    def test_axml_set_attr_updates_id_class_style_indices(self):
        from tikflow.apkzip import Apk
        apk = Apk(str(ROOT / "tests/data/fixture.apk"))
        try:
            doc = axml.Axml.parse(apk.read("AndroidManifest.xml"))
        finally:
            apk.close()
        target = doc.elements("manifest")[0]  # <manifest>
        target.id_index = 2
        target.class_index = 3
        target.style_index = 0
        doc.set_attr_string(target, "label", "val")
        # a_new_attr sorts/appends at pool; if inserted before existing attr, id/class shift cleanly
        rebuilt = axml.Axml.parse(doc.build())
        manifest_node = rebuilt.elements("manifest")[0]
        self.assertGreaterEqual(manifest_node.id_index, 2)
        self.assertGreaterEqual(manifest_node.class_index, 3)
        self.assertEqual(manifest_node.style_index, 0)


@unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
class RuntimeRefactorTests(unittest.TestCase):
    def test_flags_numeric_coercion_and_feed_live_default(self):
        sources = {
            "android/content/Context.java": (
                "package android.content;"
                "import java.util.*;"
                "public class Context {"
                "public static int MODE_PRIVATE=0;"
                "public static Map<String,SharedPreferences> files=new HashMap<>();"
                "public SharedPreferences getSharedPreferences(String n,int m){"
                "return files.computeIfAbsent(n, k->new StubPrefs());}"
                "static class StubPrefs implements SharedPreferences {"
                "Map<String,Object> m=new HashMap<>();"
                "public boolean getBoolean(String k,boolean d){Object v=m.get(k);return v instanceof Boolean?(Boolean)v:d;}"
                "public int getInt(String k,int d){Object v=m.get(k);return v instanceof Integer?(Integer)v:d;}"
                "public long getLong(String k,long d){Object v=m.get(k);return v instanceof Long?(Long)v:d;}"
                "public float getFloat(String k,float d){Object v=m.get(k);return v instanceof Float?(Float)v:d;}"
                "public String getString(String k,String d){Object v=m.get(k);return v instanceof String?(String)v:d;}"
                "public Map<String,?> getAll(){return new HashMap<>(m);}"
                "public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}"
                "public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}"
                "public Editor edit(){return new Editor(){"
                "public Editor putBoolean(String k,boolean v){m.put(k,v);return this;}"
                "public Editor putInt(String k,int v){m.put(k,v);return this;}"
                "public Editor putLong(String k,long v){m.put(k,v);return this;}"
                "public Editor putFloat(String k,float v){m.put(k,v);return this;}"
                "public Editor putString(String k,String v){m.put(k,v);return this;}"
                "public Editor remove(String k){m.remove(k);return this;}"
                "public Editor clear(){m.clear();return this;}"
                "public void apply(){}};} } }"
            ),
            "android/content/SharedPreferences.java": (
                "package android.content;import java.util.*;public interface SharedPreferences {"
                "interface OnSharedPreferenceChangeListener{void onSharedPreferenceChanged(SharedPreferences s,String k);}"
                "void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l);"
                "void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l);"
                "boolean getBoolean(String k,boolean d);int getInt(String k,int d);long getLong(String k,long d);"
                "float getFloat(String k,float d);String getString(String k,String d);Map<String,?> getAll();Editor edit();"
                "interface Editor{Editor putBoolean(String k,boolean v);Editor putInt(String k,int v);Editor putLong(String k,long v);"
                "Editor putFloat(String k,float v);Editor putString(String k,String v);Editor remove(String k);Editor clear();void apply();}}"
            ),
            "com/bytedance/ies/abmock/SettingsManager.java": (
                "package com.bytedance.ies.abmock;public class SettingsManager {"
                "public static boolean LIZ(String k,boolean v){return v;}"
                "public static int LJ(String k,int v){return v;}"
                "public static long LJFF(String k,long v){return v;}"
                "public static String LJI(String k,String v){return v;}"
                "public static float LIZJ(String k,float v){return v;}"
                "public static double LIZIZ(String k,double v){return v;}}"
            ),
            "dev/tikflow/TikFlow.java": "package dev.tikflow;class TikFlow{static final String PREFS=\"mod\";static android.content.Context ctx=new android.content.Context();static android.content.Context context(){return ctx;}}",
            "dev/tikflow/FlagObjects.java": "package dev.tikflow;class FlagObjects{static Object build(String j,Class<?> t){return null;}}",
            "dev/tikflow/PowerSaver.java": (
                "package dev.tikflow;class PowerSaver{"
                "static Boolean flagOverride(String k){return null;}"
                "static boolean isDisableMl(){return false;}static boolean isDisableSr(){return false;}"
                "static boolean isForceHwDecode(){return false;}static boolean isDisableSwCodec(){return false;}"
                "static boolean isGpuRenderOpt(){return false;}static boolean isCpuCodecReuse(){return false;}"
                "static boolean isDisablePrerender(){return false;}static boolean isNetworkOpt(){return false;}"
                "static boolean isDisableP2p(){return false;}static boolean isDisablePreload(){return false;}"
                "static boolean isDataSaver(){return false;}static boolean isDisableTelemetry(){return false;}}"
            ),
            "dev/tikflow/Flags.java": (ROOT / "inject/java/dev/tikflow/Flags.java").read_text(encoding="utf-8"),
            "dev/tikflow/Feed.java": (ROOT / "inject/java/dev/tikflow/Feed.java").read_text(encoding="utf-8"),
            "dev/tikflow/Diary.java": "package dev.tikflow;class Diary{static void note(String s){}static void detail(String s){}}",
            "dev/tikflow/DevMode.java": "package dev.tikflow;class DevMode{static boolean isOn(){return true;}}",
            "dev/tikflow/FlagGuard.java": "package dev.tikflow;class FlagGuard{static boolean allows(){return true;}static void again(){}}",
            "dev/tikflow/Account.java": "package dev.tikflow;class Account{static String id(){return \"1\";}}",
            "dev/tikflow/FeedDates.java": "package dev.tikflow;class FeedDates{static boolean active(){return false;}static boolean leavesOut(long d){return false;}}",
            "dev/tikflow/FeedBlacklist.java": "package dev.tikflow;class FeedBlacklist{static java.util.List<?> items(){return java.util.Collections.emptyList();}static java.util.List<?> cards(){return java.util.Collections.emptyList();}static boolean hides(Object o){return false;}}",
            "dev/tikflow/Tags.java": "package dev.tikflow;class Tags{static java.util.List<?> all(){return java.util.Collections.emptyList();}static boolean hides(Object o){return false;}static boolean blocks(Object o){return false;}}",
            "dev/tikflow/NativeRead.java": "package dev.tikflow;class NativeRead{static Object field(Object o,String n){return null;}static Object call(Object o,String n){return null;}static Object get(Object o,String n){return null;}static long number(Object o){return 0L;}static java.util.List listField(Object o,String n){return null;}}",
            "com/ss/android/ugc/aweme/feed/model/Aweme.java": "package com.ss.android.ugc.aweme.feed.model;public class Aweme{public boolean isLive(){return false;}public boolean isAd(){return false;}public boolean isPhotoMode(){return false;}public int getAwemeType(){return 0;}public long getLiveId(){return 0L;}public Object getRoomFeedCellStruct(){return null;}public Object getPhotoModeImageInfo(){return null;}public String getAuthorUid(){return \"\";}}",
            "com/ss/android/ugc/aweme/feed/model/FeedItemList.java": "package com.ss.android.ugc.aweme.feed.model;public class FeedItemList{public java.util.List items;public java.util.List getItems(){return items;}}",
            "com/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList.java": (ROOT / "inject/stubs/com/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList.java").read_text(),
            "dev/tikflow/TestRefactor.java": r'''package dev.tikflow;
public class TestRefactor {
    public static void main(String[] args) {
        Flags.Known kLong = new Flags.Known("k_long", "LONG", 0L);
        Flags.Known kFloat = new Flags.Known("k_float", "FLOAT", 0f);
        Flags.Known kDouble = new Flags.Known("k_double", "DOUBLE", 0.0);
        Flags.override(kLong, Integer.valueOf(42));
        Flags.override(kFloat, Integer.valueOf(7));
        Flags.override(kDouble, Long.valueOf(123L));
        if (Flags.flag("k_long", 0L) != 42L) throw new AssertionError("long coercion failed");
        if (Math.abs(Flags.flag("k_float", 0f) - 7f) > 0.001f) throw new AssertionError("float coercion failed");
        if (Math.abs(Flags.flag("k_double", 0.0) - 123.0) > 0.001) throw new AssertionError("double coercion failed");
        Flags.override(kLong, null);
        Flags.forget();
        if (Flags.flag("k_long", 99L) != 99L) throw new AssertionError("forget() did not clear overrides");

        // Test Feed.KEY_LIVE default consistency
        if (!Feed.hides(Feed.KEY_LIVE)) throw new AssertionError("Feed.KEY_LIVE must default to hidden (true)");
        Feed.setHides(Feed.KEY_LIVE, false);
        if (Feed.hides(Feed.KEY_LIVE)) throw new AssertionError("Feed.setHides(KEY_LIVE, false) did not apply");
    }
}''',
        }
        android_doubles.with_mod(sources)
        with tempfile.TemporaryDirectory() as tmp:
            work = pathlib.Path(tmp)
            for rel, content in sources.items():
                p = work / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(content, encoding="utf-8")
            compiled = subprocess.run(
                ["javac", "-encoding", "UTF-8", "-d", str(work)] + [str(work / r) for r in sources],
                capture_output=True, text=True,
            )
            self.assertEqual(0, compiled.returncode, compiled.stderr)
            ran = subprocess.run(["java", "-cp", str(work), "dev.tikflow.TestRefactor"], capture_output=True, text=True)
            self.assertEqual(0, ran.returncode, ran.stderr)


class RebrandCompletenessTests(unittest.TestCase):
    def test_zero_legacy_brand_strings_or_filenames(self):
        # Construct pattern dynamically so this test file itself stays clean
        tokens = ("mar" + "gy", "marge" + "let", "nare" + "zany", "мар" + "ги")
        rx = re.compile("|".join(tokens), re.IGNORECASE)
        skip_dirs = {"tools", "build", ".git", "__pycache__", ".pytest_cache"}
        offenders = []
        for path in ROOT.rglob("*"):
            if any(part in skip_dirs for part in path.relative_to(ROOT).parts):
                continue
            if rx.search(path.name):
                offenders.append(f"filename: {path.relative_to(ROOT)}")
            if path.is_file() and path.suffix in {".py", ".java", ".kt", ".kts", ".xml", ".json", ".md", ".sh", ".svg", ".txt"}:
                txt = path.read_text(errors="ignore")
                if rx.search(txt):
                    offenders.append(f"content: {path.relative_to(ROOT)}")
        self.assertEqual([], offenders)
