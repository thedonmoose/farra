cmake_minimum_required(VERSION 3.22.1)

project(farra_uinput C)

add_library(farra_uinput SHARED
    uinput_jni.c
)
