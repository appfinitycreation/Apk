package com.example.ui.screens.liveclass

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.example.data.remote.WebcamFeedDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

private const val VOICE_SAMPLE_RATE = 8000
private const val SAMPLES_PER_CHUNK = 2560 // 320 ms at 8 kHz

/**
 * Streams compressed 8 kHz mono microphone audio chunks and RMS level while mic is unmuted.
 */
@SuppressLint("MissingPermission")
@Composable
fun LiveMicStreamer(
    active: Boolean,
    hasAudioPermission: Boolean,
    onAudioChunk: (chunkBase64: String, audioLevel: Int) -> Unit,
    onMicError: (String) -> Unit
) {
    val currentOnChunk by rememberUpdatedState(onAudioChunk)
    val currentOnError by rememberUpdatedState(onMicError)

    LaunchedEffect(active, hasAudioPermission) {
        if (!active || !hasAudioPermission) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                VOICE_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(SAMPLES_PER_CHUNK * 2)

            var recorder: AudioRecord? = null
            var echoCanceler: AcousticEchoCanceler? = null
            var noiseSuppressor: NoiseSuppressor? = null

            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    VOICE_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    recorder = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        VOICE_SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    )
                }
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    withContext(Dispatchers.Main) {
                        currentOnError("Microphone unavailable on this device.")
                    }
                    return@withContext
                }

                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = runCatching {
                        AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                    }.getOrNull()
                }
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = runCatching {
                        NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                    }.getOrNull()
                }

                recorder.startRecording()
                val pcmBuffer = ShortArray(SAMPLES_PER_CHUNK)
                val muLawBuffer = ByteArray(SAMPLES_PER_CHUNK)

                while (currentCoroutineContext().isActive) {
                    var offset = 0
                    while (offset < SAMPLES_PER_CHUNK && currentCoroutineContext().isActive) {
                        val read = recorder.read(pcmBuffer, offset, SAMPLES_PER_CHUNK - offset)
                        if (read > 0) {
                            offset += read
                        } else {
                            break
                        }
                    }
                    if (offset <= 0 || !currentCoroutineContext().isActive) break

                    var sumSq = 0.0
                    for (i in 0 until offset) {
                        val s = pcmBuffer[i]
                        sumSq += s.toDouble() * s.toDouble()
                        muLawBuffer[i] = linearToMuLaw(s)
                    }
                    val rms = sqrt(sumSq / offset)
                    val level = ((rms / 3200.0) * 100.0).toInt().coerceIn(0, 100)
                    val encoded = Base64.encodeToString(muLawBuffer, 0, offset, Base64.NO_WRAP)

                    withContext(Dispatchers.Main) {
                        currentOnChunk(encoded, level)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    currentOnError(e.localizedMessage ?: "Microphone capture failed.")
                }
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                runCatching { echoCanceler?.release() }
                runCatching { noiseSuppressor?.release() }
            }
        }
    }
}

/**
 * Plays incoming live microphone audio chunks from remote classroom speakers.
 */
@Composable
fun LiveRoomAudioPlayer(
    feeds: List<WebcamFeedDoc>,
    myUid: String?,
    speakerMuted: Boolean
) {
    val tracksByUid = remember { ConcurrentHashMap<String, AudioTrack>() }
    val lastSeqByUid = remember { ConcurrentHashMap<String, Long>() }

    DisposableEffect(Unit) {
        onDispose {
            tracksByUid.values.forEach { track ->
                runCatching { track.stop() }
                runCatching { track.release() }
            }
            tracksByUid.clear()
            lastSeqByUid.clear()
        }
    }

    LaunchedEffect(speakerMuted) {
        if (speakerMuted) {
            withContext(Dispatchers.IO) {
                tracksByUid.values.forEach { track ->
                    runCatching { track.pause() }
                    runCatching { track.flush() }
                }
            }
        }
    }

    LaunchedEffect(feeds, speakerMuted, myUid) {
        val activeRemoteUids = feeds.filter { it.uid != myUid && it.micActive }.map { it.uid }.toSet()
        // Release tracks for speakers who muted or left
        val stale = tracksByUid.keys.filter { it !in activeRemoteUids }
        if (stale.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                stale.forEach { uid ->
                    tracksByUid.remove(uid)?.let { tr ->
                        runCatching { tr.stop() }
                        runCatching { tr.release() }
                    }
                    lastSeqByUid.remove(uid)
                }
            }
        }

        if (speakerMuted) return@LaunchedEffect

        val chunksToPlay = feeds.mapNotNull { feed ->
            if (feed.uid == myUid || !feed.micActive || feed.audioChunkBase64.isBlank()) {
                null
            } else {
                val prevSeq = lastSeqByUid[feed.uid] ?: 0L
                if (feed.audioSeq > prevSeq) {
                    lastSeqByUid[feed.uid] = feed.audioSeq
                    feed.uid to feed.audioChunkBase64
                } else {
                    null
                }
            }
        }

        if (chunksToPlay.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                chunksToPlay.forEach { (speakerUid, b64) ->
                    val encoded = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return@forEach
                    if (encoded.isEmpty()) return@forEach
                    val pcm = ShortArray(encoded.size) { i -> muLawToLinear(encoded[i]) }
                    val track = tracksByUid.getOrPut(speakerUid) {
                        val minOut = AudioTrack.getMinBufferSize(
                            VOICE_SAMPLE_RATE,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT
                        ).coerceAtLeast(SAMPLES_PER_CHUNK * 2)
                        AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setSampleRate(VOICE_SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .build()
                            )
                            .setBufferSizeInBytes(minOut * 2)
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .build()
                            .apply { play() }
                    }
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        runCatching { track.play() }
                    }
                    track.write(pcm, 0, pcm.size)
                }
            }
        }
    }
}

private fun linearToMuLaw(sample: Short): Byte {
    var pcm = sample.toInt()
    val sign = (pcm shr 8) and 0x80
    if (sign != 0) pcm = -pcm
    if (pcm > 32635) pcm = 32635
    pcm += 0x84

    var exponent = 7
    var expMask = 0x4000
    while (exponent > 0 && (pcm and expMask) == 0) {
        exponent--
        expMask = expMask shr 1
    }
    val mantissa = (pcm shr (exponent + 3)) and 0x0F
    return ((sign or (exponent shl 4) or mantissa) xor 0xFF).toByte()
}

private fun muLawToLinear(muLawByte: Byte): Short {
    val u = muLawByte.toInt() xor 0xFF
    val sign = u and 0x80
    val exponent = (u shr 4) and 0x07
    val mantissa = u and 0x0F
    var sample = ((mantissa shl 3) + 0x84) shl exponent
    sample -= 0x84
    return (if (sign != 0) -sample else sample).toShort()
}
