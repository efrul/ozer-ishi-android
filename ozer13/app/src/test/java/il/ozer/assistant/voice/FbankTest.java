package il.ozer.assistant.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FbankTest {
    @Test
    public void framesReady() {
        assertEquals(99, Fbank.framesReady(16000, false));
        assertEquals(100, Fbank.framesReady(16000, true));
        assertEquals(0, Fbank.framesReady(100, false));
        assertEquals(1, Fbank.framesReady(100, true));
    }

    @Test
    public void silenceIsFloor() {
        Fbank fb = new Fbank();
        float[] wav = new float[1600];
        float[] out = new float[Fbank.MEL];
        fb.frame(wav, wav.length, 3, out, 0);
        float floor = (float) Math.log(1.1920929e-07f);
        for (float v : out) assertEquals(floor, v, 1e-4);
    }

    @Test
    public void toneLandsInItsMelBand() {
        Fbank fb = new Fbank();
        for (double hz : new double[]{300, 1000, 3000}) {
            float[] wav = new float[4000];
            for (int i = 0; i < wav.length; i++) wav[i] = (float) (0.3 * Math.sin(2 * Math.PI * hz * i / Fbank.SR));
            float[] out = new float[Fbank.MEL];
            fb.frame(wav, wav.length, 10, out, 0);
            int best = 0;
            for (int b = 1; b < Fbank.MEL; b++) if (out[b] > out[best]) best = b;
            // מרכז הערוץ b: ml + (b+1)*dm
            double ml = Fbank.melScale(20), mh = Fbank.melScale(7600), dm = (mh - ml) / (Fbank.MEL + 1);
            double center = ml + (best + 1) * dm;
            double expect = Fbank.melScale(hz);
            assertTrue(hz + "Hz -> band " + best, Math.abs(center - expect) <= 1.5 * dm);
        }
    }
}
