package io.github.h1ddenadm1n.obscuretester;

/**
 * Constants shared between {@link MainActivity} and {@link ObscureOverlayService}, plus the
 * volatile state the activity reads back to render its controls.
 */
public final class OverlayState {
    public static final String ACTION_SHOW =
            "io.github.h1ddenadm1n.obscuretester.action.SHOW";
    public static final String ACTION_HIDE =
            "io.github.h1ddenadm1n.obscuretester.action.HIDE";
    public static final String ACTION_UPDATE =
            "io.github.h1ddenadm1n.obscuretester.action.UPDATE";

    public static final String EXTRA_ALPHA = "alpha";
    public static final String EXTRA_COLOR = "color";
    public static final String EXTRA_COVERAGE = "coverage";

    public static final int COVERAGE_FULL = 0;
    public static final int COVERAGE_TOP = 1;
    public static final int COVERAGE_BOTTOM = 2;

    /**
     * 0.8 is the AOSP default for {@code maximumObscuringOpacityForTouch}: at or below this value
     * touches still reach the window below, which is exactly the condition we want to reproduce.
     */
    public static final float DEFAULT_ALPHA = 0.8f;

    /** Opaque colour; window transparency comes from {@code LayoutParams.alpha} only. */
    public static final int DEFAULT_COLOR = 0xFFFF3333;

    public static volatile boolean showing;
    public static volatile float alpha = DEFAULT_ALPHA;
    public static volatile int color = DEFAULT_COLOR;
    public static volatile int coverage = COVERAGE_FULL;

    private OverlayState() {
    }
}
