package com.thedonmoose.farra;

import com.thedonmoose.farra.ICapsLockListener;

interface IFarraService {
    // Reserved transaction code required by Shizuku's UserService lifecycle.
    void destroy() = 16777114;
    void exit() = 1;
    int getUid() = 2;
    int getPid() = 3;

    String ensureUhidDevices() = 4;
    void destroyUhidDevices() = 5;
    boolean isUhidReady() = 6;

    void move(int dx, int dy) = 7;
    void button(int buttonMask, boolean down) = 8;
    void scroll(int vertical, int horizontal) = 9;
    void key(int usageCode, boolean down) = 10;
    void releaseAll() = 11;

    void setCapsLockListener(ICapsLockListener listener) = 12;
}
