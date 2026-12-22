package org.predictiveiq.android

import android.view.Surface
import io.github.adswill.onair.tv.AndroidDecoderCatalog
import io.github.adswill.onair.tv.TvMux
import io.github.adswill.onair.tv.TvNative
import io.github.adswill.onair.tv.TvPlaybackStats
import io.github.adswill.onair.tv.TvPlayer
import io.github.adswill.onair.tv.listedServices
import io.github.adswill.onair.tv.pickAudio
import io.github.adswill.onair.tv.pickService

/**
 * Connects the native ATSC MPEG-TS packet ring to Android MediaCodec/AudioTrack playback.
 * Call only after AtscIqFileReceiver.start() has successfully started the receiver.
 */
class AtscTvPlayback(
    private val onStats: (TvPlaybackStats) -> Unit = {},
) {
    private val catalog = AndroidDecoderCatalog()
    private val player = TvPlayer(catalog, onStats)

    fun startDefaultService(surface: Surface): String {
        check(TvNative.loaded) { "OnAir native TV bridge is not loaded." }
        val mux = TvMux.parse(TvNative.nativeTvServices())
        val services = listedServices(mux)
        if (services.isEmpty()) return "No ATSC television services have been discovered yet."
        val service = pickService(services, null, catalog)
            ?: return "Services were found, but none has a video/audio codec supported by this Android device."
        val audio = pickAudio(service, catalog)
        player.start(TvPlayer.Selection(service, audio), surface)
        return "Selected ${service.title}; starting ${service.video?.codec ?: "video"} and ${audio?.codec ?: "no supported audio track"}."
    }

    fun setSurface(surface: Surface?) = player.setSurface(surface)
    fun stop() = player.stop()
}
