#!/usr/bin/env bash
# 仅对可信规则使用。执行即同意规则声明的域名及定位访问，并切换 Debug 数据源。
set -euo pipefail

usage() {
    echo '用法: scripts/import-rule.sh [-s SERIAL] <local-rules 下的文件名或 JSON 路径>'
    echo '仅限已安装的 Trackr Debug。执行即确认该规则的域名和定位访问。'
}
if [[ ${1:-} == -h || ${1:-} == --help ]]; then usage; exit 0; fi
if [[ ${1:-} == -s && $# -ge 2 ]]; then export ANDROID_SERIAL="$2"; shift 2; fi
if [[ $# != 1 || -z $1 ]]; then usage >&2; exit 2; fi
root=$(cd "$(dirname "$0")/.." && pwd)
file=$1
if [[ ! -f $file && $file != */* ]]; then file="$root/local-rules/${file%.json}.json"; fi
if [[ ! -f $file || ! -s $file ]]; then echo "找不到规则或文件为空: $file" >&2; exit 2; fi
if (( $(wc -c < "$file") > 262144 )); then echo '规则超过 256 KB' >&2; exit 2; fi

pkg=com.github.u5151561.trackr.debug
id=$(uuidgen | tr -d '-' | tr 'A-F' 'a-f')
remote=cache/import-$id.json
adb get-state >/dev/null
# adb shell -T 保留原始字节，避免大 JSON 放进 Intent 或公共存储。
adb shell -T "run-as $pkg sh -c 'mkdir -p cache && cat > $remote'" < "$file"
trap 'adb shell "run-as $pkg rm -f $remote" >/dev/null 2>&1 || true' EXIT
result=$(adb shell am broadcast --user current --include-stopped-packages \
    -n "$pkg/com.trackr.DebugRuleReceiver" --es id "$id")
printf '%s\n' "$result"
if ! grep -q 'Broadcast completed: result=1,' <<< "$result"; then
    echo '未确认导入成功。请检查上方错误及设备是否已安装最新 Debug 包。' >&2
    exit 1
fi
