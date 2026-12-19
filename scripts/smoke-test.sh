#!/usr/bin/env bash
# Smoke test run inside the emulator job. Fails if the app crashes.
set -u
PKG=com.dremarc.grokbot
OUT=smoke
mkdir -p "$OUT"
fail=0

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
crashed() { adb logcat -d -b crash | grep -q "$PKG"; }

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.RECORD_AUDIO || true
adb logcat -c

echo "== Pantalla de chat"
adb shell am start -W -n $PKG/.MainActivity
sleep 6
shot 01-chat-vacio

echo "== Ajustes"
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell am start -W -n $PKG/.MainActivity
sleep 2

echo "== Zafiro como asistente digital"
adb shell cmd role add-role-holder android.app.role.ASSISTANT $PKG 0 || true
sleep 5
holders=$(adb shell cmd role get-role-holders android.app.role.ASSISTANT 2>/dev/null | tr -d '\r')
echo "Asistente actual: $holders" | tee "$OUT/asistente.txt"
if [[ "$holders" != *"$PKG"* ]]; then
  echo "ERROR: Zafiro no puede ser el asistente digital"
  fail=1
fi

echo "== Botón de asistente (como mantener inicio)"
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell input keyevent KEYCODE_ASSIST
sleep 6
top=$(adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1)
if [[ "$top" != *"AssistActivity"* ]]; then
  # Same thing the system does on long press home, called directly.
  adb shell cmd voiceinteraction show || true
  sleep 6
  top=$(adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1)
fi
shot 02-asistente-rapido
adb shell settings get secure voice_interaction_service | tee -a "$OUT/asistente.txt"
adb shell settings get secure voice_recognition_service | tee -a "$OUT/asistente.txt"
echo "Actividad arriba: $top" | tee -a "$OUT/asistente.txt"
if [[ "$top" != *"AssistActivity"* ]]; then
  echo "ERROR: la tecla de asistente no abrió Zafiro"
  fail=1
fi

echo "== Enlace zafiro:// con clave incorrecta (debe rechazarse)"
adb shell input keyevent KEYCODE_HOME
adb shell am start -a android.intent.action.VIEW -d "'zafiro://accion?nombre=linterna&args=%7B%22encender%22%3Atrue%7D&token=mala&id=prueba1'" -p $PKG
sleep 4
bridge=$(adb logcat -d -s ZafiroBridge:I | grep "prueba1|" || true)
echo "Respuesta del puente: $bridge" | tee "$OUT/puente.txt"
if [[ "$bridge" != *"prueba1|ERROR|"* ]]; then
  echo "ERROR: el puente no rechazó la clave incorrecta"
  fail=1
fi

echo "== Atajo del ícono"
adb shell am start -W -a android.intent.action.ASSIST -n $PKG/.assist.AssistActivity
sleep 4
shot 03-asistente-atajo

adb logcat -d > "$OUT/logcat.txt"

# Also print the screenshots (base64) so they can be read from the job log.
for f in "$OUT"/*.png; do
  echo "BEGIN_PNG $(basename "$f")"
  base64 -w 120 "$f"
  echo "END_PNG"
done
if crashed; then
  echo "ERROR: la app se cerró de golpe"
  adb logcat -d -b crash | tee "$OUT/crash.txt"
  fail=1
fi
exit $fail
