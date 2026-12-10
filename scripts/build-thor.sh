#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory (platform 37.0).}"
if [[ -n "${JAVA_HOME:-}" ]]; then
    [[ -x "$JAVA_HOME/bin/javac" ]] || { echo 'JAVA_HOME must point to a full JDK, not a JRE.' >&2; exit 1; }
else
    command -v javac >/dev/null || { echo 'A full JDK 17+ is required; set JAVA_HOME.' >&2; exit 1; }
fi

./scripts/prepare-dependencies.sh
./gradlew --init-script scripts/dependency-toolchain.init.gradle \
    :app:assembleThorDebug :app:assembleThorDebugAndroidTest \
    :feature:player:impl:testDebugUnitTest \
    :core:database:testDebugUnitTest \
    :app:testThorDebugUnitTest \
    --tests 'com.tsutsen.platformplayer.activities.*' \
    --tests '*SuccessorDefaultsTest' \
    --tests '*PluginAppIdentityTest' \
    --tests '*SuccessorUpdateTest' \
    --tests '*GithubReleaseUpdateTest' \
    --tests '*SponsorBlockTest' \
    --tests '*CompanionSleepPolicyTest' \
    --tests '*TakeoutCsvTest' \
    --tests '*WatchHistoryCsvTest' \
    --tests '*QueueTransferTest' \
    --tests '*DownloadRetryTest' \
    --tests '*HomeFilterTest' \
    --tests '*StaleDownloadsTest' \
    --tests '*SourceErrorsTest' \
    --tests '*BufferProfileTest' \
    --tests '*DailySettingsBackupTest' \
    --tests '*EverythingSearchTest' \
    --tests '*PluginRollbackRulesTest' \
    --tests '*SettingsExtrasTest' \
    --tests '*HomeFeedCacheTest' \
    --tests '*BatterySaverTest' \
    --tests '*SettingsRepositoryImplTest' \
    --tests 'com.tsutsen.platformplayer.player.*' \
    -PtargetAbis=arm64-v8a,x86_64 --max-workers=4 "$@"
