# 论坛解析测试样本

2026-12-15 匿名请求。HTML 样本仅保留响应中的 `__NEXT_DATA__` script 节点，翻页保留原始 JSON 响应。不保存请求 Cookie 或请求头。

| 样本 | 来源 |
| --- | --- |
| `zones.html` | `https://m.hupu.com/zone` |
| `topic.html` | `https://m.hupu.com/zone/1` |
| `page2.json` | `https://m.hupu.com/api/v2/bbs/topicThreads?topicId=1&page=2&cursor=1797298999` |
| `thread.html` | `https://m.hupu.com/bbs/644341214.html` |
| `comments.html` | `https://bbs.hupu.com/644451989.html`（桌面浏览器 User-Agent） |
| `comments-page2.html` | `https://bbs.hupu.com/644451989-2.html`（桌面浏览器 User-Agent） |
| `replies-page1.json` | `https://bbs.hupu.com/api/v2/reply/reply?tid=644610855&pid=2539&maxpid=0` |
| `replies-page2.json` | `https://bbs.hupu.com/api/v2/reply/reply?tid=644610855&pid=2539&maxpid=140402` |
| `thread-gif.html` | `https://m.hupu.com/bbs/644025513.html` |
| `thread-video.html` | `https://m.hupu.com/bbs/644392010.html` |

真实详情样本包含普通 `center.hupu-img`，动图样本包含三个 GIF，评论样本有 OSS 处理过的 GIF 地址。懒加载用例另外覆盖占位图、静态预览图和原图优先级。视频样本保留签名地址，仅用于离线解析测试（不请求媒体）。
