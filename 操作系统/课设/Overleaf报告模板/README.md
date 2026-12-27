# 操作系统大作业报告 LaTeX 模板

依据原始 `操作系统大作业报告模板.docx` 迁移的可填写模板，结合本地八个 demo 增加实验记录与分析框架。它不是已完成报告，成员、结果、截图和文献均需本组填写。

## Overleaf 使用

1. 上传交付的 `Overleaf报告模板.zip`，或压缩本目录全部内容后上传，保持相对目录结构。
2. 主文件选 `main.tex`，编译器选 **XeLaTeX**。使用完整 TeX Live 环境，不需要上传本机字体、开启 shell-escape 或配置 Python。
3. 编辑 `config.tex`：组号、成员、学号、班级、教师、日期、平台及源码版本。成绩、教师签字默认留白。
4. 填写 `sections/` 各章，按下表向 `images/` 放入本组图片。缺图时显示 TODO 方框，仍可编译。
5. 完成后启用 `\showguidancefalse` 隐藏“填写提示”。继续搜索 `TODO`、`待填写`、`fillin` 并逐项处理；提示开关不会清除这些待办。
6. 编译到目录和引用稳定，逐页检查后导出 PDF，同时保留完整源码 ZIP。

本项目为 UTF-8，使用 `ctexrep`、TeX Live 自带 Fandol 中文字体、TeX Gyre Termes 英文字体。避免切换到 pdfLaTeX。

## 文件与迁移对应

| 文件 | 内容与原模板对应 |
|---|---|
| `main.tex` | 文档入口、章节顺序 |
| `config.tex` | 封面及小组字段、填写提示开关 |
| `reportstyle.sty` | 字体、标题、页边距、图表、代码和占位宏，落实原排版说明 |
| `sections/00-cover.tex` | 重庆大学封面、组员、成绩与签字 |
| `sections/01-assignment.tex` | 任务书，按原文语义整理 |
| `sections/02-design.tex` | 系统设计思路、目标与取舍 |
| `sections/03-architecture.tex` | 总体架构、模块、函数路径、关键结构 |
| `sections/04-implementation.tex` | 实现过程：环境、构建、签名、烧录、八个实验、创新与平台适配 |
| `sections/05-problems.tex` | 问题定位、修复与回归 |
| `sections/06-summary.tex` | 总结、分工、局限与复现入口 |
| `sections/07-references.tex` | 不少于 5 篇真实参考文献的待填位置 |
| `images/` | 本组截图和图示 |

原附录的土木类示例、无关参考文献和排版说明文字未当作报告正文复制。排版说明改由样式实现，使用方法独立在本文件中。新增环境表、测试表、创新对照和分工表是写作辅助，不是新的课程评分条款。

## 排版规则

- A4 单面，左边距 3 cm，其余约 2.5–2.6 cm；中文宋体风格、小四（12 bp）、20 bp 行距。
- 章标题黑体三号居中，节标题黑体小三，小节黑体四号；图表和表内文字采用五号风格。
- 正文表格优先三线表，封面保留成绩和签字框线；图题在下、表题在上，编号按章。
- 封面无页码，任务书和目录罗马页码，正文从阿拉伯数字 1 起。
- Fandol 与 TeX Gyre Termes 是可移植的宋体／Times 风格字库，不能保证和 Windows 宋体、Times New Roman 完全一致。若学校要求特定字库，取得授权后上传字体并调整样式，重新检查分页。

## 常用写法

插入截图或图示：

```tex
\evidence{images/s07-lab1.png}
  {lab1 裸机输出与版本标记（S07）}
  {fig:s07}
  {展示本组实际输出与镜像标记。}
```

文件存在时显示图像，否则显示 TODO 框；正文通过 `图\ref{fig:s07}` 引用。图片限制最大高度并保持比例。可用可选参数调整宽度：

```tex
\evidence[0.72\linewidth]{images/my-extra.png}
  {额外测试}{fig:extra}{补充测试截图。}
```

复制图片调用时使用唯一标签。截图推荐 PNG/JPEG，矢量图推荐 PDF。不要直接引用 SVG、TIFF 或 WMF；先导出 PDF/PNG，再修改路径。路径与扩展名区分大小写。多张证据可以拆图，不要缩成不可读的拼图。

提示、路径和参考文献：

```tex
\guidance{仅在 showguidance 为 true 时显示的提示。}
\TODO{完成之前一直显示的待办。}
\fillin{表格字段}
\code{src/kernel/task/prt_task.c}
参见图\ref{fig:s07}和文献\cite{ref1}。
```

代码块使用 `listings`，无需外部高亮工具。建议只在块内放 ASCII 代码，把中文解释放在正文：

```tex
\begin{lstlisting}[language=C,caption={关键代码节选}]
ret = PRT_SemPend(sem_sync, OS_WAIT_FOREVER);
\end{lstlisting}
```

普通正文中的特殊字符需写成 `\_`、`\%`、`\&`、`\#`、`\$`；路径优先用 `\code{...}`，链接用 `\url{...}`。关键代码只节选必要部分。

参考文献采用 `thebibliography`，无需 BibTeX/Biber。用实际查阅的资料替换五条待填槽位，并在相应论述中加入 `\cite{ref1}` 等。填写真实作者、题名、类型、版本/出版信息、链接和实际访问日期；槽位本身不能作为正式文献提交。

## 图片清单

| 编号 | 默认路径 | 内容 |
|---|---|---|
| S01 | `images/s01-host.png` | 主机与 Docker |
| S02 | `images/s02-toolchain.png` | 工具链和挂载 |
| S03 | `images/s03-build.png` | 构建与产物 |
| S04 | `images/s04-sign.png` | 签名与校验 |
| S05 | `images/s05-setup.png` | 连线、网络、FTP 与串口 |
| S06 | `images/s06-flash.png` | 下载、写入和启动 |
| S07 | `images/s07-lab1.png` | 裸机输出 |
| S08 | `images/s08-lab2.png` | 格式化输出 |
| S09 | `images/s09-lab4.png` | SVC |
| S10 | `images/s10-lab5.png` | Tick |
| S11 | `images/s11-lab6.png` | 调度 |
| S12 | `images/s12-architecture.pdf` | 本组架构图 |
| S13 | `images/s13-lab7.png` | 信号量 |
| S14 | `images/s14-lab8.png` | MMU |
| S15 | `images/s15-uart2.png` | UART2 接线 |
| S16 | `images/s16-lab10.png` | Shell |
| S17 | `images/s17-improvement.png` | 创新对照 |
| S18 | `images/s18-qemu.png` | QEMU，仅适用时保留 |
| S19 | `images/s19-debug.png` | 问题定位 |

未完成的可选实验应说明范围，并删除不适用的图。需要其他扩展名或多图时修改章节中的路径和标签。

## 本地编译与最终检查

安装完整 TeX Live 或含中文包的 MiKTeX 后，在本项目根目录运行：

```bash
latexmk -xelatex main.tex
```

没有 latexmk 时连续运行两次 `xelatex -interaction=nonstopmode main.tex`，必要时继续直到引用稳定。

提交前检查编译错误、未定义引用、长行溢出、表格裁切、截图清晰度、页码和图表编号；确认 TODO 和个人字段已处理、文献至少 5 篇、源码与报告结果版本一致。本项目编译验证状态见上一层 `交付说明.md`；实际 Overleaf 和板卡复测仍需课程现场确认。
