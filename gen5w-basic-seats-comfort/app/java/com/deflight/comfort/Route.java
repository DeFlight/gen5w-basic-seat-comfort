package com.deflight.comfort;

/** How this build of the app is installed. build.sh sets NEMESIS_ONLY for the NEMESIS-only package. */
final class Route {
    private Route() {}

    /**
     * true: the NEMESIS-only package: settings, test requests and the status line are files in
     * the app's own folder, which its root service reads and writes. false: the HMG-API version:
     * they're HMG-API's saved values for the mod (setting-get / setting-set), shared with its
     * service.
     */
    static final boolean NEMESIS_ONLY = false;
}
