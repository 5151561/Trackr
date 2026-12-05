package com.trackr.ui.screens.me

/** 测试用的合法规则：两个 HTTPS 域名，附近站那个会收到定位 */
internal val SAMPLE_RULE_JSON = """
    {
      "schemaVersion": 1,
      "name": "示例规则",
      "baseUrl": "https://bus.example.org/api",
      "endpoints": {
        "cities": { "static": ["310100"] },
        "search": {
          "request": { "url": "{{baseUrl}}/search?q={{keyword|url}}" },
          "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
        },
        "line": {
          "request": { "url": "{{baseUrl}}/line/{{lineId|url}}" },
          "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
        },
        "stop": {
          "request": { "url": "{{baseUrl}}/stop/{{stopId|url}}" },
          "stops": { "itemsPath": "$", "name": "$.name" }
        },
        "nearby": {
          "request": { "url": "https://geo.example.org/nearby?lat={{lat}}&lng={{lng}}" },
          "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
        }
      }
    }
""".trimIndent()
