# Two targets from one base: the JVM lane never needs an emulator.
#
# Why: the `emulator` SDK package and the x86_64 ATD system image are published for
# linux-x86_64 only. Building them into the shared base makes `docker compose run jvm`
# — a Definition-of-Done gate that must pass on any machine — unbuildable on Apple
# Silicon, for the sake of an emulator the JVM lane never starts. 
FROM eclipse-temurin:17-jdk-jammy AS sdk-base

ENV ANDROID_SDK_ROOT=/opt/android-sdk \
    ANDROID_HOME=/opt/android-sdk \
    PATH=$PATH:/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:/opt/android-sdk/emulator \
    GRADLE_USER_HOME=/gradle-cache

RUN apt-get update && apt-get install -y --no-install-recommends \
    curl unzip git ca-certificates libpulse0 libgl1 libnss3 libxcursor1 \
    libxdamage1 libxi6 libxtst6 libasound2 file bash coreutils \
    && rm -rf /var/lib/apt/lists/*

ARG CMDLINE_TOOLS_VERSION=11076708
RUN mkdir -p $ANDROID_SDK_ROOT/cmdline-tools && cd /tmp && \
    curl -fsSLO https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip && \
    unzip -q commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip -d $ANDROID_SDK_ROOT/cmdline-tools && \
    mv $ANDROID_SDK_ROOT/cmdline-tools/cmdline-tools $ANDROID_SDK_ROOT/cmdline-tools/latest && \
    rm -f commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip

RUN yes | sdkmanager --licenses > /dev/null && \
    sdkmanager --install \
    "platform-tools" "platforms;android-35" "build-tools;35.0.0" > /dev/null

WORKDIR /workspace


# The JVM gate: compile, unit tests, Robolectric, lint, detekt, coverage, guard rails.
# Runs on x86_64 and arm64 alike.
FROM sdk-base AS jvm


# The instrumentation lane. x86_64 Linux with /dev/kvm only; docker/preflight.sh explains
# itself and exits 0 anywhere else.
FROM sdk-base AS emulator

RUN sdkmanager --install \
    "emulator" "system-images;android-34;aosp_atd;x86_64" > /dev/null
