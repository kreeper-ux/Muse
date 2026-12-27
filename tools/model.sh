#!/bin/bash
# Русская офлайн-модель Vosk (Apache 2.0) для сборки: tools/model.sh. Кладёт её в assets.
set -e
A=app/src/main/assets/model-ru
[ -f $A/conf/model.conf ] && exit 0
T=$(mktemp -d)
curl -fsSL --retry 5 -o $T/m.zip https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip
unzip -q $T/m.zip -d $T
mkdir -p app/src/main/assets && rm -rf $A && mv $T/vosk-model-small-ru-0.22 $A
