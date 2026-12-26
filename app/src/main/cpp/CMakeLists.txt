cmake_minimum_required(VERSION 3.31)
project(ecometronome LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(ecometronome SHARED
    jni.cpp
    audio_engine.cpp
    sequencer.cpp)

# デバッグビルドでもオーディオスレッドの処理が重くならないよう、常に最適化する。
target_compile_options(ecometronome PRIVATE -Wall -Wextra -Werror -O2)
target_link_libraries(ecometronome PRIVATE aaudio log)
