# 论坛解析测试样本

2026-12-15 匿名请求。HTML 样本仅保留响应中的 `__NEXT_DATA__` script 节点，翻页保留原始 JSON 响应。不保存请求 Cookie 或请求头。

| 样本 | 来源 |
| --- | --- |
| `zones.html` | `https://m.hupu.com/zone` |
| `topic.html` | `https://m.hupu.com/zone/1` |
| `page2.json` | `https://m.hupu.com/api/v2/bbs/topicThreads?topicId=1&page=2&cursor=1797298999` |
| `thread.html` | `https://m.hupu.com/bbs/644341214.html` |
| `comments.html` | `https://bbs.hupu.com/644451989.html`（桌面浏览器 User-Agent） |

真实详情样本包含普通 `center.hupu-img`。懒加载与动图的回归用例只替换同一响应里的正文 HTML，用测试地址覆盖占位图、静态预览图和原图优先级。
