cmake_minimum_required(VERSION 3.22.1)
project(ymusence_discord LANGUAGES CXX)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(ymusence_discord SHARED discord_bridge.cpp)
target_compile_features(ymusence_discord PRIVATE cxx_std_20)
target_compile_options(ymusence_discord PRIVATE -Wall -Wextra)

find_library(android-log log)

target_link_libraries(
    ymusence_discord
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    ${android-log}
)
