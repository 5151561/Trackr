# Trackr 本地 JSON 规则规范（Schema v1）

除「标准协议模式（v1）」（需自行部署服务端，见 [provider-api.md](provider-api.md)）外，Trackr 还支持「**本地 JSON 规则模式**」：在「我的 → 数据来源 → 添加数据源」中通过 HTTPS 链接、导入 `.json` 文件或粘贴 JSON 添加，无需自建中转服务器即可对接你自己的公开/授权 HTTPS 接口。可以导入多份规则（最多 10 份），在「已添加」列表中轻点左侧圆点即可切换；每份规则的访问令牌分开保存，切换规则时首页已选城市会按新规则的城市表自动换成同一个城市（按区划码，再按名字），对不上时提示重新选城市。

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
| 资源硬上限 | 规则 JSON ≤ **256 KB**；单次响应体流式读取上限 **2 MB**（`response` 解码后的内容同样受此上限）；超时 `[3s, 20s]`；JSONPath 深度 ≤ **16**；列表映射单次最多 **2,000** 项；每个请求的 `response` ≤ **8** 步、每个 `decode.steps` ≤ **8** 步 |
| 计算变量也审计 | `request.vars` 里间接引用的定位变量照样算「接收定位」：只要某个计算变量（逐层展开后）用到 `lat`/`lng`/`userLat`/`userLng` 且被发出，对应域名就会被标出 |
| 令牌隔离 | 建议把个人 API Key 填在 UI 的「访问令牌」框中、规则内只写 `{{token}}` 占位，分享 `.json` 规则文件时不会泄露密钥。AES 密钥、签名盐同理，优先写成 `{{token}}` |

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
- `defaultRequest`：可选，所有端点请求的公共部分，各端点 `request` 只写不同的地方。可写 `method`、`url`、`headers`、`query`、`form`、`contentType`、`successCheck`、`vars`、`response`。合并规则：
  - `method`、`url`、`contentType`、`successCheck`：请求没写时用默认的；
  - `headers`、`query`、`vars`：默认的在前，请求里同名的覆盖；
  - `form`：只合进 POST 请求，请求自己写了 `body` 时不合；
  - `response`：请求没写时用默认的；写 `[]` 表示这个请求不做预处理。

  ```json
  "defaultRequest": {
    "method": "POST",
    "url": "{{baseUrl}}/api",
    "form": { "city": "{{city.cityId}}", "lang": "" },
    "successCheck": { "path": "$.code", "equals": "0" }
  },
  "endpoints": {
    "search": { "request": { "form": { "action": "search", "q": "{{keyword}}" } }, "lines": { ... } }
  }
  ```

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
- `url`：可以不写，用 `defaultRequest.url`；两处都没有时导入报错。
- `query`（可选）：查询参数，名字 → 模板。值渲染后由引擎做 URL 编码，拼到 `url` 后面（`url` 里已有 `?` 时用 `&` 接上）。
- `form`（可选，仅 POST）：表单体，名字 → 模板，引擎编码成 `a=1&b=2`，`Content-Type` 默认 `application/x-www-form-urlencoded`；不能和 `body` 同时写。
- `query` / `form` 的值**不要再写 `|url`**，否则会编码两次，导入时会报错；空值照样发出（`userId=`）。
- 占位符：`{{var}}` 原样替换，每个占位符最多一个过滤器：

  | 过滤器 | 作用 |
  | :--- | :--- |
  | `\|url` | UTF-8 URL 编码（RFC 3986） |
  | `\|json` | JSON 字符串转义（不含外层引号） |
  | `\|md5` | 按 UTF-8 取 MD5，输出 32 位小写十六进制 |
  | `\|sha256` | 按 UTF-8 取 SHA-256，输出 64 位小写十六进制 |
  | `\|base64` | 按 UTF-8 做标准 Base64（带 `=` 填充） |

  模板只做字符串替换，不执行任何表达式；过滤器不能串联，需要「先拼再哈希」时用下面的 `vars`。
- `vars`（可选）：本请求的计算变量，按书写顺序渲染，后面的可以引用前面的；渲染结果在 `url` / `headers` / `body` / `response` 里当普通变量用。变量名只能用字母、数字、下划线（不以数字开头），不能和内置变量重名。典型用法是签名：

  ```json
  "url": "{{baseUrl}}/rt?lineId={{lineId|url}}&sign={{signSrc|md5}}",
  "vars": { "signSrc": "lineId={{lineId}}&salt={{token}}" }
  ```
- `successCheck`（可选）：针对 HTTP 200 但业务码非成功的接口；校验不匹配时读取 `messagePath` 作为可读报错。
- `response`（可选）：响应体不是普通 JSON 时的预处理步骤，见 3.3。

可用变量：
- 全局：`baseUrl`、`token`
- 含城市的端点：`city.cityId`、`city.cityName`、`city.adcode`、`city.province`
- `search`：`keyword`、`userLat`、`userLng`
- `line`：`lineId`、`targetOrder`、`stationId`、`userLat`、`userLng`、`lineNameHint`、`directionHint`（`busesRequest` 额外支持 `detail.<key>`，来自主请求的 `extractVars`）
- `stop`：`stopId`、`stopName`、`physicalStId`、`namesakeStId`、`stationLat`、`stationLng`、`userLat`、`userLng`
- `nearby` / `geocode`：`lat`、`lng`（`nearby` 另有 `limit`）
- `search.stopsRequest`：同 `search`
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
  "template": "{{lineName}}-{{dir}}",
  "numberAt": 0
}
```

`numberAt`：从取到的文字里只留第几个数字（从 0 数，负数从后数），在 `path` / `template` / `split` 之后、`valueMap` / `scale` 之前做。如 `"2分钟/480米"` 取 `0` 得 `2`（再 `"scale": 60` 就是秒数），取 `1` 得 `480`。文字里没有这么多数字（如「即将到站」）时按没取到处理，走 `default`。引擎不接受规则里自带的正则，只提供这一种取法。

`template` 可以引用三类变量，同名时后者覆盖前者：

1. 当前元素的同级字段（只限顶层的字符串 / 数字 / 布尔字段）；
2. 映射层 `vars` 算出的命名中间值（见下）；
3. 请求变量 `req.<名字>`：本次请求发出时用的变量，如 `req.stopName`、`req.stopId`、`req.lineId`、`req.city.cityId`、`req.keyword`，`line` 端点还有 `req.detail.<key>`。**`req.token` 和定位（`req.lat` / `req.lng` / `req.userLat` / `req.userLng`）不可用**，导入时报错，以免它们被写进线路 / 站点 ID，再带进别的请求或分享链接。

只要模板引用的变量有一个缺失或为空，就不用模板，继续按 `path` → `default` → 内置回退取值。`template` 对字符串、数字、布尔字段都有效：数字字段渲染后再套 `scale` / `offset`，布尔字段再套 `equals` / `trueValues`。

**映射层 `vars`**：在映射块里写 `"vars": { "名字": 字段规则 }`，用现有的字段规则（`path`、`valueMap`、`split`、`template` 等）先算出命名值，再给同一层和下层的 `template` 用。按书写顺序计算，后面的可以引用前面的；下层继承上层（如 `stop.stops.vars` 在每条 `lines` 里也能用），某层算不出值时保留上层的同名值。变量名只能用字母、数字、下划线。

```json
"line": {
  "vars": {
    "routeId": "$.route.id",
    "revDir": { "path": "$.dir", "valueMap": { "1": "2", "2": "1" } }
  },
  "reverseDirection": { "lineId": { "template": "{{routeId}}&DIRECTION={{revDir}}" } }
}
```

**关联另一个数组（`join`）**：有些接口把车辆和到站时间放在两个数组里，要按车牌之类的字段才对得上。车辆映射（`buses`、`busesRequest.buses`、`approachingBuses`）、站表映射（`line.stops`）、站点列表映射（`search.stops` / `stop.stops` / `nearby.stops`）里可以写 `join`：

```json
"buses": {
  "itemsPath": "$.list[*]",
  "join": [{
    "itemsPath": "$.etaList[*]",
    "key": "$.busNumber",
    "on": "$.plate",
    "vars": { "etaMin": "$.minutes", "etaTip": "$.tip" }
  }],
  "plateOrFleetNo": "$.plate",
  "etaSeconds": { "template": "{{etaMin}}", "scale": 60, "default": -1 },
  "expectedArrivalTimeText": { "template": "{{etaTip}}" }
}
```

- `itemsPath`：要关联的数组，**从响应根算起**（不是从当前元素）；
- `key`：那个数组里每一项的关联键；`on`：当前元素的关联键。两边都是字段规则，比较前去掉首尾空白，同键多项取第一项；
- `vars`：关联上之后在那一项上算出的命名值（必填），当作本层 `vars` 用；关联不上的元素不设这些值，引用它们的模板退回 `path` / `default`；
- 每个映射最多 4 个 `join`，`join` 在本层 `vars` 之前算，`vars` 可以引用 `join` 算出的值。

可以写 `vars` 的地方：`cities`、`search.lines` / `lines.lines`（grouped 模式在线路和方向两层各算一次）、`search.stops` / `stop.stops` / `nearby.stops` 及其 `lines`、各处 `line`/`reverseDirection` 方向映射、`line`（在主响应根上算）、`line.stops`、`line.buses`、`line.busesRequest`（在车辆响应根上算）、`line.busesRequest.buses`、`geocode`、`timetable` 及其 `segments`。

### 3.3 响应预处理（`request.response`）

有些接口在 JSON 外面套了一层前后缀，或者把真正的数据加密成字符串放在某个字段里。`response` 是一个步骤数组，每步只能写 `extract` 或 `decode` 中的一个，所有 `extract` 必须写在 `decode` 前面。处理顺序：

1. 依次执行 `extract`，在**原始文本**上剥掉前后缀；
2. 把结果解析成 JSON，执行 `successCheck`；
3. 依次执行 `decode`，每一步把指定字段解码成新的 JSON，**替换整个根**，后面的映射都在新根上取值。

```json
"response": [
  { "extract": { "after": "**PREFIX", "beforeLast": "SUFFIX##" } },
  { "decode": {
      "path": "$.data.encrypted",
      "steps": ["base64", { "aes": { "mode": "ECB", "key": "{{token}}" } }, "json"]
  } }
]
```

**`extract`**：`after` / `afterLast` 取第一个 / 最后一个标记之后的内容，`before` / `beforeLast` 取第一个 / 最后一个标记之前的内容（先截开头、再截结尾）。开头、结尾各最多写一个，至少写一个；标记找不到时按请求失败处理。

**`decode`**：`path` 取一个字符串字段，`steps` 依次处理：

| 步骤 | 输入 → 输出 | 说明 |
| :--- | :--- | :--- |
| `"base64"` | 字符串 → 字节 | 标准 Base64，忽略空白，`=` 填充可有可无 |
| `"hex"` | 字符串 → 字节 | 十六进制，大小写都行 |
| `{"aes": {...}}` | 字节 → 字节 | AES 解密，见下 |
| `"utf8"` | 字节 → 字符串 | 按 UTF-8 解码 |
| `"json"` | 字符串或字节 → JSON | 必须是最后一步，且只能出现一次 |

`aes` 的字段：

| 字段 | 必需 | 说明 |
| :--- | :--- | :--- |
| `mode` | 是 | `"ECB"` 或 `"CBC"` |
| `key` | 是 | 密钥，可以用模板（推荐 `{{token}}`）；按 `keyEncoding` 转成字节后必须是 16 / 24 / 32 字节（AES-128 / 192 / 256） |
| `keyEncoding` | 否 | `"utf8"`（默认）、`"hex"`、`"base64"` |
| `iv` | CBC 必需 | 16 字节；ECB 不能写 |
| `ivEncoding` | 否 | 同 `keyEncoding` |
| `padding` | 否 | 只支持 `"PKCS7"`（写 `"PKCS5"` 也认） |

不含模板的 `key` / `iv` 在导入时就检查长度。解密只支持这几种通用组合，不支持 GCM、自定义填充或其他算法；PKCS7 填充严格校验，密钥不对时按请求失败处理，不会把乱码当数据。

---

## 4. 端点一览

| 端点 | 必需 | 说明 |
| :--- | :--- | :--- |
| `cities` | 是 | 支持 `static` 静态数组（可直接写 6 位国标 `adcode` 字符串或 `TransitCity` 对象）或远程 `request + itemsPath`。远程列表没给 `adcode` 时，按 `cityName` 去内置标准区划表里找，**只采用唯一匹配**（完整名、去后缀的简称、「地级市+县区」复合名；同名时依次优先地级市、县级、市辖区，同层仍有多条就不补），补上后省份分组、上级地级市都按标准表来。没写 `cityId` 时：区划码是数据源给的就用区划码，否则用城市名 |
| `search` | 是 | `lines` 支持 `"mode": "flat"`（每项为单方向，按线路名自动聚合成正反方向）与 `"grouped"`（指定 `directionsPath`）；可选 `stops`。站点在另一个接口时写 `stopsRequest: { "request": {...}, "stops": {...} }`（和 `stops` 二选一），变量和主请求相同，两个请求并发，站点请求失败只丢站点结果。接口只能返回全量时，可写 `"keywordFilter": ["name", "lineNo", "startStop", "endStop"]` 中的若干个，在本地按关键字（忽略大小写的包含匹配）过滤线路，站点按站名过滤；关键字为空时不过滤 |
| `line` | 是 | 主请求映射 `line`、`reverseDirection`、`stops` 及可选 `buses`；**可选 `busesRequest`** 发起第二请求拉取实时车辆（支持 `extractVars` 传递中间 ID；没写 `extractVars` 时两个请求同时发出，写了就等主请求回来再发车辆请求）。车辆站序支持 `orderResolve`：`"direct"`（直读 `order`）、`"byStopId"`（按 `currentStopId` 匹配站表）、`"byCoord"`（按经纬度沿站表折线投影推算 `order` 与进度）。`operatingState` 取值必须是枚举名（`RUNNING` / `WAITING` / `SUSPENDED` / `ENDED` / `NO_REALTIME`），接口给数字码时用 `valueMap` 转，认不出的按 `RUNNING`；状态在实时接口里时，在 `busesRequest` 里写 `operatingState` / `statusDescription`，会从车辆请求的响应里读，覆盖主请求读到的 |
| `stop` | 是 | `stops.itemsPath` 支持 `"$"` 直接把单个站台对象包装为单元素列表，嵌套 `lines` 与可选 `approachingBuses`。来车默认要有站序（`order` ≥ 1）才保留；站点接口只给到站时间、不给车在第几站时，在 `approachingBuses` 里写 `"keepWithoutOrder": true`，有 ETA 或已到站的车照样保留（`order` 记 0，页面只按时间显示）。这种车没法用来追踪，所以开了它 `capabilities.stopDetailIncludesBuses` 不能写 true（不写时自动按 false），「一起等」会改查线路详情 |
| `nearby` | 否 | 结构同 `stop`；配置后自动启用附近站。接口只给站、不给经停线路时写 `"fillLinesFromStop": true`：对返回的每个站（最多 `limit` 个，首页是 6 个，并发 ≤3）再调一次 `stop` 端点补线路，补查只传站的 `stopId` / 站名 / 坐标，不传用户定位；已映射出线路的站不补，补查失败的站保持没有线路。首页每 3 秒轮询附近站，补查到的线路按站缓存 20 秒（失败不缓存），所以站点接口给的到站文字在首页最多晚 20 秒；进站点页仍是实时查。开了它，`stop` 端点的域名在隐私审计里也算「会收到定位」（发过去的是用户身边的站） |
| `geocode` | 否 | 映射 `city`、`district` |
| `timetable` | 否 | 映射 `nextDeparture`、`todayDeparturesPath`、`yesterdayDeparturesPath`、`depDesc` 及可选 `segments` |
| `lines` | 否 | 列出城市全部线路，结构同 `search.lines` |

---

### 4.1 站点双向切换

接口有真实站台时，优先将 `stop.stops.itemsPath` 指向站台数组（例如 `$.platforms[*]`）。每个站台分别映射 `physicalStId`、坐标和自己的 `lines`，同名站可共享 `namesakeStId`。站点页会显示站台切换按钮，收藏可记住默认站台。

如果接口只返回一个站点，所有线路的上下行混在一起，可以在 `endpoints.stop` 中启用 `splitByDirection`（默认关闭）。下面的片段适用于线路方向用 1、2 表示的接口。

```json
{
  "splitByDirection": true,
  "stops": {
    "itemsPath": "$",
    "stopId": "$.id",
    "name": "$.name",
    "lines": {
      "itemsPath": "$.lines[*]",
      "line": {
        "lineId": "$.id",
        "name": "$.name",
        "direction": { "path": "$.dir", "offset": -1 },
        "endStop": "$.to"
      }
    }
  }
}
```

- 保留原有的 `request` 和来车映射。必须配置 `stops.lines.line.direction`。原值已经是 0、1 时直接写 `"direction": "$.dir"`。
- 只有映射出一个无物理站台 ID 的站点、且方向恰好包含 0 和 1 时才拆分。页面按 0「上行」、1「下行」显示，组内保留原有线路顺序和来车信息。单向、已有站台或出现其他方向值时保留原列表。附近站补线仍取全部线路，无需额外请求。
- 两组共享原 `stopId`，用 `<stopId>:direction:0` 和 `<stopId>:direction:1` 作为本地 `physicalStId`，请求仍应使用 `stopId`。不同线路的上行可能停在道路两侧，乘车时请核对每条线路的终点。
- 已导入的规则保存在应用内。修改 JSON 后需重新导入并启用。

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

## 6. 规则检查

写规则时可以用录好的响应把规则完整跑一遍，不连真服务器：

```bash
./gradlew :core:network:ruleCheck -Prule=my-rule.json -Pfixtures=fixtures.json -Pcity=450900 -Pkeyword=1路 -PlineId=L1
```

- `-Prule`：规则文件；`-Pfixtures`：录制响应清单（见下），不给时所有请求回 404，只看请求长什么样。相对路径按执行 `gradlew` 的目录算。
- 可选：`-Ptoken`（报告里会打成 `<token>`）、`-Pcity`（cityId、adcode 或城市名，默认第一个城市）、`-Pkeyword`（跑搜索）、`-PallLines`（跑全部线路）、`-PlineId` / `-PtargetOrder`（跑线路详情）、`-Ptimetable`（再跑时刻表）、`-PstopId` / `-PstopName` / `-PphysicalStId` / `-PnamesakeStId` / `-PstationLat` / `-PstationLng`（跑站点详情，给其中任一个 `stopId` / `stopName` / `physicalStId` 就跑）、`-PnearbyLat` / `-PnearbyLng`（WGS-84，跑附近站，开了 `fillLinesFromStop` 会连补查一起跑）。
- 输出：校验结果、域名和定位审计、每个请求（方法、URL、请求头、请求体）、用了哪条录制响应、每个端点的映射结果（JSON）。报告同时写在 `core/network/build/reports/ruleCheck/report.txt`。

录制响应清单：按顺序找第一条 `urlContains` / `bodyContains` 都满足的（不写的条件不限制），响应取 `file`（相对清单文件所在目录）或 `text`，`status` 默认 200。

```json
{
  "responses": [
    { "urlContains": "/lines", "bodyContains": "q=", "file": "search.json" },
    { "urlContains": "/realtime", "text": "{\"code\":\"0\",\"vehicles\":[]}" }
  ]
}
```

录响应时每个接口调一次存下来就够了，不要反复请求真服务器。

---

## 7. 代码位置

| 内容 | 位置 |
| :--- | :--- |
| Schema、校验器与解释器 | `core/network/src/commonMain/kotlin/com/trackr/core/network/provider/rule/` |
| 响应预处理与编解码（extract / decode、MD5、Base64、PKCS7） | `core/network/src/commonMain/kotlin/com/trackr/core/network/provider/rule/RuleCodec.kt` |
| AES 平台实现（无填充解密） | `core/network/src/androidMain/.../rule/RuleAes.android.kt`（javax.crypto）、`core/network/src/iosMain/.../rule/RuleAes.ios.kt`（CommonCrypto） |
| 双模式路由包装器 | `core/network/src/commonMain/kotlin/com/trackr/core/network/provider/rule/DelegatingCustomTransitProvider.kt` |
| 规则专用禁重定向客户端 | `core/network/src/commonMain/kotlin/com/trackr/core/network/remote/common/TrackrHttpClient.kt` |
| 数据源页、详情页、导入规则页与隐私确认弹窗 | `feature/me/src/commonMain/kotlin/com/trackr/ui/screens/me/DataSourceScreen.kt`、`DataSourceDetailScreen.kt`、`RuleImportScreen.kt`、`RuleUrlFetcher.kt` |
| 规则检查（`ruleCheck` 任务） | `core/network/build.gradle.kts`、`core/network/src/androidHostTest/.../rule/RuleCheckRunner.kt` |
| 跨平台 `.json` 文件选择器 | `feature/me/src/{commonMain,androidMain,iosMain}/.../JsonFilePicker*.kt` |
