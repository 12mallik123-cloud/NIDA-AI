package com.nida.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream

/**
 * Offline wake-word front-end. Vosk remains the full command recognizer;
 * sherpa-onnx only detects the short wake phrase on the same PCM stream.
 */
class NidaWakeWordDetector(context: Context) : AutoCloseable {
    private val spotter: KeywordSpotter
    private val stream: OnlineStream
    private var closed = false

    init {
        val dir = "model-kws"
        val model = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(
                encoder = "$dir/encoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                decoder = "$dir/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                joiner = "$dir/joiner-epoch-12-avg-2-chunk-16-left-64.onnx"
            ),
            tokens = "$dir/tokens.txt",
            numThreads = 1,
            modelType = "zipformer2"
        )
        spotter = KeywordSpotter(
            assetManager = context.assets,
            config = KeywordSpotterConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = model,
                maxActivePaths = 4,
                keywordsFile = "$dir/keywords.txt",
                keywordsScore = 1.5f,
                keywordsThreshold = 0.25f,
                numTrailingBlanks = 2
            )
        )
        stream = spotter.createStream()
    }

    @Synchronized
    fun accept(pcm: ShortArray, count: Int): String? {
        if (closed || count <= 0) return null
        val size = minOf(count, pcm.size)
        val samples = FloatArray(size) { pcm[it] / 32768.0f }
        stream.acceptWaveform(samples, 16000)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            val keyword = spotter.getResult(stream).keyword.trim()
            if (keyword.isNotEmpty()) {
                spotter.reset(stream)
                return keyword
            }
        }
        return null
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try { stream.release() } catch (_: Exception) { }
        try { spotter.release() } catch (_: Exception) { }
    }
}
