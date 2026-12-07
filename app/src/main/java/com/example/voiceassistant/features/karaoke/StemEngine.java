package com.example.voiceassistant.features.karaoke;

import java.io.File;

/**
 * The seam to the AI source-separation runtime (sherpa-onnx separation API or onnxruntime). Nothing in this package depends on the
 * library; the app registers an implementation with {@link KaraokeEngines#set} once the dependency is added (see NEEDS-karaoke.md).
 */
public interface StemEngine {
    /** Sample rate the model wants; the job resamples nothing, so the engine must accept or convert (44100 for Spleeter). */
    int sampleRate();

    /** Loads the downloaded model. False when it cannot run on this phone. */
    boolean load(File modelFile);

    /**
     * Returns the instrumental (accompaniment) of one stereo chunk, same length as the input: {left, right}, values -1..1.
     * Called on the karaoke worker thread, one chunk at a time. Returns null on failure.
     */
    float[][] instrumental(float[] left, float[] right, int sampleRate);

    void close();
}
