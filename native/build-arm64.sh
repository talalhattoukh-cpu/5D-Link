#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "$0")/.." && pwd)"
vendor="$project/native/vendor"
build_dir="$project/native/build-arm64"
prefix="$build_dir/prefix"
ndk="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK r27c}"
toolbin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
jobs="${JOBS:-4}"
abi="aarch64-linux-android"
api=26
native_libs="$project/app/src/main/jniLibs/arm64-v8a"

export CC="$toolbin/$abi$api-clang"
export AR="$toolbin/llvm-ar"
export RANLIB="$toolbin/llvm-ranlib"
export STRIP="$toolbin/llvm-strip"
export NM="$toolbin/llvm-nm"
export CFLAGS="-O2 -fPIC"
export LDFLAGS="-Wl,-z,max-page-size=16384"

(cd "$vendor" && sha256sum -c SHA256SUMS)
mkdir -p "$build_dir" "$prefix" "$native_libs"
cd "$build_dir"

if [[ ! -d src ]]; then
    mkdir src
    tar -xf "$vendor/libtool-2.4.7.tar.xz" -C src
    tar -xf "$vendor/libusb-1.0.28.tar.bz2" -C src
    tar -xf "$vendor/libgphoto2-2.5.31.tar.xz" -C src
    (cd src/libgphoto2-2.5.31 && patch -p1 < "$project/native/android-usb.patch")
fi

mkdir -p libtool libusb gphoto
(
    cd libtool
    ../src/libtool-2.4.7/configure --host="$abi" --prefix="$prefix" \
        --disable-shared --enable-ltdl-install
    make -j"$jobs"
    make install
)
(
    cd libusb
    ../src/libusb-1.0.28/configure --host="$abi" --prefix="$prefix" \
        --disable-udev --disable-shared
    make -j"$jobs"
    make install
)
(
    cd gphoto
    export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig"
    export LTDLINCL="-I$prefix/include"
    export LIBLTDL="$prefix/lib/libltdl.a -ldl"
    export LIBUSB1_CFLAGS="-I$prefix/include/libusb-1.0"
    export LIBUSB1_LIBS="$prefix/lib/libusb-1.0.a"

    ../src/libgphoto2-2.5.31/configure --host="$abi" --prefix="$prefix" \
        --with-camlibs=canon,ptp2 --disable-nls --disable-static \
        --without-libexif --without-jpeg --without-libxml-2.0 \
        LDFLAGS="$LDFLAGS -Wl,--undefined-version"
    make -C libgphoto2_port/libgphoto2_port -j"$jobs"
    make -C libgphoto2_port usb1.la -j"$jobs"
    make -C libgphoto2 -j"$jobs"
    make -C camlibs canon.la ptp2.la -j"$jobs"

    cp libgphoto2/.libs/libgphoto2.so "$native_libs/"
    cp libgphoto2_port/libgphoto2_port/.libs/libgphoto2_port.so "$native_libs/"
    cp libgphoto2_port/.libs/usb1.so "$native_libs/libgphoto2_usb.so"
    cp camlibs/.libs/canon.so "$native_libs/libgphoto2_canon.so"
    cp camlibs/.libs/ptp2.so "$native_libs/libgphoto2_ptp2.so"
)
upstream="$build_dir/src/libgphoto2-2.5.31"
"$CC" -Wall -Wextra -Werror $CFLAGS -shared \
    "$project/app/src/main/jni/camera_bridge.c" \
    -I"$upstream" -I"$upstream/libgphoto2_port" \
    -L"$native_libs" -lgphoto2 -lgphoto2_port $LDFLAGS \
    -o "$native_libs/libfivedlink.so"
"$STRIP" --strip-unneeded "$native_libs"/*.so
