package com.thedonmoose.farra;

interface IFarraService {
    // Reserved transaction code required by Shizuku's UserService lifecycle.
    void destroy() = 16777114;
    void exit() = 1;
    int getUid() = 2;
    int getPid() = 3;
}
