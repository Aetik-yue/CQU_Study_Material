# 实验四：基于 SpringBoot 的前后端分离学生成绩管理系统

> 学号姓名：20240395 严浩睿　|　课程：Java 企业级应用（2026 秋）　|　形态：双工程（后端 + 前端）

## 工程总览

```text
实验四/
├── gradeboot/          后端：SpringBoot 3.5 单 jar（API + SPA 同源服务）
│   ├── src/main/       M0-M8 全部源码（RBAC/成绩策略/任务/预警/通知/统计…）
│   ├── src/test/       9 个测试类 55 例（JUnit5 + MockMvc，真实 MySQL）
│   ├── test/           7 个冒烟脚本 + 回归清单 R1-R12 + 数据生成器
│   ├── README.md       一键跑通 / 账号表 / 冒烟说明 / 常见问题
│   └── build.bat  run.bat  stop.bat  build-ui.bat
├── gradeboot-ui/       前端：Vue3 + Element Plus + Pinia + ECharts SPA
│   └── src/views/      按权限动态路由的页面（RBAC/成绩/统计/预警/通知/大屏…）
├── implement.md        实施记录（M0-M10 逐阶段 + 附录A 31 条坑） 
├── plan.md             实施计划（含 API 权威表 §5.1 / 架构叙事 §8）
├── ui-beautify.md      前端视觉升级规范（M10：设计语言/动效/契约保护清单）
└── 实验报告模板 docx   交付报告按模板四部分成稿
```

## 前端视觉体系（M10 · Aurora 设计语言）

在 Element Plus 之上的自研视觉层（规范见 ui-beautify.md，开源参考：soybean-admin / DataV）：

- **设计令牌**：品牌渐变 `#6366F1→#8B5CF6` 成组覆盖 EP 主色派生变量（`:root` 与 `html.dark` 双套），卡片/表格/对话框/滚动条全局精修；
- **登录页**：极光光斑 + 自研 canvas 粒子网络（`ParticleField.vue`，页签隐藏暂停）+ 玻璃拟态卡片；
- **布局**：常暗渐变侧边栏 + 菜单 pill 活动态 + 毛玻璃头部 + 未读铃铛摆动 + 路由 fade-up 过渡；
- **数据呈现**：统计卡图标芯片 + 数字滚动（`CountUp.vue`）、图表品牌渐变（柱/雷达/面积）且文字色随主题重绘、GPA 排名奖牌徽章、选课卡片容量进度条；
- **大屏**：DataV（@kjgl77/datav-vue3）BorderBox13 边框 + Decoration 头部动效 + 扫描线；
- **细节**：发布成功彩带（canvas-confetti）、`prefers-reduced-motion` 全量动效降级。


## 与实验一/二/三的关系

| 实验 | 主题 | 与本实验的承接 |
| --- | --- | --- |
| 实验一 | Java 基础 + 设计模式 | 成绩计算沿用其策略/工厂口径的纯 Java 实现 |
| 实验二 | JDBC 手写框架（自研 ORM/连接池/动态代理鉴权） | 本实验把同款鉴权切面、PBKDF2（迭代 10000 同口径）平移到 Spring AOP + 自研 PBKDF2WithHmacSHA256 密码编码器（不引入 Spring Security，见 security/Pbkdf2PasswordEncoder）；DAO 层升级为 MyBatis-Plus |
| 实验三 | Servlet/Filter 手写 MVC | 三级鉴权链（认证→URL 鉴权→方法鉴权）对位其 Filter 链；本实验用 Spring MVC 拦截器 + AOP 实现，RULES 规则表口径同源 |
| 实验四（本） | SpringBoot 前后端分离全栈 | 策略模式（成绩权重）+ 模板方法（总分算法）+ 观察者/事件（审计/通知）+ 状态机（异步任务）+ 门面（授权聚合）+ 单例/工厂（策略工厂） |

## 交付三件套（M9）

| 交付物 | 命名 | 说明 |
| --- | --- | --- |
| 实验报告 | `学号姓名4-实验题目（实验报告模板）_-_2026秋版.docx` 成稿 | 四部分：功能/设计/实现/结果；含 Swagger 截图、DDL 截图、回归清单 R1-R12、AI 使用实录 |
| 源码包 | `20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.zip` | gradeboot/（排除 target/logs/.idea）+ gradeboot-ui/（排除 node_modules/dist）+ 根 README |
| 演示视频 | `20240395严浩睿4-….mp4`（≤20M 真人配音） | 4-6 分钟：三角色对比→RBAC 闭环→录分发布排名→学生成绩+SSE→架构总结 |

## 快速开始

```bat
rem 详细步骤（含常见问题）见 gradeboot\README.md
..\..\tools\mysql-start.bat      rem MySQL 8（3306，root/root）
cd gradeboot
build-ui.bat                     rem 仅全新源码需要
build.bat                        rem 构建 jar（含 55 例单测）
run.bat                          rem 启动（自动建库+种子）
```

浏览器打开 <http://localhost:8080>，用 admin / t001 / s001 登录
（密码均为 `Xxx@123`，见 gradeboot/README.md 账号表），体验三角色权限差异。

## 质量门禁

- 单测：`mvn -f gradeboot/pom.xml test`（55 例全绿，约 47 秒）
- 冒烟：`gradeboot\test\run-all-tests.bat`（七脚本 + 单测一键回归）
- 回归清单：`gradeboot\test\regression-checklist.md`（R1-R12 + 已知取舍 T1-T12）
