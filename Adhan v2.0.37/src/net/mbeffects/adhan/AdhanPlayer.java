package net.mbeffects.adhan;

import javax.microedition.media.*;
import java.io.*;

public class AdhanPlayer {

    private Player _player;

    public void play() {
        try {
            stop();
            InputStream is = getClass().getResourceAsStream("/adhan.mp3");
            if (is == null) return;
            _player = Manager.createPlayer(is, "audio/mpeg");
            _player.realize();
            _player.prefetch();
            _player.start();
        } catch (Throwable t) {
            // never crash the app for audio errors
        }
    }

    public void stop() {
        try {
            if (_player != null) {
                _player.stop();
                _player.close();
                _player = null;
            }
        } catch (Throwable t) {}
    }

    public boolean isPlaying() {
        return _player != null;
    }
}
