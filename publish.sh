#!/bin/bash
# 一键发布：源码仓库 + Release + 官方仓库投稿
# 用法：GITHUB_TOKEN=ghp_xxx ./publish.sh [--skip-submission]
set -uo pipefail

BASE=$(cd "$(dirname "$0")" && pwd)
REPO_DIR=$BASE/cbrepo
SRC_REPO="lsposed-compact-banner"
PKG="io.github.freesol916.compactbanner"
TAG="1-1.0"
VER="1.0"
APK="$REPO_DIR/dist/compactbanner-$VER.apk"
OFFICIAL="Xposed-Modules-Repo/$PKG"
: "${GITHUB_TOKEN:?需要 GITHUB_TOKEN（classic，勾 repo 权限）}"

H=(-H "Authorization: Bearer $GITHUB_TOKEN" -H "Accept: application/vnd.github+json")
api() { curl -sS --max-time 60 "${H[@]}" "$@"; }
say() { echo -e "\n==== $*"; }

if [ ! -f "$APK" ]; then echo "缺少 APK: $APK（先跑 ./build.sh）" >&2; exit 1; fi

OWNER=$(api https://api.github.com/user | python3 -c "import json,sys;d=json.load(sys.stdin);print(d.get('login',''))")
[ -n "$OWNER" ] || { echo "token 无效" >&2; exit 1; }
say "账号：$OWNER"

# ---------- 1. 源码仓库 ----------
say "1) 创建/检查源码仓库 $OWNER/$SRC_REPO"
CODE=$(api -X POST https://api.github.com/user/repos \
  -d "{\"name\":\"$SRC_REPO\",\"description\":\"ColorOS 17 全局简洁横幅 LSPosed 模块 · Global compact heads-up banner for ColorOS 17 (LSPosed)\",\"homepage\":\"\",\"private\":false,\"has_issues\":true,\"has_wiki\":false}" \
  -o /tmp/mkrepo.json -w '%{http_code}')
if [ "$CODE" = "201" ]; then echo "已创建"; else
  echo "创建返回 $CODE：$(python3 -c "import json;print(json.load(open('/tmp/mkrepo.json')).get('message',''))" 2>/dev/null)"
fi

api -X PUT "https://api.github.com/repos/$OWNER/$SRC_REPO/topics" \
  -d '{"names":["lsposed","xposed","xposed-module","coloros","oplus","heads-up","notification","android"]}' \
  -o /dev/null -w 'topics %{http_code}\n'

say "1b) 推送源码"
cd "$REPO_DIR"
git remote remove origin >/dev/null 2>&1
git remote add origin "git@github.com:$OWNER/$SRC_REPO.git"
git -c user.name="$OWNER" -c user.email="${GIT_EMAIL:-$OWNER@users.noreply.github.com}" \
    push -u origin main 2>&1 | tail -3 || git push -u origin master 2>&1 | tail -3

# ---------- 2. 源码仓库 Release ----------
say "2) Release $SRC_REPO $TAG"
BODY=$(cat <<'TXT'
首个版本。

- 强制 SystemUI 走 ColorOS 的简洁横幅通道（`FullScreenBannerHelper#isSimpleBannerEnable`），任何界面都生效
- 保留保护：无 title/text 的通知、带 fullScreenIntent 的通知（来电/闹钟）维持系统原逻辑
- 附自测入口 `TestActivity`

适用 ColorOS 17 / Android 17，LSPosed（LibXposed API 102），作用域仅 `com.android.systemui`。
TXT
)
BODY="$BODY" TAG="$TAG" VER="$VER" python3 - <<'PY2'
import json, os
json.dump({"tag_name": os.environ["TAG"], "name": os.environ["VER"], "body": os.environ["BODY"]},
          open("/tmp/cb_release.json", "w"))
PY2
REL_ID=$(api -X POST "https://api.github.com/repos/$OWNER/$SRC_REPO/releases" -d @/tmp/cb_release.json \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print(d.get('id',''))")
[ -n "$REL_ID" ] && echo "release id=$REL_ID" || echo "release 创建失败"
if [ -n "$REL_ID" ]; then
  api -X POST -H "Content-Type: application/vnd.android.package-archive" \
    --data-binary "@$APK" \
    "https://uploads.github.com/repos/$OWNER/$SRC_REPO/releases/$REL_ID/assets?name=compactbanner-$VER.apk" \
    | python3 -c "import json,sys;d=json.load(sys.stdin);print('asset ->', d.get('browser_download_url') or d.get('message'))"
fi

# ---------- 3. 官方仓库投稿 ----------
if [ "${1:-}" = "--skip-submission" ]; then echo "跳过官方投稿"; exit 0; fi
say "3) 官方仓库投稿 issue"
if git ls-remote "git@github.com:$OFFICIAL.git" HEAD >/dev/null 2>&1; then
  echo "官方仓库已存在，跳过投稿"
else
  python3 - > /tmp/cb_issue.json <<'PY'

import json
body = """Package name: `io.github.freesol916.compactbanner`
Module name: 全局简洁横幅 (Global Compact Banner)
Source: https://github.com/Freesol916/lsposed-compact-banner

Makes ColorOS 17's compact heads-up banner available on every screen instead of only in fullscreen.
Hooks `FullScreenBannerHelper#isSimpleBannerEnable` in SystemUI (libxposed API 102, scope: com.android.systemui).
"""
print(json.dumps({"title": "[submission] io.github.freesol916.compactbanner", "body": body}))
PY
  api -X POST "https://api.github.com/repos/Xposed-Modules-Repo/submission/issues" -d @/tmp/cb_issue.json \
    | python3 -c "import json,sys;d=json.load(sys.stdin);print('issue ->', d.get('html_url') or d.get('message'))"
fi

say "4) 等机器人建仓库并邀请（最多 5 分钟）"
for i in $(seq 1 30); do
  if git ls-remote "git@github.com:$OFFICIAL.git" HEAD >/dev/null 2>&1; then echo "仓库已就绪"; break; fi
  INV=$(api https://api.github.com/user/repository_invitations | python3 -c "
import json,sys
d=json.load(sys.stdin)
for r in d if isinstance(d,list) else []:
    if r.get('repository',{}).get('full_name','')=='$OFFICIAL':
        print(r['id']); break
")
  if [ -n "$INV" ]; then
    api -X PATCH "https://api.github.com/user/repository_invitations/$INV" -o /dev/null -w 'accept invite %{http_code}\n'
  fi
  sleep 10
done

say "5) 推官方仓库内容（SUMMARY/README/APK，不含源码）"
if git ls-remote "git@github.com:$OFFICIAL.git" HEAD >/dev/null 2>&1; then
  TMP=$(mktemp -d)
  cd "$TMP"
  git init -q && git remote add origin "git@github.com:$OFFICIAL.git"
  cp "$REPO_DIR/SUMMARY" .
  cp "$REPO_DIR/README.md" "$REPO_DIR/README.en.md" .
  mkdir -p dist && cp "$APK" dist/
  git add -A
  git -c user.name="$OWNER" -c user.email="${GIT_EMAIL:-$OWNER@users.noreply.github.com}" \
      commit -q -m "release: $VER"
  git push -u origin HEAD:master 2>&1 | tail -2 || git push -u origin HEAD:main 2>&1 | tail -2
  echo "已推送：$TMP"
else
  echo "官方仓库还没建好，稍后再跑本脚本的 5) 段即可"
fi
