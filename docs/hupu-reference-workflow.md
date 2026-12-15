# 原版页面采样与同机对照

本手册和 `scripts/compare_android_screens.py` 不依赖 Miaopu 的 UI 框架，
可供独立新项目复用。脚本不抓取页面、不生成模拟界面，也不把像素差异当作验收通过。

## 当前证据与边界

[原始需求与进展](https://github.com/sduliu/Miaopu/issues/10)。
官网正式包已验证：`com.hupu.games`，`8.2.77.12102`（`12346`），
APK SHA256 `7f9768a2eb87e428cb97447fe5339c415487da1e29981eeb60f6a9019fc57e6d`，
签名证书 SHA256 `ebb492d45cd4c9722430f9f2fd0b5286974731c95072a680c174b50cf4f5e1ed`。
[官网下载入口](https://mobile.hupu.com/)，
[官网接口返回的正式 APK](https://downloadmobile.hupu.com/pkg/android/Release/20261210/master/173207-b4e9e77/APK/hupu2022_app_8.2.77.12102.12346_sogou_release.apk)。

本轮 Linux x86_64 宿主的 API35 ARM64 转译启动 SIGSEGV；API34 启动
`UnsatisfiedLinkError: …MyJni.load`；原生 ARM64 AVD 被 QEMU2 拒绝启动。
[详细错误与实装截图](https://github.com/sduliu/Miaopu/issues/10#issuecomment-7733703037)。
未见原版首页，不能推断原版导航名称、页面尺寸或游客权限。
原生 ARM64 采样由独立会话继续进行。以下是**待采样清单**，不是原版实际界面的结论。

## 待采样页面与交互

每行都要补：真实入口名称/路径、游客可达范围、同帖链接/ID、排序、滚动锚点、
浅/深主题、采样时间、原图、录屏和差异。不能用网页版补齐客户端未知页面。

| 优先级 | 页面 | 必须观察的状态和交互 | 当前 |
| --- | --- | --- | --- |
| P0 | 首页 | 冷启动、标签点击/滑动、刷新、续载、详情返回位置 | 待采样 |
| P0 | 一级导航 | 实际顺序、图标/选中态、往返、重复点选 | 待采样 |
| P0 | 社区/专区 | 入口、分组、筛选、返回、失败/重试 | 待采样 |
| P0 | 步行街/湿乎乎 | 排序、图文单元、刷新/翻页、列表返回锚点 | 待采样 |
| P0 | 帖子详情 | 同帖正文、作者、固定操作栏、展开/收起、图片/视频 | 待采样 |
| P0 | 评论/楼中楼 | 排序、翻页、层级、展开/收起、游客写评入口 | 待采样 |
| P1 | 赛事 | 原版真实入口、筛选、详情及既有 Miaopu 功能映射 | 待采样 |
| P1 | 搜索/个人/消息 | 原版入口、空状态、权限提示与返回 | 待采样 |
| P1 | 其他入口 | 按原版实际出现的入口补充，不能假定缺失 | 待采样 |

每页测量状态栏/安全区、工具栏、标签、字号字重/行距、留白、分隔线、
颜色、媒体比例和回复缩进。记录坐标与 `dp = px / (density_dpi / 160)`；
无法可靠量出的字体参数标为估计，不把估计当事实。不得提取官方专有素材。

## 采样条件

在**同一台设备**先后运行官方包和独立包名实现版；固定分辨率、方向、
字体缩放、主题、系统语言、系统栏、导航方式、登录状态、帖子、排序和滚动锚点。
保存全屏原尺寸 PNG，不裁系统栏，不缩放图片来掩盖错位。
无正文的一级页 `content_id` 明确填 `not-applicable`，不要留空。
官方版版本/签名若变化，重新建基线，不能混用两版素材。

为两张截图各保存一份 UTF-8 JSON，例如：

```json
{
  "device_id": "reference-device-01",
  "android_api": 35,
  "density_dpi": 420,
  "font_scale": 1.0,
  "theme": "light",
  "locale": "zh-CN",
  "navigation_mode": "gesture",
  "orientation": "portrait",
  "login_state": "guest-verified-in-app",
  "screen": "thread",
  "content_id": "真实公开帖子ID:排序名称",
  "scroll_marker": "标题顶端，与状态栏距离实测相同",
  "package_name": "com.hupu.games",
  "version_name": "8.2.77.12102",
  "version_code": 12346
}
```

实现版的包名和版本填系统实装值；其余字段必须实测一致。脚本只能核对已填写的
元数据，不能证明它们真实，因此仍须保留设备信息、实装信息和操作录屏。
截图中账号资料先脱敏；脱敏区域应在差异说明中单列。

## 对照工具

```sh
python3 -m venv /path/to/visual-venv
/path/to/visual-venv/bin/python -m pip install -r scripts/requirements-visual.txt
/path/to/visual-venv/bin/python scripts/compare_android_screens.py \
  /path/to/official.png /path/to/miaopu.png \
  --official-info /path/to/official.json --miaopu-info /path/to/miaopu.json \
  --regions /path/to/regions.json --output /path/to/comparison
```

可选 `--font /path/to/Inter-Medium.ttf`。`regions.json` 是原生像素矩形，
边界为 `[left, top, right, bottom]`，右/下边界不包含在内，例如
`{"toolbar": [0, 70, 1080, 220], "bottom_bar": [0, 2200, 1080, 2320]}`。
坐标只是格式示例，必须按真实设备重新测量。不要把正文动态内容纳入固定工具栏指标。

产物：无缩放并排图 `side-by-side.png`、50% 叠图 `overlay.png`、
原始 RGB 绝对差 `difference.png`、带输入 SHA256/元数据的 `metrics.json`。
全屏指标与命名固定区域指标分别报告像素变化比例和平均 RGB 绝对误差；
时间/头像/实时计数等动态差异须人工单列，不设“全图差异低于某值即通过”的假门槛。
尺寸不同、环境条件不同、元数据缺失或区域越界都会拒绝比较，不能自动配准或缩放。

脚本回归测试（仅合成像素测试，不代表虎扑页面已经通过）：

```sh
/path/to/visual-venv/bin/python -m unittest discover -s scripts/tests -v
```

## 每批交付

原版/实现版原图、同帖同位置并排图与叠图、两端切换/滚动/返回/展开/媒体录屏、
静态/动态差异表、未登录真实可用范围、测试命令/设备系统、提交与 PR、
Debug APK 草稿 release 及完整 SHA256、剩余页面。不得提交官方 APK 或专有资源。
源码和 APK 完成不等于视觉验收完成；合并/发布始终由维护者批准。
