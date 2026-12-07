#!/usr/bin/env bash
# 把本仓库发布到 GitHub（一次性脚本，可重复执行）。
#
# 用法：
#   GH_TOKEN=ghp_xxx bash tools/publish_github.sh [owner] [repo]
#
# 需要的权限：classic PAT 勾选 repo（或 fine-grained：Administration + Contents = Read/Write）
# 行为：
#   1. 用当前登录身份建仓库（已存在则跳过）
#   2. 把 master 与 feature/makmaker78-v2 推上去
#   3. 默认分支设为 feature/makmaker78-v2（master 保持与上游一致，供对比）
#   4. 写仓库描述与 topics
#
# 注意：绝不推送到 origin（origin 指向上游 yuetyam/jyutping-android）。

set -euo pipefail

OWNER="${1:-makmaker78}"
REPO="${2:-jyutping-android-mak}"
BRANCH="feature/makmaker78-v2"
: "${GH_TOKEN:?请先设置 GH_TOKEN 环境变量}"

API="https://api.github.com"
AUTH=(-H "Authorization: Bearer ${GH_TOKEN}" -H "Accept: application/vnd.github+json")

echo "== 1/4 校验令牌"
LOGIN=$(curl -sS "${AUTH[@]}" "$API/user" | python -c "import sys,json;d=json.load(sys.stdin);print(d.get('login') or 'ERR:'+str(d.get('message')))")
echo "   登录身份: ${LOGIN}"
case "$LOGIN" in ERR:*) echo "   令牌无效，退出"; exit 1;; esac

echo "== 2/4 创建仓库 ${OWNER}/${REPO}"
CODE=$(curl -sS -o /tmp/repo_create.json -w '%{http_code}' -X POST "${AUTH[@]}" \
  -d "{\"name\":\"${REPO}\",\"description\":\"Unofficial fork of yuetyam/jyutping-android (CC0): enlarged Cantonese lexicon, reworked backspace gestures and undo, tone shortcuts, AA key on nine-key, categorized settings. Not affiliated with the upstream author.\",\"private\":false,\"has_issues\":true}" \
  "$API/user/repos")
if [ "$CODE" = "201" ]; then echo "   已创建"
elif [ "$CODE" = "422" ]; then echo "   已存在，继续"
else echo "   创建失败 HTTP $CODE"; cat /tmp/repo_create.json; exit 1; fi

echo "== 3/4 推送分支"
cd "$(dirname "$0")/.."
PUSH_URL="https://x-access-token:${GH_TOKEN}@github.com/${OWNER}/${REPO}.git"
git push "$PUSH_URL" master:master
git push "$PUSH_URL" "${BRANCH}:${BRANCH}"

echo "== 4/4 设置默认分支、描述与 topics"
curl -sS -o /dev/null -X PATCH "${AUTH[@]}" \
  -d "{\"default_branch\":\"${BRANCH}\",\"description\":\"Unofficial fork of yuetyam/jyutping-android (CC0): enlarged Cantonese lexicon, reworked backspace gestures and undo, tone shortcuts, AA key on nine-key, categorized settings. Not affiliated with the upstream author.\"}" \
  "$API/repos/${OWNER}/${REPO}"
curl -sS -o /dev/null -X PUT "${AUTH[@]}" \
  -d '{"names":["android","cantonese","jyutping","input-method","ime","keyboard","compose","unofficial-fork"]}' \
  "$API/repos/${OWNER}/${REPO}/topics"

echo "完成: https://github.com/${OWNER}/${REPO}"
