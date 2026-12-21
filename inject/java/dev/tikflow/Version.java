package dev.tikflow;

/**
 * Written by the build. Do not edit.
 *
 * MOD is this repository's VERSION file; TIKTOK is what the apk this
 * was built from calls itself. The second is there so a person
 * reporting something can say which TikTok it happened on.
 *
 * TEST marks a build made for restricted builds. A release build
 * has it false and none of that code ever runs.
 */
final class Version {

    private Version() {}

    static final String BRAND = "TikFlow";
    static final String MOD = "1.2";
    /** What the update is called, from VERSION-NAME; empty when it has no name. */
    static final String NAME = "";
    static final String TIKTOK = "47.2.41";
    static final String BUILD_DATE = "20.12.2026";
    static final boolean TEST = false;
    /** A profiling build (TIKFLOW_PROFILE=1): the mod's probes write to the log. */
    static final boolean PROFILE = false;
    /** Built into TikTok Lite: only what does not need TikTok's own classes runs. */
    static final boolean LITE = false;
}
