package net.mbeffects.adhan;

import javax.microedition.media.*;
import java.io.*;

/**
 * Plays /peep.mp3 repeatedly for a fixed total duration (2 minutes), then
 * stops itself automatically. Used for the pre-Fajr wake-up alarm.
 *
 * Rather than relying on Player.setLoopCount()/setMediaTime() - which are
 * not reliably supported for InputStream-backed MP3 players on this
 * platform - each repetition simply opens a fresh Player instance from the
 * resource. peep.mp3 is expected to be a short clip, so re-opening it is
 * cheap and works consistently across BlackBerry OS media implementations.
 */
public class PreFajrAlarmPlayer implements PlayerListener {

    private static final long DURATION_MS = 2 * 60 * 1000L; // 2 minutes

    private Player  _player;
    private long    _startedAt;
    private boolean _stopped;

    public synchronized void play() {
        stop();
        _stopped   = false;
        _startedAt = System.currentTimeMillis();
        playOnce();
    }

    private synchronized void playOnce() {
        if (_stopped) return;
        try {
            InputStream is = getClass().getResourceAsStream("/peep.mp3");
            if (is == null) { _stopped = true; return; }

            _player = Manager.createPlayer(is, "audio/mpeg");
            _player.realize();
            _player.prefetch();
            _player.addPlayerListener(this);
            _player.start();
        } catch (Throwable t) {
            // never crash the app for audio errors
            _stopped = true;
            closeCurrent();   // don't leave a half-started player "playing"
        }
    }

    // Called back (typically on an internal media thread) when a clip
    // finishes. Re-fire it from scratch until the alarm duration is up.
    public void playerUpdate(Player p, String event, Object eventData) {
        if (!PlayerListener.END_OF_MEDIA.equals(event)) return;
        synchronized (this) {
            if (_stopped || p != _player) return;
            closeCurrent();
            if (System.currentTimeMillis() - _startedAt < DURATION_MS) {
                playOnce();
            } else {
                _stopped = true;
            }
        }
    }

    private void closeCurrent() {
        try {
            if (_player != null) {
                _player.removePlayerListener(this);
                _player.close();
                _player = null;
            }
        } catch (Throwable t) {}
    }

    public synchronized void stop() {
        _stopped = true;
        try {
            if (_player != null) {
                _player.removePlayerListener(this);
                _player.stop();
                _player.close();
                _player = null;
            }
        } catch (Throwable t) {}
    }

    public synchronized boolean isPlaying() {
        return _player != null;
    }
}
