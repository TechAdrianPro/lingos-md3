#!/usr/bin/env bash
# Uruchamiane wewnątrz działającego emulatora (android-emulator-runner).
set +e
./gradlew :app:connectedDebugAndroidTest --stacktrace -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
RC=$?
mkdir -p screens
adb exec-out run-as dev.lingosmd3 sh -c 'cd files/screens 2>/dev/null && tar c .' | tar x -C screens
echo "zrzuty ekranu: $(ls screens | wc -l)"; ls -la screens
adb logcat -d -t 400 *:E > screens/logcat-errors.txt 2>/dev/null
exit $RC
