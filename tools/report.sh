#!/bin/bash
# Кладёт папку out/ в отдельную ветку: tools/report.sh <ветка> <токен>
[ -d out ] || exit 0
cd out
[ -f logcat.txt ] && gzip -f logcat.txt
git init -q && git checkout -q -b $1 && git add -A
git -c user.name=ci -c user.email=ci@users.noreply.github.com commit -qm "Отчёт $GITHUB_SHA"
git push -qf "https://x-access-token:$2@github.com/$GITHUB_REPOSITORY" $1
