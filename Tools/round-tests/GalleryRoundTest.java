import static com.exteragram.messenger.utils.chats.GalleryRoundPolicy.*;

public class GalleryRoundTest {
    public static void main(String[] args) {
        assert durationMs(-1, -1, 60_000_000) == 60000;
        assert durationMs(-1, -1, 60_000_001) == 0;
        assert durationMs(5_000_000, -1, 65_000_000) == 60000;
        assert durationMs(10, 10, 20) == 0;
        assert durationMs(10, 21, 20) == 0;
        assert durationMs(100, 1101, 1200) == 2;
        assert size(384, 0, 1, 0) == null;
        assert size(384, Float.NaN, 1, 0) == null;
        assert size(384, 1, 1, 45) == null;
        assert size(384, 1, 0.5f, 90).equals(new Size(768, 384, 384));
        assert size(384, 1, 0.5f, 180).equals(new Size(384, 768, 384));
        for (int angle : new int[]{0,90,180,270}) {
            for (float fraction : new float[]{1f, 9/16f, 3/4f, 0.333f, 0.8f}) {
                for (int config : new int[]{0,384,511,640,1280,4096}) {
                    Size s = size(config, fraction, 1, angle);
                    assert s.side() % 16 == 0 && s.side() <= 1280;
                    assert (int)((angle % 180 == 0 ? s.width() : s.height()) * fraction) == s.side();
                    assert (angle % 180 == 0 ? s.height() : s.width()) == s.side();
                }
            }
        }
        System.out.println("Gallery round trim, rotation and crop checks passed");
    }
}
