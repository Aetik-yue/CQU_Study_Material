from pathlib import Path
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn

BASE = Path(r'E:\严浩睿的珍藏学习资料\计算机网络\实验四')
TEMPLATE = BASE / 'template4.docx'
OUT = BASE / '计算机网络实验报告4-严浩睿-多人聊天系统.docx'
EVIDENCE = BASE / 'multi-chat' / 'evidence'


def font(run, size=10.5, bold=False, name='黑体'):
    run.font.name = name
    run._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), name)
    run.font.size = Pt(size); run.bold = bold


def para(cell, text='', heading=False, indent=True, align=None):
    p = cell.add_paragraph(); p.paragraph_format.space_after = Pt(4); p.paragraph_format.line_spacing = 1.25
    if indent and not heading: p.paragraph_format.first_line_indent = Pt(21)
    if align is not None: p.alignment = align
    font(p.add_run(text), 12 if heading else 10.5, heading); return p


def bullet(cell, text):
    p = para(cell, '• ' + text, indent=False); p.paragraph_format.left_indent = Pt(10); p.paragraph_format.first_line_indent = Pt(-10); return p


def page_break(cell): cell.add_paragraph().add_run().add_break(WD_BREAK.PAGE)


def shade(cell, fill):
    shd = OxmlElement('w:shd'); shd.set(qn('w:fill'), fill); cell._tc.get_or_add_tcPr().append(shd)


def add_table(cell, headers, rows, widths):
    t = cell.add_table(rows=1, cols=len(headers)); t.autofit = False; t.alignment = WD_TABLE_ALIGNMENT.CENTER
    tblw = t._tbl.tblPr.find(qn('w:tblW')); tblw.set(qn('w:type'), 'dxa'); tblw.set(qn('w:w'), str(round(sum(widths)*567)))
    borders = OxmlElement('w:tblBorders')
    for edge in ('top','left','bottom','right','insideH','insideV'):
        el = OxmlElement('w:'+edge); el.set(qn('w:val'),'single'); el.set(qn('w:sz'),'4'); el.set(qn('w:color'),'808080'); borders.append(el)
    t._tbl.tblPr.append(borders)
    for i,h in enumerate(headers):
        c=t.rows[0].cells[i]; c.text=''; font(c.paragraphs[0].add_run(h),9.5,True); c.paragraphs[0].alignment=WD_ALIGN_PARAGRAPH.CENTER; shade(c,'E8EDF3')
    for row in rows:
        cells=t.add_row().cells
        for i,value in enumerate(row):
            cells[i].text=''; p=cells[i].paragraphs[0]; p.paragraph_format.space_after=Pt(2); p.paragraph_format.line_spacing=1.1
            font(p.add_run(str(value)),9.5); cells[i].vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
    for i,w in enumerate(widths): t.columns[i].width=Cm(w)
    for row in t.rows:
        trpr=row._tr.get_or_add_trPr(); cant=OxmlElement('w:cantSplit'); trpr.append(cant)
        for i,w in enumerate(widths): row.cells[i].width=Cm(w)
    return t


def code(cell, text):
    for line in text.strip('\n').splitlines():
        p=cell.add_paragraph(); p.paragraph_format.space_after=Pt(0); p.paragraph_format.line_spacing=1.0; p.paragraph_format.left_indent=Pt(6)
        font(p.add_run(line if line else ' '),8.5,name='Consolas')
    para(cell,'')


def picture(cell, filename, caption, width=11.5):
    p=cell.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(6); p.paragraph_format.space_after=Pt(2)
    p.add_run().add_picture(str(EVIDENCE/filename),width=Cm(width))
    cp=cell.add_paragraph(); cp.alignment=WD_ALIGN_PARAGRAPH.CENTER; cp.paragraph_format.space_after=Pt(8); font(cp.add_run(caption),9,name='宋体')


def decimal_numbering(doc, cells):
    root=doc.part.numbering_part.element
    next_a=max([int(e.get(qn('w:abstractNumId'))) for e in root.findall(qn('w:abstractNum'))]+[0])+1
    next_n=max([int(e.get(qn('w:numId'))) for e in root.findall(qn('w:num'))]+[0])+1
    for cell in cells:
        a=OxmlElement('w:abstractNum'); a.set(qn('w:abstractNumId'),str(next_a))
        m=OxmlElement('w:multiLevelType'); m.set(qn('w:val'),'singleLevel'); a.append(m)
        lvl=OxmlElement('w:lvl'); lvl.set(qn('w:ilvl'),'0')
        for tag,val in [('start','1'),('numFmt','decimal'),('lvlText','%1.'),('suff','tab'),('lvlJc','left')]:
            e=OxmlElement('w:'+tag); e.set(qn('w:val'),val); lvl.append(e)
        ppr=OxmlElement('w:pPr'); tabs=OxmlElement('w:tabs'); tab=OxmlElement('w:tab'); tab.set(qn('w:val'),'num'); tab.set(qn('w:pos'),'420'); tabs.append(tab); ppr.append(tabs)
        ind=OxmlElement('w:ind'); ind.set(qn('w:left'),'420'); ind.set(qn('w:hanging'),'420'); ppr.append(ind); lvl.append(ppr); a.append(lvl)
        first=root.find(qn('w:num')); first.addprevious(a) if first is not None else root.append(a)
        num=OxmlElement('w:num'); num.set(qn('w:numId'),str(next_n)); aid=OxmlElement('w:abstractNumId'); aid.set(qn('w:val'),str(next_a)); num.append(aid)
        ov=OxmlElement('w:lvlOverride'); ov.set(qn('w:ilvl'),'0'); so=OxmlElement('w:startOverride'); so.set(qn('w:val'),'1'); ov.append(so); num.append(ov); root.append(num)
        for i,p in enumerate(cell.paragraphs):
            if i==0 or not p.text.strip(): continue
            ppr=p._p.get_or_add_pPr(); old=ppr.find(qn('w:numPr'))
            if old is None:
                for r in p.runs: font(r,10.5)
                continue
            ppr.remove(old); np=OxmlElement('w:numPr'); il=OxmlElement('w:ilvl'); il.set(qn('w:val'),'0'); np.append(il); ni=OxmlElement('w:numId'); ni.set(qn('w:val'),str(next_n)); np.append(ni); ppr.append(np)
            for r in p.runs: font(r,10.5)
        next_a+=1; next_n+=1


doc=Document(TEMPLATE); table=doc.tables[0]; decimal_numbering(doc,[table.cell(5,0),table.cell(6,0)])
table.cell(0,6).text='严浩睿'; [font(r,10.5) for r in table.cell(0,6).paragraphs[0].runs]
table.cell(1,1).text='多人聊天系统'; [font(r,10.5) for r in table.cell(1,1).paragraphs[0].runs]
table.cell(3,4).text='□验证性  ☑设计性  □综合性'; [font(r,10.5) for r in table.cell(3,4).paragraphs[0].runs]
c3,c4,c5=table.cell(7,0),table.cell(8,0),table.cell(9,0)
for c in (c3,c4,c5): c.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.TOP

para(c3,'3.1 系统总体设计',heading=True)
para(c3,'本系统采用客户/服务器（C/S）结构，实现“多人聊天系统”选题。服务器维护在线成员表和文件传输会话，按客户端显式选择的目标 ID 转发文字、图片和文件；客户端提供在线列表、聊天记录、文字输入、图片/文件选择及进度显示。传输层使用 TCP 长连接，应用层自定义长度前缀帧协议。')
add_table(c3,['模块','职责','关键技术'],[
 ['Protocol','帧封装、UTF 文本、目标列表、文件分块编解码','帧长 4 字节；DataInput / DataOutput'],
 ['ChatServer','在线管理、私聊/群聊路由、传输会话、日志','ServerSocket、每连接一线程、ConcurrentHashMap'],
 ['ChatClient','Swing 界面、消息显示、文件收发、进度','JTextPane、EDT、ProgressMonitor、SHA-256'],
 ['Test','协议集成测试与 GUI 证据采集','原始 Socket、Swing 事件、组件截图'],
],[3.0,4.8,4.8])
para(c3,'通信关系：客户端 A ──TEXT/FILE_*（目标 ID 列表）──▶ 服务器 ──DELIVER_*──▶ 客户端 B、C……。服务器不会把私聊或群聊报文发送给目标列表之外的成员，从协议层面保证“不用全员广播冒充群聊”。')

para(c3,'3.2 应用层协议设计',heading=True)
para(c3,'每帧结构为“4 字节大端帧长度 + 1 字节类型 + 变长字段”，最大帧 1 MiB。文字使用 writeUTF/readUTF；文件按 64 KiB 分块，每块包含序号和长度。目标列表在客户端报文头中显式给出，服务器在 FILE_HEADER 时校验目标在线状态并绑定传输会话。')
add_table(c3,['类型','值','方向','主要字段'],[
 ['JOIN','1','C→S','昵称'],['WELCOME','2','S→C','客户端 ID'],['PRESENCE','3','S→C','人数、（ID、昵称）×N'],['ERROR','4','S→C','错误文本'],
 ['TEXT','5','C→S','目标数、目标 ID、文字'],['FILE_HEADER','6','C→S','transferId、目标、类型、文件名、长度、分块数、SHA-256'],
 ['FILE_CHUNK','7','C→S','transferId、序号、分块字节'],['FILE_END','8','C→S','transferId'],['LEAVE','9','C→S','无'],
 ['DELIVER_TEXT','10','S→C','发送者 ID/昵称、文字'],['DELIVER_FILE_HEADER','11','S→C','发送者、transferId、文件元数据'],
 ['DELIVER_FILE_CHUNK','12','S→C','transferId、序号、分块字节'],['DELIVER_FILE_END','13','S→C','transferId'],
],[3.6,1.0,2.6,5.4])

para(c3,'3.3 关键算法与代码',heading=True)
para(c3,'（1）定长帧头读取。先读 4 字节长度并校验，再读满类型与载荷，避免 TCP 粘包/拆包。')
code(c3,'''public static Frame read(DataInputStream in) throws IOException {
    int length = in.readInt();
    if (length < 1 || length > MAX_FRAME)
        throw new IOException("非法帧长度: " + length);
    int type = in.readUnsignedByte();
    byte[] payload = new byte[length - 1];
    in.readFully(payload);
    return new Frame(type,
        new DataInputStream(new ByteArrayInputStream(payload)));
}''')
para(c3,'（2）显式目标路由。TEXT 和 FILE_HEADER 都先读取目标 ID 列表并校验在线状态，随后只向这些 ID 写入 DELIVER 报文。')
code(c3,'''case Protocol.TEXT -> {
    List<Integer> targets = Protocol.targets(frame.fields());
    String message = Protocol.text(frame.fields());
    requireTargets(targets);
    route(Protocol.DELIVER_TEXT, targets, out -> {
        out.writeInt(id);
        Protocol.text(out, displayName());
        Protocol.text(out, message);
    });
}''')
para(c3,'（3）文件头校验与传输会话。服务器检查文件大小、分块数、SHA-256 格式和目标在线状态，并把 transferId 与发送者、目标列表绑定。')
code(c3,'''if (size < 0 || size > Protocol.MAX_FILE_SIZE)
    throw new IOException("文件大小超限");
if (chunks != (int) ((size + CHUNK_SIZE - 1) / CHUNK_SIZE))
    throw new IOException("分块数不匹配");
if (!sha.matches("[0-9a-fA-F]{64}"))
    throw new IOException("SHA-256 非法");
Transfer transfer = new Transfer(id, List.copyOf(targets),
    kind, filename, size, chunks, sha);
transfers.put(transferId, transfer);''')
para(c3,'（4）文件分块发送与进度。发送线程每次读取最多 64 KiB，写入一个完整 FILE_CHUNK 帧，并按累计字节更新 ProgressMonitor。')
code(c3,'''while ((read = in.read(buffer)) != -1) {
    byte[] data = Arrays.copyOf(buffer, read);
    final int currentSeq = seq;
    write(writer, Protocol.FILE_CHUNK, p -> {
        Protocol.text(p, transferId);
        p.writeInt(currentSeq);
        Protocol.bytes(p, data);
    });
    sent += read; seq++;
    onEdt(() -> updateMonitor(currentMonitor, (int) sent));
}''')
para(c3,'（5）接收完整性校验。接收端按序号写入 .part 文件并累计 SHA-256，FILE_END 后校验摘要，成功才改为正式文件名；图片随后在聊天记录中显示缩略图。')
code(c3,'''receive.out.write(data);
receive.digest.update(data);
receive.received += data.length;
if (seq != receive.nextSeq)
    throw new IOException("分块顺序错误");
receive.nextSeq++;
// FILE_END：
String actual = hex(receive.digest.digest());
if (!actual.equalsIgnoreCase(receive.sha))
    throw new IOException("文件 SHA-256 校验失败");
Files.move(receive.part, target, REPLACE_EXISTING);''')

para(c3,'3.4 并发、界面与异常处理',heading=True)
bullet(c3,'每个客户端连接由独立线程读取；文件发送由独立后台线程执行，GUI 事件与网络等待分离。')
bullet(c3,'所有 DataOutputStream 写入使用同一锁，防止文字与文件分块在 socket 上交错。')
bullet(c3,'Swing 组件只在 EDT 更新；ProgressMonitor 显示发送和接收百分比，不阻塞聊天窗口。')
bullet(c3,'客户端直接关闭进程时，服务器读取 EOF/异常，finally 中移除成员并广播 PRESENCE。')
bullet(c3,'接收目录按 client-ID 分目录，避免同一机器多个客户端同时接收同一文件名时互相冲突。')

page_break(c3)
para(c3,'3.5 部署与运行',heading=True)
para(c3,'实验环境：Windows、OpenJDK 21、Swing，无第三方运行依赖。服务器默认监听 TCP 8889。跨机器时修改客户端连接 IP 并放行端口。')
code(c3,'''build.bat
run-server.bat
run-client.bat
# 自动化测试
run-tests.bat''')
para(c3,'操作流程：启动服务器和至少三个客户端；在线列表选择 1 人发私聊，选择 2 人及以上发群聊；点击“发送图片”或“发送文件”观察进度；关闭任一客户端后，其他端在线列表自动剔除。')

page_break(c4)
para(c4,'4.1 实验环境与测试方法',heading=True)
para(c4,'测试分为协议与 GUI 两层：IntegrationChatTest 使用原始 Socket 构造 Alice、Bob、Carol 三个客户端，验证目标路由、在线列表、文件分块和摘要；CaptureChatDemo 创建真实 Swing 窗口，执行私聊、群聊、图片、4 MiB 文件发送、进度显示和断线操作，并导出组件截图。')
para(c4,'4.2 指导书要求符合性',heading=True)
add_table(c4,['项目','实现与证据','结果'],[
 ['RELAY','服务器转发文字、图片、文件；三端截图与路由日志','通过'],
 ['PROGRESS','64 KiB 分块，发送/接收 ProgressMonitor 显示百分比','通过'],
 ['ONLINE','PRESENCE 实时广播；关闭 Carol 后列表 3→2','通过'],
 ['PRIVATE','TEXT 目标仅 Bob；Carol 超时未收到','通过'],
 ['GROUP','目标 Bob+Carol；两人均收到，非全员广播','通过'],
 ['FILE','200000 字节重组逐字节一致，SHA-256 通过','通过'],
 ['IMAGE','接收后校验并显示图片缩略图','通过'],
 ['UI','Swing 在线列表、聊天记录、输入区、进度窗口','通过'],
 ['PROTO','13 种报文、目标列表、分块与摘要字段完整','通过'],
],[3.0,8.0,1.6])

para(c4,'4.3 私聊与群聊实测',heading=True)
para(c4,'Alice 只选择 Bob 发送“Alice 发给 Bob 的私聊”，Bob 收到而 Carol 未收到；随后 Alice 同时选择 Bob 与 Carol 发送群聊，两人均收到。该结果证明服务器按显式目标 ID 路由，而非向全体成员广播。')
picture(c4,'chat-alice.png','图 4-1 Alice：私聊、群聊与文件发送记录')
picture(c4,'chat-bob.png','图 4-2 Bob：收到私聊、群聊、图片与文件')
picture(c4,'chat-carol.png','图 4-3 Carol：收到群聊、图片与文件')

para(c4,'4.4 文件传输与进度',heading=True)
para(c4,'发送 4 MiB 的 sample-file.bin 时，客户端弹出进度窗口并显示 26%；传输在后台线程进行，聊天主窗口仍可响应。接收端按 client-ID 目录保存文件，完成 SHA-256 校验后显示保存路径。')
picture(c4,'transfer-progress.png','图 4-4 4 MiB 文件发送至 26% 的真实进度窗口',width=8.0)

para(c4,'4.5 断线自动剔除',heading=True)
para(c4,'Carol 直接断开后，服务器读取 EOF 并调用 closeClient，广播新的 PRESENCE。Alice 的在线人数由 3 变为 2，列表不再显示 Carol。')
picture(c4,'chat-after-leave.png','图 4-5 Carol 断线后在线列表自动剔除')

para(c4,'4.6 自动化测试结果',heading=True)
para(c4,'IntegrationChatTest 最终输出“RESULT ALL GREEN assertions=50”。覆盖 JOIN/WELCOME/PRESENCE、私聊隔离、显式群聊、文件头字段、4 个分块、文件结束、200000 字节重组、SHA-256 与断线剔除。')
code(c4,'''PASS Bob 收到私聊文字
PASS Carol 未收到 Alice 的私聊（非全员广播）
PASS Bob 收到群聊文字
PASS Carol 收到群聊文字
PASS 文件长度正确
PASS 分块数正确
PASS SHA-256 正确
PASS Carol 未收到发给 Bob 的文件头
PASS 分块序号正确 0 / 1 / 2 / 3
PASS 200000 字节文件分块重组逐字节一致
PASS 接收文件 SHA-256 校验通过
PASS Carol 断线后 Alice 在线列表剔除
PASS Carol 断线后 Bob 在线列表剔除
RESULT ALL GREEN assertions=50''')

para(c4,'4.7 调试过程与问题分析',heading=True)
add_table(c4,['问题','原因分析','解决措施'],[
 ['F1','TCP 字节流导致报文边界不确定','增加 4 字节长度前缀，readFully 读满载荷'],
 ['F2','同机多客户端接收同一文件名时 .part 冲突','按 client-ID 建立独立接收目录'],
 ['F3','进度条变化但百分比文字一直为 0%','每次更新同时 setNote(percent + "%")'],
 ['F4','断开时异步 LEAVE 与 close 竞争导致异常','直接关闭 socket，由服务器 EOF/异常统一清理'],
 ['F5','慢接收端可能造成服务器写阻塞','独立读取线程持续收包；发送分块与界面更新分离'],
 ['F6','仅界面禁用不能保证私聊隔离','服务器强制读取目标 ID 并只路由到目标连接'],
],[2.0,5.2,5.4])

page_break(c5)
para(c5,'5.1 分工说明',heading=True)
para(c5,'本次提交按个人实践版本整理：本人完成需求分析、应用协议设计、Java Socket 服务端与 Swing 客户端编码、集成测试、GUI 截图及报告撰写。指导书建议 2～4 人项目组实施；若课程要求以小组提交，应补充实际成员姓名与各自分工。')
para(c5,'5.2 收获与体会',heading=True)
bullet(c5,'掌握 Java Socket API、TCP 长连接、阻塞读写与每连接线程的基本编程方法。')
bullet(c5,'理解应用层协议必须定义报文类型、字段语义、目标路由、时序与异常规则。')
bullet(c5,'通过长度前缀帧解决 TCP 粘包/拆包，通过写锁防止多线程报文交错。')
bullet(c5,'理解私聊与群聊的本质是显式目标路由，而不是向全体成员广播。')
bullet(c5,'掌握文件分块、序号、SHA-256 校验、断点会话和进度显示的基本设计。')
bullet(c5,'理解网络线程与 Swing EDT 的边界，文件传输不能阻塞界面。')
para(c5,'5.3 不足与改进方向',heading=True)
bullet(c5,'当前历史消息与在线状态仅在内存中，服务器重启后丢失；可增加数据库持久化。')
bullet(c5,'尚无账号认证、TLS 加密和内容审核，不适合直接暴露到不可信公网。')
bullet(c5,'尚未实现离线消息、已读回执、断点续传和发送取消确认。')
bullet(c5,'单房间最多 50 人，可进一步增加房间管理、限流和消息序号去重。')
bullet(c5,'界面较为朴素，可优化消息气泡、表情、附件拖拽和高 DPI 适配。')
para(c5,'5.4 结论',heading=True)
para(c5,'本系统基于 Java Socket API 实现了多人聊天核心功能：文字/图片/文件转发、私聊与群聊、传输进度、在线列表实时更新、断线剔除和 SHA-256 校验。50 项协议断言全部通过，GUI 与日志一致，达到实验要求。')

for p in c5.paragraphs:
    p.paragraph_format.space_after=Pt(2)
doc.core_properties.title='计算机网络实验报告4：多人聊天系统'; doc.core_properties.author='严浩睿'; doc.core_properties.subject='Java Socket 多人聊天系统'
for p in doc.paragraphs:
    if not p.text.strip():
        p.paragraph_format.space_before=Pt(0); p.paragraph_format.space_after=Pt(0); p.paragraph_format.line_spacing=1.0
        if not p.runs: p.add_run('')
        for r in p.runs: font(r,1)
doc.save(OUT); print(OUT)
