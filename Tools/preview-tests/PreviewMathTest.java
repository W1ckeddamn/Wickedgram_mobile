import com.exteragram.messenger.preferences.components.preview.PreviewMath;

import java.util.Arrays;

public final class PreviewMathTest {

    private static void near(float expected, float actual) {
        if (Math.abs(expected - actual) > 0.001f) {
            throw new AssertionError("expected " + expected + " but was " + actual);
        }
    }

    private static void tabs(int[] actual, int... expected) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError("expected " + Arrays.toString(expected) + " but was " + Arrays.toString(actual));
        }
    }

    public static void main(String[] args) {
        near(0f, PreviewMath.ringProgress(0));
        near(0.5f, PreviewMath.ringProgress(1300));
        near(1f, PreviewMath.ringProgress(3000));
        near(0f, PreviewMath.ringProgress(3200));

        near(0f, PreviewMath.ringWaveDegrees(0));
        near(15f, PreviewMath.ringWaveDegrees(300));
        near(-15f, PreviewMath.ringWaveDegrees(900));

        near(3f, PreviewMath.ringStrokeDp(false, 8));
        near(8f, PreviewMath.ringStrokeDp(true, 8));

        near(0f, PreviewMath.swipeCycle(100, 400, 200));
        near(0.5f, PreviewMath.swipeCycle(400, 400, 200));
        near(1f, PreviewMath.swipeCycle(700, 400, 200));
        near(1.5f, PreviewMath.swipeCycle(1000, 400, 200));
        near(0f, PreviewMath.swipeCycle(1200, 400, 200));

        near(1f, PreviewMath.pageScale(0f, 20));
        near(0.8f, PreviewMath.pageScale(-0.5f, 20));
        near(1f, PreviewMath.pageScale(1.08f, 20));
        near(1f, PreviewMath.pageScale(0.5f, 0));

        tabs(PreviewMath.visibleTabs(false, true, false, false, false), 0, 2, 6, 7);
        tabs(PreviewMath.visibleTabs(true, true, true, true, true), 0, 1, 3, 4, 5, 7);
        tabs(PreviewMath.visibleTabs(false, false, false, false, false), 0, 6, 7);
        System.out.println("PreviewMathTest passed");
    }
}
