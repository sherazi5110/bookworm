# The reader for comics in RAR files: dmc_unrar (GPL 2 or later) and its bridge.
cmake_minimum_required(VERSION 3.18)
project(bookworm-rar LANGUAGES C)
add_library(bookworm-rar SHARED unrar_jni.c)
target_compile_options(bookworm-rar PRIVATE -O2 -fvisibility=hidden -fstack-protector-strong)
target_link_options(bookworm-rar PRIVATE -Wl,-z,max-page-size=16384)
