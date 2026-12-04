# Trackr 本地 JSON 规则规范（Schema v1）

除「标准协议模式（v1）」（需自行部署服务端，见 [provider-api.md](provider-api.md)）外，Trackr 还支持「**本地 JSON 规则模式**」：直接在「我的 → 数据源 → 本地规则」中导入 `.json` 文件或粘贴 JSON，无需自建中转服务器即可对接你自己的公开/授权 HTTPS 接口。

解释器以纯 Kotlin 实现于 `:core:network` 的 `commonMain` 中，Android 与 iOS 共用同一套规则引擎，**不执行任何脚本或动态代码**。

---

## 1. 安全与隐私护栏

导入或运行时，客户端会强制执行以下护栏：

| 护栏 | 说明 |
| :--- | :--- |
| 仅限 HTTPS | `baseUrl` 及所有端点 URL 必须为 `https://`，不放行明文 HTTP |
| 静态域名白名单 | 展开 `{{baseUrl}}` 后，URL 的 scheme 与 host 必须是静态字面常量，禁止 `https://{{var}}.example.com` 或 `user@host` 语法 |
| 禁止私网 / 本机 | 导入时拒绝 `localhost`、`*.local`、回环 / 私网 / 链路本地 / 组播等 IP 字面量（IPv6 各种等价写法与 IPv4 映射地址统一解析后判断），以及 `2130706433`、`127.1`、`0x7f.0.0.1` 这类像 IP 的主机名；运行时再按**解析出的地址**拦截：Android 在规则专用客户端的 DNS 层拒绝解析到这些地址的域名，iOS 在发请求前预先解析一次再判断（系统建连时会再解析一次，TTL 极短的 DNS 重绑定理论上仍可能绕过）。走系统 HTTP 代理时目标域名由代理解析，不在此拦截范围内 |
| 导入二次确认 | 导入前弹窗列出全部目标域名，并明确标注会接收定位坐标（`lat`/`lng`/`userLat`/`userLng`）的域名，需用户手动确认后才生效。`defaultHeaders` 会带进每个请求，里面用到定位变量时，所有域名都标为接收定位 |
| 双层禁止重定向 | 规则专用 HTTP 客户端在 Ktor 与底层引擎（Android OkHttp / iOS Darwin）均禁用 `3xx` 重定向，防止跳转绕过域名白名单 |
| 资源硬上限 | 规则 JSON ≤ **256 KB**；单次响应体流式读取上限 **2 MB**；超时 `[3s, 20s]`；JSONPath 深度 ≤ **16**；列表映射单次最多 **2,000** 项 |
| 令牌隔离 | 建议把个人 API Key 填在 UI 的「访问令牌」框中、规则内只写 `{{token}}` 占位，分享 `.json` 规则文件时不会泄露密钥 |

---

## 2. 顶层结构

```json
{
  "schemaVersion": 1,
  "name": "规则显示名称",
  "description": "可选说明",
  "baseUrl": "https://api.example.org/transit",
  "timeoutMs": 15000,
  "coordSystem": {
    "request": "WGS84",
    "response": "WGS84"
  },
  "defaultHeaders": {
    "Accept": "application/json",
    "X-Api-Key": "{{token}}"
  },
  "capabilities": {
    "nearby": true,
    "geocode": false,
    "timetable": false,
    "stopDetailIncludesBuses": false,
    "listAllLines": false
  },
  "endpoints": {
    "cities": {},
    "search": {},
    "line": {},
    "stop": {}
  }
}
```

- `coordSystem.request` / `coordSystem.response`：可选，支持 `"WGS84"`（默认）、`"GCJ02"`、`"BD09"`。解释器会在请求前自动把 Trackr 内部 WGS-84 坐标转换到 `request` 坐标系，并在解析响应后自动把 `response` 坐标系转回 WGS-84。
- `capabilities`：可选；省略时按 `endpoints` 是否配置对应端点自动推断。

---

## 3. 请求模板与轻量 JSONPath

### 3.1 请求模板（`request`）

```json
{
  "method": "GET",
  "url": "{{baseUrl}}/lines?city={{city.cityId|url}}&q={{keyword|url}}",
  "headers": { "X-City": "{{city.adcode}}" },
  "body": "{\"q\":\"{{keyword|json}}\"}",
  "contentType": "application/json",
  "successCheck": { "path": "$.code", "equals": "0", "messagePath": "$.msg" }
}
```

- `method`：`"GET"`（默认）或 `"POST"`。
- 占位符：`{{var}}` 原样替换，`{{var|url}}` 做 UTF-8 URL 编码，`{{var|json}}` 做 JSON 字符串转义。
- `successCheck`（可选）：针对 HTTP 200 但业务码非成功的接口；校验不匹配时读取 `messagePath` 作为可读报错。

可用变量：
- 全局：`baseUrl`、`token`
- 含城市的端点：`city.cityId`、`city.cityName`、`city.adcode`、`city.province`
- `search`：`keyword`、`userLat`、`userLng`
- `line`：`lineId`、`targetOrder`、`stationId`、`userLat`、`userLng`、`lineNameHint`、`directionHint`（`busesRequest` 额外支持 `detail.<key>`，来自主请求的 `extractVars`）
- `stop`：`stopId`、`stopName`、`physicalStId`、`namesakeStId`、`stationLat`、`stationLng`、`userLat`、`userLng`
- `nearby` / `geocode`：`lat`、`lng`（`nearby` 另有 `limit`）
- `timetable`：`line.lineId`、`line.name`、`line.lineNo`、`line.direction`、`at`

### 3.2 轻量 JSONPath 与字段映射（`FieldRule`）

JSONPath 仅支持确定性线性子集：`$`、`.field`、`['field.name']`、`[0]`、`[-1]`、`[*]`（不支持 `..` 和 `[?()]`）。

任意字段映射支持**字符串简写**（`"$.name"`）或**对象写法**：

```json
{
  "path": ["$.etaSec", "$.remainTime"],
  "default": -1,
  "scale": 60,
  "offset": 0,
  "split": ",",
  "index": 1,
  "equals": "ARRIVED",
  "trueValues": ["1", "true"],
  "valueMap": { "0": "RUNNING", "2": "ENDED" },
  "template": "{{lineName}}-{{dir}}"
}
```

`template` 引用当前元素的同级字段；只要有一个字段缺失或为空，就不用模板，继续按 `path` → `default` → 内置回退取值。

---

## 4. 端点一览

| 端点 | 必需 | 说明 |
| :--- | :--- | :--- |
| `cities` | 是 | 支持 `static` 静态数组（可直接写 6 位国标 `adcode` 字符串或 `TransitCity` 对象）或远程 `request + itemsPath` |
| `search` | 是 | `lines` 支持 `"mode": "flat"`（每项为单方向，按线路名自动聚合成正反方向）与 `"grouped"`（指定 `directionsPath`）；可选 `stops` |
| `line` | 是 | 主请求映射 `line`、`reverseDirection`、`stops` 及可选 `buses`；**可选 `busesRequest`** 发起第二请求拉取实时车辆（支持 `extractVars` 传递中间 ID）。车辆站序支持 `orderResolve`：`"direct"`（直读 `order`）、`"byStopId"`（按 `currentStopId` 匹配站表）、`"byCoord"`（按经纬度沿站表折线投影推算 `order` 与进度） |
| `stop` | 是 | `stops.itemsPath` 支持 `"$"` 直接把单个站台对象包装为单元素列表，嵌套 `lines` 与可选 `approachingBuses` |
| `nearby` | 否 | 结构同 `stop`；配置后自动启用附近站 |
| `geocode` | 否 | 映射 `city`、`district` |
| `timetable` | 否 | 映射 `nextDeparture`、`todayDeparturesPath`、`yesterdayDeparturesPath`、`depDesc` 及可选 `segments` |
| `lines` | 否 | 列出城市全部线路，结构同 `search.lines` |

---

## 5. 完整最小示例（双请求 `line` + 坐标转换）

```json
{
  "schemaVersion": 1,
  "name": "示例开放公交规则",
  "baseUrl": "https://open-transit.example.org/api",
  "coordSystem": { "request": "GCJ02", "response": "GCJ02" },
  "defaultHeaders": { "X-Api-Key": "{{token}}" },
  "endpoints": {
    "cities": { "static": ["310100"] },
    "search": {
      "request": { "url": "{{baseUrl}}/lines?city={{city.adcode|url}}&q={{keyword|url}}" },
      "lines": {
        "mode": "flat",
        "itemsPath": "$.data[*]",
        "lineId": "$.id",
        "name": "$.name",
        "lineNo": "$.shortName",
        "direction": "$.dir",
        "startStop": "$.origin",
        "endStop": "$.destination"
      }
    },
    "line": {
      "request": { "url": "{{baseUrl}}/lines/{{lineId|url}}" },
      "extractVars": { "rtId": "$.data.realtimeRouteId" },
      "line": {
        "lineId": "$.data.id",
        "name": "$.data.name",
        "startStop": "$.data.stops[0].name",
        "endStop": "$.data.stops[-1].name"
      },
      "stops": {
        "itemsPath": "$.data.stops[*]",
        "stopId": "$.id",
        "name": "$.name",
        "order": { "path": "$.seq", "offset": 1 },
        "lat": { "path": "$.location", "split": ",", "index": 1 },
        "lng": { "path": "$.location", "split": ",", "index": 0 }
      },
      "busesRequest": {
        "request": { "url": "{{baseUrl}}/realtime/vehicles?route={{detail.rtId|url}}" },
        "orderResolve": "byStopId",
        "buses": {
          "itemsPath": "$.vehicles[*]",
          "busId": "$.vehicleId",
          "plateOrFleetNo": "$.plate",
          "currentStopId": "$.nextStopId",
          "isArrived": { "path": "$.status", "equals": "STOPPED" },
          "etaSeconds": { "path": "$.etaMinutes", "scale": 60, "default": -1 },
          "lat": "$.lat",
          "lng": "$.lng"
        }
      }
    },
    "stop": {
      "request": { "url": "{{baseUrl}}/stops/{{stopId|url}}/arrivals" },
      "stops": {
        "itemsPath": "$",
        "stopId": "$.stop.id",
        "name": "$.stop.name",
        "lat": "$.stop.lat",
        "lng": "$.stop.lng",
        "lines": {
          "itemsPath": "$.arrivals[*]",
          "line": {
            "lineId": "$.routeId",
            "name": "$.routeName",
            "startStop": "$.origin",
            "endStop": "$.destination"
          },
          "targetOrder": "$.stopOrder",
          "statusText": "$.tip"
        }
      }
    }
  }
}
```

---

## 6. 代码位置

| 内容 | 位置 |
| :--- | :--- |
| Schema、校验器与解释器 | `core/network/src/commonMain/kotlin/com/trackr/core/network/provider/rule/` |
| 双模式路由包装器 | `core/network/src/commonMain/kotlin/com/trackr/core/network/provider/rule/DelegatingCustomTransitProvider.kt` |
| 规则专用禁重定向客户端 | `core/network/src/commonMain/kotlin/com/trackr/core/network/remote/common/TrackrHttpClient.kt` |
| 数据源双模式配置与隐私确认弹窗 | `feature/me/src/commonMain/kotlin/com/trackr/ui/screens/me/DataSourceDialog.kt` |
| 跨平台 `.json` 文件选择器 | `feature/me/src/{commonMain,androidMain,iosMain}/.../JsonFilePicker*.kt` |
