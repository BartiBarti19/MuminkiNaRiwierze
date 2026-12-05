package com.connectr.app.ble;

import java.util.UUID;

public final class BleConstants {
    private BleConstants() {}
    public static final UUID SERVICE_UUID = UUID.fromString("6e7c0001-0b1e-4c3a-9f4d-3c0e5a7d0001");
    public static final UUID FRAME_CHAR_UUID = UUID.fromString("6e7c0002-0b1e-4c3a-9f4d-3c0e5a7d0001");
    public static final UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
}
