package com.connectr.app.mesh;

import java.util.Set;

/** Radio abstraction so the mesh logic can be tested without Bluetooth. */
public interface Transport {
    interface Callback {
        void onFrame(byte[] data, String peerId);
        void onPeerReady(String peerId);
        void onPeerLost(String peerId);
        void onError(String code, String message);
    }

    void setCallback(Callback cb);
    void start(PowerMode mode);
    void stop();
    void setPowerMode(PowerMode mode);
    /** Sends to every ready peer except those in {@code except}. */
    void broadcast(byte[] data, Set<String> except);
    void send(String peerId, byte[] data);
    int peerCount();
    boolean isRunning();
}
