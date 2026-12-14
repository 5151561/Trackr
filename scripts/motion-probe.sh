#!/bin/bash
# 从前台 Trackr 首页开始。只部署测试 APK，不安装或清空被测应用。
# 可通过 TARGET_PKG 指定被测包名（默认 com.github.u5151561.trackr.debug，正式/benchmarkRelease 为 com.github.u5151561.trackr）。
set -euo pipefail
cd "$(dirname "$0")/.."
line=${1:?Usage: scripts/motion-probe.sh LINE [rounds] [scroll,line,line_expired,panel]}
rounds=${2:-5}
scenarios=${3:-scroll,line,panel}
target_pkg=${TARGET_PKG:-com.github.u5151561.trackr.debug}
[[ $rounds =~ ^([1-9]|[1-4][0-9]|50)$ && $scenarios =~ ^(scroll|line|line_expired|panel)(,(scroll|line|line_expired|panel))*$ ]] || exit 2
if [[ ${SKIP_BUILD:-0} != 1 ]]; then
    ./gradlew -q :baselineprofile:assembleBenchmarkRelease
    adb install -r -t baselineprofile/build/outputs/apk/benchmarkRelease/baselineprofile-benchmarkRelease.apk
fi
log=$(mktemp)
trap 'rm -f "$log"' EXIT
quoted=$(printf '%s' "$line" | sed "s/'/'\\\\''/g")
adb shell "am instrument -w -r -e class com.trackr.baselineprofile.MotionProbe -e targetPkg '$target_pkg' -e motionLine '$quoted' -e rounds $rounds -e scenarios $scenarios com.trackr.baselineprofile/androidx.test.runner.AndroidJUnitRunner" |
    tee "$log" | sed -n 's/^INSTRUMENTATION_STATUS: motion=/motion=/p'
if ! grep -q 'OK (1 test)' "$log" || ! grep -q 'motion=.*frames=' "$log"; then
    cat "$log" >&2
    exit 1
fi
