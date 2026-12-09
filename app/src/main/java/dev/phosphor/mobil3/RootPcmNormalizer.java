package dev.phosphor.mobil3;

/** Interleaved stereo PCM16 to floats, sample for sample. The helper already captures at the ring's 48 kHz. */
public final class RootPcmNormalizer {
    public float[] convert(short[] stereo) {
        if (stereo.length < 2 || stereo.length > 960 || (stereo.length & 1) != 0) throw new IllegalArgumentException("pcm_count");
        float[] output = new float[stereo.length];
        for (int i = 0; i < stereo.length; i++) output[i] = stereo[i] / 32768f;
        return output;
    }
}
