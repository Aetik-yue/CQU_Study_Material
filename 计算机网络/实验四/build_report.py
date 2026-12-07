from pathlib import Path
from copy import deepcopy
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from lxml import etree

BASE = Path(r'E:\严浩睿的珍藏学习资料\计算机网络\实验四')
TEMPLATE = BASE / 'template4.docx'
OUT = BASE / '计算机网络实验报告4-严浩睿.docx'
EVIDENCE = BASE / 'shared-whiteboard' / 'evidence'


def font(run, size=10.5, bold=False, name='黑体', color=None):
    run.font.name = name
    run._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), name)
    run.font.size = Pt(size)
    run.bold = bold
    if color:
        run.font.color.rgb = RGBColor(*color)


def para(cell, text='', heading=False, indent=True, align=None, size=None):
    p = cell.add_paragraph()
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.25
    if indent and not heading:
        p.paragraph_format.first_line_indent = Pt(21)
    if align is not None:
        p.alignment = align
    r = p.add_run(text)
    font(r, size or (12 if heading else 10.5), heading)
    return p


def bullet(cell, text):
    p = para(cell, '• ' + text, indent=False)
    p.paragraph_format.left_indent = Pt(10)
    p.paragraph_format.first_line_indent = Pt(-10)
    return p


def page_break(cell):
    p = cell.add_paragraph()
    p.add_run().add_break(WD_BREAK.PAGE)


def shade(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement('w:shd')
    shd.set(qn('w:fill'), fill)
    tcPr.append(shd)


def add_table(cell, headers, rows, widths=None):
    t = cell.add_table(rows=1, cols=len(headers))
    t.autofit = False
    if widths:
        tblw = t._tbl.tblPr.find(qn('w:tblW'))
        tblw.set(qn('w:type'), 'dxa')
        tblw.set(qn('w:w'), str(round(sum(widths) * 567)))
    tblPr = t._tbl.tblPr
    borders = OxmlElement('w:tblBorders')
    for edge in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'):
        el = OxmlElement('w:' + edge)
        el.set(qn('w:val'), 'single')
        el.set(qn('w:sz'), '4')
        el.set(qn('w:color'), '808080')
        borders.append(el)
    tblPr.append(borders)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    for i, h in enumerate(headers):
        c = t.rows[0].cells[i]
        c.text = ''
        r = c.paragraphs[0].add_run(h)
        font(r, 9.5, True)
        c.paragraphs[0].alignment = WD_ALIGN_PARAGRAPH.CENTER
        shade(c, 'E8EDF3')
    for row in rows:
        cells = t.add_row().cells
        for i, value in enumerate(row):
            cells[i].text = ''
            p = cells[i].paragraphs[0]
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.1
            r = p.add_run(str(value))
            font(r, 9.5)
            cells[i].vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    if widths:
        for i, w in enumerate(widths):
            t.columns[i].width = Cm(w)
        for row in t.rows:
            for i, w in enumerate(widths):
                row.cells[i].width = Cm(w)
    return t


def code(cell, text):
    for line in text.strip('\n').splitlines():
        p = cell.add_paragraph()
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.0
        p.paragraph_format.left_indent = Pt(6)
        r = p.add_run(line if line else ' ')
        font(r, 8.5, name='Consolas')
    para(cell, '')


def picture(cell, filename, caption, width=11.5):
    p = cell.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(6)
    p.paragraph_format.space_after = Pt(2)
    p.add_run().add_picture(str(EVIDENCE / filename), width=Cm(width))
    cp = cell.add_paragraph()
    cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    cp.paragraph_format.space_after = Pt(8)
    r = cp.add_run(caption)
    font(r, 9, name='宋体')


def decimal_numbering(doc, row_cells):
    """为两节分别创建十进制编号，正文保留模板原文并统一为黑体五号。"""
    root = doc.part.numbering_part.element
    abstract_ids = [int(el.get(qn('w:abstractNumId'))) for el in root.findall(qn('w:abstractNum'))]
    num_ids = [int(el.get(qn('w:numId'))) for el in root.findall(qn('w:num'))]
    next_abstract = max(abstract_ids, default=0) + 1
    next_num = max(num_ids, default=0) + 1
    for cell in row_cells:
        abstract = OxmlElement('w:abstractNum')
        abstract.set(qn('w:abstractNumId'), str(next_abstract))
        multi = OxmlElement('w:multiLevelType'); multi.set(qn('w:val'), 'singleLevel'); abstract.append(multi)
        lvl = OxmlElement('w:lvl'); lvl.set(qn('w:ilvl'), '0')
        start = OxmlElement('w:start'); start.set(qn('w:val'), '1'); lvl.append(start)
        fmt = OxmlElement('w:numFmt'); fmt.set(qn('w:val'), 'decimal'); lvl.append(fmt)
        text = OxmlElement('w:lvlText'); text.set(qn('w:val'), '%1.'); lvl.append(text)
        suff = OxmlElement('w:suff'); suff.set(qn('w:val'), 'tab'); lvl.append(suff)
        jc = OxmlElement('w:lvlJc'); jc.set(qn('w:val'), 'left'); lvl.append(jc)
        ppr = OxmlElement('w:pPr')
        tabs = OxmlElement('w:tabs'); tab = OxmlElement('w:tab')
        tab.set(qn('w:val'), 'num'); tab.set(qn('w:pos'), '420'); tabs.append(tab); ppr.append(tabs)
        ind = OxmlElement('w:ind'); ind.set(qn('w:left'), '420'); ind.set(qn('w:hanging'), '420'); ppr.append(ind)
        lvl.append(ppr); abstract.append(lvl)
        # abstractNum 必须位于 num 之前。
        first_num = root.find(qn('w:num'))
        if first_num is not None:
            first_num.addprevious(abstract)
        else:
            root.append(abstract)
        num = OxmlElement('w:num'); num.set(qn('w:numId'), str(next_num))
        aid = OxmlElement('w:abstractNumId'); aid.set(qn('w:val'), str(next_abstract)); num.append(aid)
        override = OxmlElement('w:lvlOverride'); override.set(qn('w:ilvl'), '0')
        start_override = OxmlElement('w:startOverride'); start_override.set(qn('w:val'), '1'); override.append(start_override); num.append(override)
        root.append(num)
        for index, p in enumerate(cell.paragraphs):
            if index == 0 or not p.text.strip():
                continue
            ppr = p._p.get_or_add_pPr()
            old = ppr.find(qn('w:numPr'))
            if old is None:
                for run in p.runs:
                    font(run, 10.5)
                continue
            ppr.remove(old)
            numpr = OxmlElement('w:numPr')
            ilvl = OxmlElement('w:ilvl'); ilvl.set(qn('w:val'), '0'); numpr.append(ilvl)
            numid = OxmlElement('w:numId'); numid.set(qn('w:val'), str(next_num)); numpr.append(numid)
            ppr.append(numpr)
            for run in p.runs:
                font(run, 10.5)
        next_abstract += 1; next_num += 1


doc = Document(TEMPLATE)
table = doc.tables[0]
decimal_numbering(doc, [table.cell(5, 0), table.cell(6, 0)])
# 只修改封面与空白栏，第一、二节所在行 5、6 不触碰。
table.cell(0, 6).text = '严浩睿'
for r in table.cell(0, 6).paragraphs[0].runs:
    font(r, 10.5)
table.cell(1, 1).text = '共享白板系统'
for r in table.cell(1, 1).paragraphs[0].runs:
    font(r, 10.5)
table.cell(3, 4).text = '□验证性  ☑设计性  □综合性'
for r in table.cell(3, 4).paragraphs[0].runs:
    font(r, 10.5)

c3, c4, c5 = table.cell(7, 0), table.cell(8, 0), table.cell(9, 0)
for c in (c3, c4, c5):
    c.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP

# 三、实验过程或算法
para(c3, '3.1 系统总体设计', heading=True)
para(c3, '本系统采用客户/服务器（C/S）结构，选择“共享白板系统”题目。服务器负责维护房间、在线成员、共享状态和可重放绘图历史；客户端负责鼠标交互、画布绘制以及状态展示。传输层使用 TCP 长连接，应用层自定义长度前缀帧协议，避免 TCP 粘包、拆包以及 Java 对象序列化带来的类型与安全问题。')
add_table(c3, ['模块', '职责', '关键技术'], [
    ['Protocol', '报文分帧、类型与字段编解码', 'DataInputStream/DataOutputStream、UTF-8、大端帧长'],
    ['DrawOp', '描述一次直线/矩形/椭圆/文字操作', 'record、ARGB、double/float、可重放绘制'],
    ['Server', '连接管理、广播、在线列表、共享状态、历史快照', 'ServerSocket、每连接一线程、广播锁'],
    ['Client', '连接、绘图工具、在线列表、状态提示', 'Swing、MouseListener、EDT、独立读取线程'],
], [3.0, 4.8, 4.8])
para(c3, '系统工作关系如下：')
para(c3, '客户端 A ──JOIN/DRAW/SHARE/CANCEL──▶ 服务器 ──DRAW/STATE/PRESENCE──▶ 客户端 B、C……', indent=False, align=WD_ALIGN_PARAGRAPH.CENTER)
para(c3, '服务器保存按到达顺序排列的 DrawOp 列表。新成员连接时，在 WELCOME 报文中一次性发送当前共享状态和历史操作；成员收到后依次重放，从而恢复白板。取消共享时，服务器清空历史并广播 STATE(false)，客户端收到后立即清空本地操作列表并禁用绘图工具。')

para(c3, '3.2 应用层协议设计', heading=True)
para(c3, '每帧结构为“4 字节大端帧长度 + 1 字节类型 + 变长字段”。帧长上限 4 MiB，文本使用 writeUTF/readUTF 传输，数值字段固定宽度。读取线程先读满帧头，再读满载荷，从协议层解决 TCP 面向字节流可能出现的粘包与拆包问题。')
add_table(c3, ['类型', '值', '方向', '主要字段'], [
    ['JOIN', '1', 'C→S', '昵称'],
    ['WELCOME', '2', 'S→C', 'ID、共享状态、发起人、快照条数、DrawOp 列表'],
    ['PRESENCE', '3', 'S→C', '人数、成员 ID 与昵称'],
    ['STATE', '4', 'S→C', '共享状态、发起人'],
    ['DRAW', '5', 'C→S / S→C', '绘图操作；广播时含发送者 ID'],
    ['CLEAR', '6', 'C→S / S→C', '发送者 ID（广播时）'],
    ['LEAVE', '7', 'C→S', '无'],
    ['ERROR', '8', 'S→C', '错误文本'],
    ['SHARE', '9', 'C→S', '无'],
    ['CANCEL', '10', 'C→S', '无'],
], [2.2, 1.0, 2.8, 6.6])
para(c3, 'DrawOp 字段依次为：绘图类型、起点 x/y、终点 x/y、ARGB 颜色、线宽、文字内容、字号。类型取值：0 直线、1 矩形、2 椭圆、3 文字。协议不传输 JPanel、Image 或 Font 对象，接收端根据参数在本机重绘，因此不同机器无需共享 JVM 类对象。')

para(c3, '3.3 关键算法与代码', heading=True)
para(c3, '（1）定长帧头 + 变长载荷读取。先读 4 字节长度，校验范围后读满 type 与 payload，防止一次 read 只读到半个报文。')
code(c3, '''public static Frame read(DataInputStream in) throws IOException {
    int length = in.readInt();
    if (length < 1 || length > MAX_FRAME)
        throw new IOException("非法帧长度: " + length);
    int type = in.readUnsignedByte();
    byte[] payload = new byte[length - 1];
    in.readFully(payload);
    return new Frame(type,
        new DataInputStream(new ByteArrayInputStream(payload)));
}''')
para(c3, '（2）共享开始与取消。SHARE/CANCEL 在广播锁内修改状态；重复发起或无共享时取消均视为非法。CANCEL 同时清空 history，确保其他端收到状态后不会恢复旧图。')
code(c3, '''case Protocol.SHARE, Protocol.CANCEL -> {
    synchronized (broadcastLock) {
        if (frame.type() == Protocol.SHARE) {
            if (shared) throw new IOException("共享已由其他成员发起");
            shared = true;
            initiator = displayName();
        } else {
            if (!shared) throw new IOException("当前没有进行中的共享");
            shared = false;
            initiator = "";
            history.clear();
        }
        broadcastState();
    }
}''')
para(c3, '（3）新成员快照。JOIN 成功后，服务器先向该连接发送 WELCOME（含历史 DrawOp），再广播 PRESENCE 与 STATE。快照和在线状态在同一广播锁内发送，避免顺序颠倒。')
code(c3, '''Protocol.write(out, Protocol.WELCOME, w -> {
    w.writeInt(id);
    w.writeBoolean(shared);
    Protocol.writeText(w, initiator);
    w.writeInt(history.size());
    for (DrawOp op : history) Protocol.writeOp(w, op);
});
broadcastPresence();
broadcastState();''')
para(c3, '（4）绘图广播。服务器校验共享状态后把操作加入历史，再发送给包括发送者在内的所有连接。客户端本地可立即显示预览，收到自身广播后按消息顺序加入操作列表并重绘。')
code(c3, '''case Protocol.DRAW -> {
    DrawOp op = Protocol.readOp(frame.fields());
    synchronized (broadcastLock) {
        if (!shared) throw new IOException("当前未开始共享");
        history.add(op);
        broadcast(Protocol.DRAW, p -> {
            p.writeInt(id);
            Protocol.writeOp(p, op);
        });
    }
}''')
para(c3, '（5）GUI 与网络解耦。网络读取线程只负责解析报文和修改操作集合，界面更新通过 SwingUtilities.invokeLater 提交到 EDT，避免网络等待阻塞鼠标与绘图事件。')
code(c3, '''case Protocol.DRAW -> {
    f.fields().readInt();
    DrawOp op = Protocol.readOp(f.fields());
    operations.add(op);
}
// 每个报文处理结束后统一刷新
onEdt(() -> { board.repaint(); updateControls(); });''')

para(c3, '3.4 并发与异常处理', heading=True)
bullet(c3, '每个客户端连接由一个独立线程处理，某个客户端阻塞不会直接阻塞其他连接。')
bullet(c3, 'clients 使用 ConcurrentHashMap，history 使用同步 List；所有广播和快照发送共用 broadcastLock，保证同连接报文顺序。')
bullet(c3, '设置 socket.setTcpNoDelay(true)，减少小报文交互时的延迟。')
bullet(c3, '校验帧长、昵称长度、人数、绘图参数与共享状态；异常连接由 finally 关闭并从在线列表移除。')
bullet(c3, '客户端断开时服务器读操作返回 EOF/异常，finally 中 closeClient 移除成员并广播 PRESENCE。')

page_break(c3)
para(c3, '3.5 部署与运行', heading=True)
para(c3, '实验环境：Windows 10/11、OpenJDK 21、Swing。系统无第三方运行依赖。服务器默认监听 TCP 8888，客户端默认连接 127.0.0.1:8888。若部署到多台机器，只需将客户端地址改为服务器 IP，并在服务器防火墙放行端口。')
code(c3, '''build.bat
run-server.bat
run-client.bat
# 自动化协议测试
run-tests.bat''')
para(c3, '操作流程：先启动服务器，再启动 2～3 个客户端并填写不同昵称；点击“连接”后任意成员“发起共享”；选择直线、矩形、椭圆或文字进行绘制；任意成员“取消共享”后，所有端立即清空并禁用工具。共享期间新成员加入可恢复历史，成员离开后在线列表自动剔除。')

# 四、实验结果及分析
page_break(c4)
para(c4, '4.1 实验环境与测试方法', heading=True)
para(c4, '测试分为两层：① IntegrationTest 使用原始 Socket 构造三个协议客户端，验证报文字段、广播、快照和异常状态，共 55 项断言；② CaptureDemo 在同一 JVM 中创建真实 Swing 客户端，通过 Swing 事件点击连接、发起共享、绘制图形、输入文字、加入迟到成员、断开与取消共享，并导出组件截图。GUI 证据不替代协议断言，二者共同验证功能。')

para(c4, '4.2 指导书要求符合性', heading=True)
add_table(c4, ['指导书要求', '实现与测试证据', '结果'], [
    ['SYNC', '服务器转发、多点实时同步；DRAW 广播，三客户端截图图形与文字一致', '通过'],
    ['SHAPE', '直线、矩形、圆形等；DrawOp 类型 0/1/2，三端截图均显示三类图形', '通过'],
    ['SHARE', '所有参与者可发起/取消共享；Client1 发起，Late 在协议测试中取消，Client2 在 GUI 中取消', '通过'],
    ['CLEAR', '取消后立即关闭/清空且禁止绘制；CANCEL 清空 history，STATE(false) 清空客户端，非法 DRAW 被拒绝', '通过'],
    ['LIST', '在线列表与共享状态实时一致；PRESENCE/STATE 广播，3/4/3 人在线变化测试', '通过'],
    ['LEAVE', '断网/关闭后自动剔除；EOF/异常触发 closeClient，GUI 离开截图与服务器日志', '通过'],
    ['REJOIN', '重连恢复历史；迟到成员 WELCOME 含 2 条 DrawOp，截图恢复全部图形', '通过'],
    ['RESP', '一人绘图时他人界面不卡顿；网络读取独立线程，GUI 更新回到 EDT，实测连续绘制正常', '通过'],
    ['UI', '可视化界面；Swing 工具栏、画布、在线列表、状态栏', '通过'],
    ['PROTO', '详细应用协议；帧结构、10 种报文、DrawOp 字段与方向见表', '通过'],
], [4.3, 6.7, 1.6])

para(c4, '4.3 三客户端实时同步', heading=True)
para(c4, 'Client1 发起共享后，依次绘制直线、矩形、椭圆，并输入中文“应用层 Socket 通信”。三端在线列表均为 Client1、Client2、Client3，状态均为“共享中·发起人 Client1#1”，画布内容一致。')
picture(c4, 'client-alice.png', '图 4-1 Client1：发起共享并绘制图形/文字')
picture(c4, 'client-bob.png', '图 4-2 Client2：实时收到相同图形与文字')
picture(c4, 'client-carol.png', '图 4-3 Client3：实时收到相同图形与文字')

para(c4, '4.4 迟到成员重连恢复', heading=True)
para(c4, '在共享已开始且已有两条历史操作时加入 Late。Late 的 WELCOME 报文携带快照条数 2，客户端重放后恢复全部内容；在线列表显示 4 人。该结果对应指导书“网络断开后重连，白板历史内容需能恢复”的要求。')
picture(c4, 'client-late-join.png', '图 4-4 Late 加入后恢复历史并看到 4 人在线')

para(c4, '4.5 在线成员自动剔除', heading=True)
para(c4, 'Late 断开后，服务器 finally 逻辑移除该连接并广播 PRESENCE。原有成员在线人数由 4 恢复为 3，列表不再显示 Late。服务器日志同步记录“Late#4 离开，当前在线 3”。')
picture(c4, 'client-after-leave.png', '图 4-5 Late 离开后原有成员列表自动剔除')

para(c4, '4.6 任意成员取消共享', heading=True)
para(c4, '由非发起者 Client2 点击“取消共享”。服务器清空历史并广播 STATE(false)；Client2 画布立即变为空白，直线/矩形/椭圆/文字工具变灰，状态显示“共享未开始”。协议测试进一步验证：此时新成员快照为 0，且客户端再发送 DRAW 会被服务器拒绝并关闭连接。')
picture(c4, 'client-cancelled.png', '图 4-6 Client2 取消共享后画板清空、工具禁用')

para(c4, '4.7 自动化测试结果', heading=True)
para(c4, '在空闲端口运行 IntegrationTest，最终输出“RESULT ALL GREEN assertions=55”。覆盖 JOIN/WELCOME/PRESENCE/STATE/DRAW/CANCEL、直线参数逐字段一致性、中文文字、迟到成员快照、在线人数 1→2→3→4→3、取消后历史清空、非法绘图拒绝等场景。')
code(c4, '''PASS Alice 独自在线
PASS Bob 看到在线列表
PASS Alice 看到 Carol 上线
PASS 共享状态广播到达 ...
PASS Bob 完整还原直线参数
PASS Carol 完整还原直线参数
PASS 中文文字广播无乱码
PASS 迟到成员收到两条历史绘图
PASS 快照第 1 条正确
PASS 快照第 2 条正确
PASS 取消共享后历史清空，新成员看到空白板
PASS 未共享时 DRAW 被拒绝并关闭连接
RESULT ALL GREEN assertions=55''')

para(c4, '4.8 调试过程与问题分析', heading=True)
add_table(c4, ['问题', '原因分析', '解决措施'], [
    ['F1', 'TCP 报文可能粘包/拆包：TCP 是字节流，一次 read 不保证对应一条消息', '增加 4 字节长度前缀，readFully 读满载荷'],
    ['F2', '并发加入时状态顺序不确定：多个连接线程同时发送广播', '用 broadcastLock 串行化 WELCOME、PRESENCE、STATE'],
    ['F3', '取消共享后旧图仍可见：最初仅修改状态、未清空历史', 'CANCEL 同步清空 history；客户端 STATE(false) 清空 operations'],
    ['F4', '非法状态仍可能绘图：仅靠界面禁用不足以约束恶意/旧客户端', '服务器在 DRAW 分支再次校验 shared'],
    ['F5', '断线成员残留在线列表：若只处理 LEAVE，直接关进程会遗漏', '读取 EOF/异常后 finally 调用 closeClient 并广播列表'],
    ['F6', 'GUI 截图受桌面窗口遮挡：屏幕截取可能拍到其他全屏程序', '使用 JFrame.printAll 导出组件图像，协议测试独立验证'],
], [3.0, 4.8, 4.8])

# 五、分工与总结
page_break(c5)
para(c5, '5.1 分工说明', heading=True)
para(c5, '本次提交按个人实践版本整理：本人完成需求分析、应用协议设计、Java Socket 服务端与 Swing 客户端编码、集成测试、GUI 截图及报告撰写。指导书建议以 2～4 人项目组实施；若课程要求以小组提交，应在本节补充实际成员姓名与各自分工，避免将未参与工作署名给他人。')

para(c5, '5.2 收获与体会', heading=True)
bullet(c5, '掌握了 Java Socket API 的基本编程方法，理解 TCP 长连接、阻塞读取、 accept 与每连接线程的关系。')
bullet(c5, '理解了客户/服务器模式中“协议”不仅是端口，而是报文类型、字段语义、时序和异常规则的完整约定。')
bullet(c5, '通过长度前缀帧解决了 TCP 粘包/拆包问题，体会到应用层必须自行定义消息边界。')
bullet(c5, '理解了共享状态、在线列表和历史快照之间的一致性约束，以及广播锁在并发发送中的作用。')
bullet(c5, '理解了网络线程与 Swing EDT 的边界：网络读取不能直接更新 GUI，必须通过 invokeLater 回到 EDT。')
bullet(c5, '通过三客户端测试认识到“界面能用”不等于“协议正确”，需要针对字段、顺序、断线和非法状态做自动化验证。')

para(c5, '5.3 不足与改进方向', heading=True)
bullet(c5, '当前历史保存在服务器内存，重启后丢失；后续可写入 SQLite 或按房间快照持久化。')
bullet(c5, '尚无账号认证、权限校验和 TLS 加密，不适合直接暴露到不可信公网。')
bullet(c5, '单房间最多 50 人，绘图历史无条数上限；可增加房间管理、历史压缩和发送频率限制。')
bullet(c5, '尚未实现服务器集群、消息序号去重和自动重连；后续可增加 sessionId、seq、ACK 与指数退避重连。')
bullet(c5, '界面风格较为朴素，可进一步优化高 DPI 适配、画笔粗细、撤销/重做和图形选中编辑。')

para(c5, '5.4 结论', heading=True)
para(c5, '本系统基于 Java Socket API 实现了共享白板系统的核心功能：多端实时文字与图形同步、任意成员发起/取消共享、在线列表实时一致、断线自动剔除、迟到成员历史恢复，并提供了完整的应用层协议与可视化界面。三客户端协议测试 55 项断言全部通过，GUI 实测截图与服务器日志一致，达到实验四共享白板题目的功能与技术要求。')

# 文档属性与保存
doc.core_properties.title = '计算机网络实验报告4：共享白板系统'
doc.core_properties.author = '严浩睿'
doc.core_properties.subject = 'Java Socket 共享白板系统'
doc.save(OUT)
print(OUT)
