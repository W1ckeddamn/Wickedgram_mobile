import static com.exteragram.messenger.utils.network.NetworkDiagnosticsPolicy.*;

public final class NetworkDiagnosticsTest {
    public static void main(String[] args) {
        assert bytesPerSecond(100, 2100, 2000) == 1000;
        assert bytesPerSecond(100, 50, 1000) == 0;
        assert bytesPerSecond(100, 300, 0) == 0;
        assert bytesPerSecond(-1, 100, 1000) == 0;
        assert bytesPerSecond(0, Long.MAX_VALUE, 1000) == Long.MAX_VALUE;
        long[] fast = {120, 30, 60};
        var quiet = recommend(fast, false, true, 0, 0, false);
        assert quiet.medianMs() == 60 && quiet.downloadMode() == 1 && !quiet.uploadBoost();
        assert fast[0] == 120; // measurement order is retained
        assert recommend(fast, false, false, 0, 0, true).uploadBoost();
        long down = 4L << 20, up = 1L << 20;
        var busy = recommend(fast, false, true, down, up, false);
        assert busy.downloadMode() == 2 && busy.uploadBoost();
        assert recommend(fast, false, true, down - 1, up - 1, false).downloadMode() == 1;
        assert !recommend(fast, false, true, down - 1, up - 1, false).uploadBoost();
        assert recommend(fast, false, false, down, up, false).downloadMode() == 1;
        assert recommend(fast, true, true, down, up, true).downloadMode() == 0;
        assert !recommend(fast, true, true, down, up, true).uploadBoost();
        assert recommend(new long[]{10, 510, 30}, false, true, down, up, false).downloadMode() == 0;
        assert recommend(new long[]{350, 450, 200}, false, true, down, up, false).downloadMode() == 0;
        assert recommend(new long[]{100, 150, 80}, false, true, down, up, false).downloadMode() == 1;
        for (long[] invalid : new long[][]{{10}, {1, 2, -1}, {1, 2, 3, 4}}) {
            try {
                recommend(invalid, false, true, 0, 0, false);
                throw new AssertionError("Accepted invalid test");
            } catch (IllegalArgumentException expected) {}
        }
        System.out.println("Network diagnostics checks passed");
    }
}
