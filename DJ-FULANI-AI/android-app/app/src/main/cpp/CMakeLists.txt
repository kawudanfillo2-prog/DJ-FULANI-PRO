cmake_minimum_required(VERSION 3.22.1)
project(dj_fulani_audio LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(dj_fulani_audio SHARED audio_engine.cpp)
target_compile_features(dj_fulani_audio PRIVATE cxx_std_20)
target_compile_options(dj_fulani_audio PRIVATE -Wall -Wextra -Werror)
target_link_libraries(dj_fulani_audio PRIVATE oboe::oboe android log)
