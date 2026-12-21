"""Verify Frames is safely stubbed off without network calls or rendering hooks."""
import pathlib
import shutil
import subprocess
import tempfile
import unittest

from tikflow import dexpatch

ROOT = pathlib.Path(__file__).resolve().parents[1]


class FramesPreviewRuntimeTest(unittest.TestCase):
    def test_frames_source_has_no_network_or_image_loader_hooks(self):
        source = (ROOT / "inject/java/dev/tikflow/Frames.java").read_text(encoding="utf-8")
        self.assertNotIn("Net.", source)
        self.assertNotIn("FrescoImageLoader", source)
        self.assertNotIn("Frames;", "\n".join(dexpatch.rewrite_targets()))

    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_frames_stub_returns_empty_and_passes_contact_through(self):
        with tempfile.TemporaryDirectory() as folder:
            work = pathlib.Path(folder)
            sources = {
                "android/view/View.java": "package android.view; public class View {}",
                "android/widget/LinearLayout.java": "package android.widget; public class LinearLayout {}",
                "android/os/Looper.java": "package android.os; public class Looper { public static Looper getMainLooper(){return new Looper();} }",
                "android/os/Handler.java": "package android.os; public class Handler { public Handler(Looper l){} public boolean post(Runnable r){r.run();return true;} }",
                "org/json/JSONObject.java": "package org.json; public class JSONObject {}",
                "com/ss/android/ugc/aweme/base/model/UrlModel.java": "package com.ss.android.ugc.aweme.base.model; public class UrlModel {}",
                "dev/tikflow/Mine.java": "package dev.tikflow; class Mine { interface Said { void said(boolean ok, String trouble); } }",
                "dev/tikflow/NativeRead.java": "package dev.tikflow; class NativeRead { static Object get(Object o, String name){return o;} }",
                "dev/tikflow/Frames.java": (ROOT / "inject/java/dev/tikflow/Frames.java").read_text(encoding="utf-8"),
                "dev/tikflow/Check.java": '''package dev.tikflow;
import com.ss.android.ugc.aweme.base.model.UrlModel;
public class Check {
    public static void main(String[] args) {
        if (!Frames.mine().isEmpty()) throw new AssertionError("frames must be empty");
        if (Frames.byId("supporter") != null) throw new AssertionError("no frame entries expected");
        UrlModel model = new UrlModel();
        if (Frames.contact(model) != model) throw new AssertionError("contact should pass UrlModel through");
        Frames.display(new Object());
    }
}''',
            }
            for rel, content in sources.items():
                p = work / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(content, encoding="utf-8")
            built = subprocess.run(["javac", "-d", str(work)] + [str(work / r) for r in sources], capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            ran = subprocess.run(["java", "-cp", str(work), "dev.tikflow.Check"], capture_output=True, text=True)
            self.assertEqual(0, ran.returncode, ran.stderr)


if __name__ == "__main__":
    unittest.main()
