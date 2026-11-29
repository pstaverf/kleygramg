FROM gradle:8.13-jdk17

ENV ANDROID_CMDLINE_TOOLS_VERSION=15859902
ENV ANDROID_SDK_URL=https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS_VERSION}_latest.zip

ENV ANDROID_HOME=/usr/local/android-sdk-linux

ENV ANDROID_API_LEVEL=android-36
ENV ANDROID_VERSION=36
ENV ANDROID_BUILD_TOOLS_VERSION=36.0.0

ENV ANDROID_NDK_VERSION=27.2.12479018
ENV ANDROID_NDK_HOME=${ANDROID_HOME}/ndk/${ANDROID_NDK_VERSION}

ENV PATH=${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools
ENV PATH=${PATH}:${ANDROID_NDK_HOME}
ENV PATH=${PATH}:${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin

# TMessagesProj/jni/CMakeLists.txt runs enable_language(ASM_NASM) for the x86/x86_64 ABIs
# (libyuv and friends ship .asm sources), so nasm must be on PATH.
RUN apt-get update && \
    apt-get install -y --no-install-recommends nasm && \
    rm -rf /var/lib/apt/lists/*

RUN mkdir -p "${ANDROID_HOME}/cmdline-tools" /home/gradle/.android && \\
    cd /tmp && \
    curl -fL "${ANDROID_SDK_URL}" -o commandlinetools.zip && \
    unzip commandlinetools.zip && \
    mv cmdline-tools "${ANDROID_HOME}/cmdline-tools/latest" && \
    rm commandlinetools.zip

RUN yes | sdkmanager --sdk_root="${ANDROID_HOME}" --licenses
RUN sdkmanager \
    --sdk_root="${ANDROID_HOME}" \
    "build-tools;36.0.0" \
    "build-tools;${ANDROID_BUILD_TOOLS_VERSION}" \
    "build-tools;35.0.0" \
    "platforms;android-${ANDROID_VERSION}" \
    "platform-tools" \
    "ndk;${ANDROID_NDK_VERSION}" \
    "cmake;3.22.1"

# The build runs as an arbitrary host uid (--user $(id -u):$(id -g)), so the Android Gradle
# plugin cannot write into the root-owned SDK. Submodule modules (e.g. media3) pin their own
# build-tools version and AGP tries to download the missing one at build time; make the SDK
# writable for any user so that download works.
RUN chmod -R a+rwX "${ANDROID_HOME}"

# The build runs in /tmp/build, not /home/gradle: the container is usually started with
# --user $(id -u):$(id -g), and /home/gradle belongs to the image's gradle user, so extracting
# the sources there fails with "Cannot utime / change mode: Operation not permitted".
CMD export BUILD_DIR=/tmp/build && \
    rm -rf "$BUILD_DIR" && \
    mkdir -p "$BUILD_DIR" && \
    mkdir -p /home/source/TMessagesProj/build/outputs/apk/standalone \
             /home/source/TMessagesProj/build/outputs/apk/huawei && \
    mkdir -p /home/source/TMessagesProj/build/outputs/native-debug-symbols && \
    mkdir -p /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_App \
             /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_AppHuawei \
             /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_AppStandalone && \
    tar -C /home/source \
        --exclude=./.git --exclude=.cxx --exclude=build --exclude=.gradle --exclude=./local.properties \
        -cf - . | tar -C "$BUILD_DIR" -xf - && \
    cd "$BUILD_DIR" && \
    gradle --parallel \
        :TMessagesProj_App:bundleBundleAfatRelease \
        :TMessagesProj_AppStandalone:assembleAfatStandalone \
        :TMessagesProj_AppHuawei:assembleAfatRelease --stacktrace && \
    cp -R "$BUILD_DIR"/TMessagesProj_AppHuawei/build/outputs/apk/. /home/source/TMessagesProj/build/outputs/apk/huawei && \
    cp -R "$BUILD_DIR"/TMessagesProj_AppStandalone/build/outputs/apk/. /home/source/TMessagesProj/build/outputs/apk/standalone && \
    cp -R "$BUILD_DIR"/TMessagesProj_App/build/outputs/bundle/. /home/source/TMessagesProj/build/outputs/bundle && \
    cp -R "$BUILD_DIR"/TMessagesProj_App/build/outputs/mapping/. /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_App && \
    cp -R "$BUILD_DIR"/TMessagesProj_AppHuawei/build/outputs/mapping/. /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_AppHuawei && \
    cp -R "$BUILD_DIR"/TMessagesProj_AppStandalone/build/outputs/mapping/. /home/source/TMessagesProj/build/outputs/mapping/TMessagesProj_AppStandalone
