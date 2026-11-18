# 实验四 · 前端视觉升级规范（M10）

> 目标：把"标准 Element Plus 后台"升级为有设计感、有动效的华丽风格，但不破坏
> 功能契约、权限体系、路由守卫与截图脚本 DOM 契约。技术栈不变（Vue3+EP+Pinia+ECharts）。

## 1. 调研来源（开源案例学习）

| 来源 | 借鉴点 |
| --- | --- |
| [soybean-admin](https://github.com/soybeanjs/soybean-admin)（13.9k★） | 常暗侧边栏 + 菜单 pill 活动态 + 卡片圆角体系 |
| [Element Plus 官方 Theming/Dark Mode](https://element-plus.org/en-US/guide/theming) | `--el-color-primary` 及派生 light-N/dark-2 需成组覆盖（`:root` 与 `html.dark` 双套） |
| [@kjgl77/datav-vue3](https://datav-vue3.netlify.app/)（DataV Vue3 移植版） | 大屏 dv-border-box 系列边框 + dv-decoration 系列装饰 |
| [glassmorphism login 实践](https://superdesign.dev/styles/glassmorphism/login) | backdrop-filter 玻璃卡 + 分层 radial-gradient 极光背景 |

新增运行时依赖仅两个：`@kjgl77/datav-vue3`（大屏）、`canvas-confetti`（发布成功彩带，3.6KB gz）。

## 2. 设计语言「Aurora · 学术蓝紫」

- 品牌渐变：`#6366F1(indigo) → #8B5CF6(violet)`，点缀青 `#22D3EE`；
- 语义色：success `#10B981` / warning `#F59E0B` / danger `#EF4444` / info `#64748B`；
- 浅色：页面底 `#F4F6FC` + 固定极光晕染（低饱和）；卡片纯白、圆角 14px、悬浮上浮；
- 深色：页面底 `#0B1220` 深海军蓝；卡面 `#141C31`；描边 `rgba(148,163,184,.14)`；
- 动效节奏：页面进入 fade-up 280ms；卡片 hover 上浮 2px + 投影加深；按压 scale(0.97)；
  数字滚动 900ms easeOutCubic；`prefers-reduced-motion` 时全部动画降级为直出。

## 3. 交付物清单（文件级）

| 文件 | 动作 | 内容 |
| --- | --- | --- |
| `src/styles/index.css` | 新增 | 设计令牌 + EP 变量覆盖（:root 与 html.dark 双套派生变体）+ EP 组件精修（按钮渐变/卡片/表格/对话框毛玻璃遮罩/滚动条）+ keyframes + 极光页面背景 |
| `src/composables/useCountUp.js` | 新增 | rAF 数字滚动（纯数值才滚动，小数位数跟随目标串） |
| `src/components/ParticleField.vue` | 新增 | 登录页 canvas 粒子网络（自研 ~90 行：60 粒子、邻近连线、rAF 随页签隐藏暂停、reduced-motion 直出静态） |
| `index.html` | 改 | SVG favicon（🎓 data URI）+ theme-color |
| `main.js` | 改 | 引入 styles/index.css（在 EP dark css-vars 之后，保证覆盖生效） |
| `views/login/index.vue` | 重写 | 极光三层背景 + 粒子 + 玻璃拟态卡片 + 渐变 Logo/标题 + 按钮 shine 扫光 |
| `layout/MainLayout.vue` | 改 | 侧边栏常暗渐变 + 菜单 pill 活动态 + 头部毛玻璃 sticky + 铃铛未读摆动 + 路由 fade-up 过渡 |
| `views/dashboard/index.vue` | 改 | 渐变欢迎横幅（问候语+装饰圆）+ 统计卡图标芯片+数字滚动 + 趋势图渐变面积 |
| `utils/radar.js` | 改 | 渐变填充 + 文字色主题感知（沿用 analysis 页 chartTextColor 口径） |
| `views/stats/analysis/index.vue` | 改 | 直方图渐变柱 + 主题切换重绘雷达 |
| `views/stats/bigscreen/index.vue` | 改 | DataV BorderBox13 面板 + Decoration 头部装饰 + 扫描线 |
| `views/rank/gpa/index.vue` | 改 | GPA 渐变大数字 + 名次奖牌徽章 + 邻位列表奖牌序号 |
| `views/mine/scores/index.vue` | 改 | 名次列徽章化 |
| `views/biz/selects/index.vue` | 改 | 班级卡片顶部渐变条 + 余量进度条 |
| `views/notify/center/index.vue` | 改 | 类型图标芯片 + 未读点脉冲 |
| `views/score/center/index.vue` | 改 | 发布成功彩带（canvas-confetti） |

## 4. 契约保护清单（美化期间【禁止】破坏）

截图脚本 `report/shots.py` 与冒烟/回归依赖的 DOM 契约：

- 登录：`input[placeholder="请输入用户名"]`、`input[placeholder="请输入密码"]`、
  `input[placeholder="请输入验证码"]`、`button.login-btn`、`img.captcha-img`、`.form-error`；
- 全站：`.theme-toggle`、`.layout-main`、`.notify-bell`、路由路径与守卫逻辑零改动；
- 列表页根类：`.users-page/.roles-page/.permissions-page/.audits-page/.tasks-page/
  .warnings-page/.classes-page/.students-page/.courses-page/.teachers-page` + `.crud-table`；
- 仪表盘：`.dashboard-page`、`.stat-card`、`.chart-trend`（canvas 容器）；
- 统计：`.stats-analysis-page`、`.chart-bar`、`.chart-radar`、`.radar-card`、`.class-select`；
- 大屏：`.bigscreen-page`、`.screen-grid`、`.chart-avg`、`.top10-table`；
- 学生端：`.mine-scores-page`、`.rank-gpa-page .el-statistic__number`（保留 el-statistic 组件）、
  `.selects-page .class-card`、`.notify-center-page`、`.profile-page`；
- 成绩中心：`.score-center-page`、`.score-table`、`.center-toolbar`、`.class-select`、
  `.import-uploader`、`.selected-file`、`.progress-panel`、`.import-btn`；
- 按钮文案：查询/重置/今天/导入 Excel/开始导入/分配权限/新增教学班/进入预警中心等不变。

其他硬约束：

1. 权限指令 `v-permission`、store、api 层、路由守卫逻辑一律不动（只允许加纯视觉 watch）；
2. EP 主色覆盖必须成组：`--el-color-primary` + light-3/5/7/8/9 + dark-2，浅深两套；
3. ECharts 仍走 `utils/echarts.js` 按需单入口，禁止全量 import（体积红线）；
4. `backdrop-filter` 只用于头部/登录卡/对话框遮罩/大屏面板（GPU 预算）；
5. 所有新增 keyframes 均在 `@media (prefers-reduced-motion: reduce)` 下关闭；
6. 生产构建产物体积不得显著回退（DataV 按需具名引入）。

## 5. 验收口径（多维度）

1. **视觉**：三角色 × 深浅主题 × 20 页截图逐张目检——布局无错位、对比度可读、动效不突兀；
2. **契约**：shots.py 全部 26 张截图可复拍成功（DOM 契约零破坏的直接证据）；
3. **回归**：`run-all-tests.bat` 全绿（后端未动，验证联调面）；`npm run build` 通过；
4. **性能**：首屏 bundle 无明显膨胀；粒子 rAF 页签隐藏暂停；无内存泄漏（dispose 纪律不变）；
5. **报告**：26 张截图重拍 + docx 重新生成 + 逐页目检通过（交付物与代码一致）。
