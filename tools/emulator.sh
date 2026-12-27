#!/bin/bash
# Прогон на эмуляторе: ставит Muse и плеер-заглушку, запускает MuseTest, складывает снимки и журналы в out/.
set -x
mkdir -p out; P=app.muse.speaker
adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install -r -g fakeplayer/build/outputs/apk/debug/fakeplayer-debug.apk
adb shell cmd notification allow_listener $P/app.muse.music.MediaAccess
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
# Две песни: тон с названием
for n in "1 440 Первая мелодия" "2 660 Вторая мелодия"; do set -- $n
  ffmpeg -v error -y -f lavfi -i "sine=frequency=$2:duration=45" -metadata title="$3 $4" -metadata artist="Проверка" /tmp/song$1.mp3
  adb push /tmp/song$1.mp3 /sdcard/Music/song$1.mp3
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/song$1.mp3 >/dev/null
done
adb shell content call --method scan_volume --uri content://media --arg external_primary || true
sleep 20
# Лаунчер эмулятора любит зависнуть и закрыть экран своим окном
adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null || true
adb shell input keyevent KEYCODE_BACK; sleep 5
adb logcat -c
timeout 700 adb shell am instrument -w -r $P.test/androidx.test.runner.AndroidJUnitRunner > out/instrument.log 2>&1
adb logcat -d > out/logcat.txt
grep -E "FATAL|AndroidRuntime|Muse|Vosk|Background activity" out/logcat.txt | grep -v "START com" | cut -c1-260 | tail -150 > out/app.log
adb pull /sdcard/Android/data/$P/files/shots out/ || true
adb pull /sdcard/Android/data/$P/files/voice.txt out/ || true

# Тот самый APK после сжатия кода: запуск, распаковка модели, нет падений
adb uninstall $P
adb install -r -g app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n $P/app.muse.MainActivity
sleep 45
adb exec-out screencap -p > out/release.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml out/release.xml
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Модель не|JNA|UnsatisfiedLink" | cut -c1-260 > out/release.log
tail -60 out/instrument.log; cat out/voice.txt out/release.log
grep -q "^OK (" out/instrument.log && grep -q "Включи колонку" out/release.xml && ! grep -q "FATAL EXCEPTION" out/release.log
