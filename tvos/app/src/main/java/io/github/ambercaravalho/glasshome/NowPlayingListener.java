package io.github.ambercaravalho.glasshome;

import android.service.notification.NotificationListenerService;

/**
 * The notification listener Android asks for before it shows another app's media sessions to {@link NowPlaying}.
 * It does nothing itself: it never reads, keeps or dismisses a notification. Turned on by build-and-install.sh, or
 * by the owner from Now Playing Access.
 */
public final class NowPlayingListener extends NotificationListenerService {
}
