/* 语法复查脚本：提取 JSP 内嵌 <script> 块（无 src），EL 表达式占位后用 node 解析校验 */
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const base = path.join(__dirname, 'webgrade', 'src', 'main', 'webapp');
const files = [
    'WEB-INF/views/my/score.jsp',
    'WEB-INF/views/dashboard/index.jsp',
    'WEB-INF/views/stats/bigscreen.jsp',
    'WEB-INF/views/stats/class.jsp',
    'WEB-INF/views/admin/metrics.jsp',
    'WEB-INF/views/score/edit.jsp',
    'WEB-INF/views/score/list.jsp',
    'WEB-INF/views/score/import.jsp',
    'WEB-INF/views/select/my.jsp',
    'WEB-INF/views/auth/login.jsp',
    'WEB-INF/views/rbac/role/list.jsp',
    'WEB-INF/views/rbac/user/list.jsp',
    'WEB-INF/views/rbac/audit/list.jsp',
    'WEB-INF/views/rbac/task/list.jsp',
    'WEB-INF/views/rbac/perm/list.jsp',
    'WEB-INF/views/student/list.jsp',
    'WEB-INF/views/profile/index.jsp',
    'WEB-INF/views/notifications/list.jsp',
    'WEB-INF/views/warnings/list.jsp',
    'WEB-INF/views/class/detail.jsp',
    'WEB-INF/views/class/list.jsp',
    'WEB-INF/views/course/list.jsp',
    'WEB-INF/views/teacher/list.jsp',
    'WEB-INF/views/rbac/res/list.jsp',
];

let fail = 0, blocks = 0;
for (const f of files) {
    const raw = fs.readFileSync(path.join(base, f), 'utf8');
    // 去 JSP 注释与标签，避免误提取
    const noComment = raw.replace(/<%--[\s\S]*?--%>/g, '');
    const re = /<script(?![^>]*\bsrc=)[^>]*>([\s\S]*?)<\/script>/gi;
    let m, i = 0;
    while ((m = re.exec(noComment)) !== null) {
        i++;
        let code = m[1];
        // EL 表达式 → 占位（数字/字符串两种占位，取宽松处理）
        code = code.replace(/\$\{[^}]*\}/g, '1');
        // JSP EL 引号内 ${ctx} 已被替换；ctxPath 由 footer 提供 → 注入桩
        code = 'var ctxPath = "/webgrade";\n' + code;
        try {
            new vm.Script(code, { filename: f + '#script' + i });
            blocks++;
        } catch (e) {
            fail++;
            console.log('FAIL ' + f + ' [script#' + i + '] ' + e.message);
        }
    }
    console.log('checked ' + f + ' : ' + i + ' inline script block(s)');
}

// app.js 直接语法检查
try {
    new vm.Script(fs.readFileSync(path.join(base, 'static/js/app.js'), 'utf8'), { filename: 'app.js' });
    console.log('checked static/js/app.js : OK');
} catch (e) {
    fail++;
    console.log('FAIL app.js ' + e.message);
}

// login.css 花括号配对检查
const css = fs.readFileSync(path.join(base, 'static/css/login.css'), 'utf8');
const open = (css.match(/{/g) || []).length, close = (css.match(/}/g) || []).length;
console.log('login.css braces: open=' + open + ' close=' + close + (open === close ? ' OK' : ' MISMATCH'));
if (open !== close) fail++;

console.log(fail === 0 ? 'ALL OK (' + blocks + ' inline blocks + app.js + css)' : 'FAILURES: ' + fail);
process.exit(fail === 0 ? 0 : 1);
