package com.sabbeh.app.audio

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.sabbeh.app.MainActivity
import com.sabbeh.app.R
import com.sabbeh.domain.auto.AutoLibrary
import com.sabbeh.domain.auto.AutoNode
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground media service that keeps playback and the media notification alive
 * while the app is in the background, and exposes the book/zekr catalog to
 * Android Auto through a [MediaLibrarySession].
 *
 * Only zekrs with an attached recording are playable; there is no synthesis, so
 * browsing shows unrecorded azkar but the car cannot start them.
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject
    lateinit var bookRepository: BookRepository

    @Inject
    lateinit var zekrRepository: ZekrRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
        }
        mediaLibrarySession = null
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            LibraryResult.ofItem(rootItem(), params)
        )

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = load {
            val nodes = library().children(parentId)
                .drop(page * pageSize)
                .take(pageSize)
            LibraryResult.ofItemList(nodes.map(::toMediaItem), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaItemId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = load {
            val node = library().node(mediaItemId)
                ?: return@load LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            LibraryResult.ofItem(toMediaItem(node), null)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = load {
            val nodes = library().search(query)
                .drop(page * pageSize)
                .take(pageSize)
            LibraryResult.ofItemList(nodes.map(::toMediaItem), params)
        }

        override fun onAddMediaItems(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val future = SettableFuture.create<MutableList<MediaItem>>()
            serviceScope.launch {
                val tree = library()
                val resolved = mediaItems.mapNotNull { item ->
                    tree.node(item.mediaId)
                        ?.takeIf { it.isPlayable && it.audioUri != null }
                        ?.let { node ->
                            item.buildUpon()
                                .setUri(node.audioUri)
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(node.title)
                                        .setIsBrowsable(false)
                                        .setIsPlayable(true)
                                        .build()
                                )
                                .build()
                        }
                }
                future.set(resolved.toMutableList())
            }
            return future
        }
    }

    private fun rootItem(): MediaItem = MediaItem.Builder()
        .setMediaId(AutoLibrary.ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(getString(R.string.auto_library_title))
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    private fun toMediaItem(node: AutoNode): MediaItem = MediaItem.Builder()
        .setMediaId(node.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(node.title)
                .setSubtitle(node.subtitle)
                .setIsBrowsable(node.isBrowsable)
                .setIsPlayable(node.isPlayable)
                .setMediaType(
                    if (node.isBrowsable) {
                        MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                    } else {
                        MediaMetadata.MEDIA_TYPE_MUSIC
                    }
                )
                .build()
        )
        .build()

    private suspend fun library(): AutoLibrary = AutoLibrary(
        books = bookRepository.observeBooks().first(),
        zekrs = zekrRepository.getAllZekrs()
    )

    private fun <T> load(
        block: suspend () -> LibraryResult<T>
    ): ListenableFuture<LibraryResult<T>> {
        val future = SettableFuture.create<LibraryResult<T>>()
        serviceScope.launch {
            val result: LibraryResult<T> = runCatching { block() }
                .getOrElse { errorResult(SessionError.ERROR_UNKNOWN) }
            future.set(result)
        }
        return future
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> errorResult(code: Int): LibraryResult<T> =
        LibraryResult.ofError<Any>(code) as LibraryResult<T>
}
