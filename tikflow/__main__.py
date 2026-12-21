"""TikFlow's command line.

    python3 -m tikflow path/to/tiktok.apk
"""

from __future__ import annotations

import argparse
import os
import sys

from .build import Build
from .toolchain import Toolchain

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="tikflow",
        description="Build TikFlow from an official TikTok apk.",
    )
    parser.add_argument("apk", nargs="?",
                        help="a universal TikTok apk (type APK, not BUNDLE)")
    parser.add_argument("-o", "--out", default=os.path.join(ROOT, "build", "tikflow.apk"),
                        help="where the finished apk goes")
    parser.add_argument("--work", default=os.path.join(ROOT, "work"),
                        help="scratch space for the dex files being rewritten")
    parser.add_argument("--tools", default=os.path.join(ROOT, "tools"),
                        help="where the downloaded tools are kept")
    parser.add_argument("--test", action="store_true",
                        help="a build for the people who paid for it: their account id "
                             "faintly on screen, and the mod's settings closed to "
                             "anyone without the supporter badge")
    parser.add_argument("--keystore", help="sign with this keystore instead of a debug key")
    parser.add_argument("--keystore-alias", default="androiddebugkey",
                        help="key alias (default: androiddebugkey)")
    parser.add_argument("--keystore-password",
                        default=os.environ.get("TIKFLOW_KEYSTORE_PASSWORD", "android"),
                        help="store password (default is Android's debug-key password; "
                             "or set TIKFLOW_KEYSTORE_PASSWORD)")
    parser.add_argument("--key-password",
                        default=os.environ.get("TIKFLOW_KEY_PASSWORD", "android"),
                        help="key password (default is Android's debug-key password; "
                             "or set TIKFLOW_KEY_PASSWORD)")
    parser.add_argument("--accent", metavar="RRGGBB",
                        help="bake this colour in where TikTok's pink is a picture rather "
                             "than code: vector icons, colour resources, selectors")
    parser.add_argument("--name", default="TikFlow",
                        help="application label shown in Android launcher and settings (default: TikFlow)")
    parser.add_argument("--package", default=None,
                        help="install as a separate app under this Android package name (e.g. com.tikfork.musically)")
    parser.add_argument("--strict", action="store_true",
                        help="fail the build if any optional obfuscated hook did not match")
    parser.add_argument("--check", action="store_true",
                        help="read-only compatibility check without building or modifying files")
    args = parser.parse_args(argv)

    if not args.apk:
        parser.error("a TikTok apk to build from")
    if not os.path.exists(args.apk):
        parser.error("no apk at %s" % args.apk)

    accent = None
    if args.accent:
        try:
            accent = 0xFF000000 | int(args.accent.lstrip("#"), 16)
        except ValueError:
            parser.error("--accent wants six hex digits, like 8DD1B0")

    tools = Toolchain(args.tools)
    build = Build(args.apk, args.out, ROOT, tools, args.work, args.keystore, accent,
                  args.keystore_alias, args.keystore_password, args.key_password,
                  test=args.test, label=args.name, strict=args.strict,
                  package=args.package)
    try:
        if args.check:
            return build.check_compat()
        build.run()
    except Exception as error:  # a build failure is a message, not a traceback
        print("\n\033[1;31mBuild failed:\033[0m %s" % error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
