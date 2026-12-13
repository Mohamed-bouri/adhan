package net.mbeffects.adhan;

import javax.microedition.media.*;
import java.io.*;

public class AdhanPlayer implements PlayerListener {

    private Player _player;

    public synchronized void play() {
        stop();
        try {
            InputStream is = getClass().getResourceAsStream("/adhan.mp3");
            if (is == null) return;
            _player = Manager.createPlayer(is, "audio/mpeg");
            _player.addPlayerListener(this);
            _player.realize();
            _player.prefetch();
            _player.start();
        } catch (Throwable t) {
            // never crash the app for audio errors - but also don't leave a
            // half-initialised player behind (it would report isPlaying()).
            closeCurrent();
        }
    }

    // Called back on a media thread. When the adhan finishes (or fails) the
    // player is released, so isPlaying() turns false and the alert popup
    // owned by TimerService knows it can go away.
    public void playerUpdate(Player p, String event, Object eventData) {
        if (!PlayerListener.END_OF_MEDIA.equals(event)
         && !PlayerListener.ERROR.equals(event)) return;
        synchronized (this) {
            if (p != _player) return;
            closeCurrent();
        }
    }

    private void closeCurrent() {
        try {
            if (_player != null) {
                _player.removePlayerListener(this);
                _player.close();
            }
        } catch (Throwable t) {
        } finally {
            _player = null;
        }
    }

    public synchronized void stop() {
        try {
            if (_player != null) {
                _player.removePlayerListener(this);
                _player.stop();
                _player.close();
            }
        } catch (Throwable t) {
        } finally {
            _player = null;
        }
    }

    public synchronized boolean isPlaying() {
        return _player != null;
    }
}
