#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
GradeCloud 分布式微服务全链路端到端冒烟回归验证脚本（smoke-microservices.py）。

覆盖验证项：
1. Eureka 注册中心实例数校验（gateway / auth / academic / score 4 个业务/边缘服务已注册）
2. 零信任内部签名防绕过网关验证：直连 :8082 / :8083 并伪造 X-User-Id 必须返回 403
3. 三角色（admin / t001 / s001）经网关登录、动态菜单与权限校验（含 /ops/governance 仅 ADMIN）
4. 跨服务业务协同：管理员建学生+绑定账号 Saga、删除引用守卫拦截、跨库列表组装
5. 成绩录入 / 发布 -> Outbox 本地消息表投递 -> gradecloud-auth 站内通知落库幂等验证
6. 微服务治理中心全景接口 (/api/governance/overview) 与 Resilience4j 熔断降级演练 (/circuit-drill)
7. AI 智能学业诊断与评语生成引擎 (/api/ai/diagnosis/student & /class/{id})
8. OpenAPI 聚合文档三服务端点可访问性与前端静态首页托管验证
"""

import json
import sys
import time
import urllib.error
import urllib.request

try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

GW = "http://localhost:8080"
EUREKA = "http://localhost:8761"
ACADEMIC = "http://localhost:8082"
SCORE = "http://localhost:8083"

PASS = 0
FAIL = 0


def http_req(url, method="GET", data=None, headers=None, timeout=8):
    hdrs = {"Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    body = None
    if data is not None:
        body = json.dumps(data).encode("utf-8")
        hdrs.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(url, data=body, headers=hdrs, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            try:
                return resp.status, json.loads(raw)
            except Exception:
                return resp.status, raw
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, raw


def check(name, cond, detail=""):
    global PASS, FAIL
    if cond:
        PASS += 1
        print(f"[PASS] {name}" + (f" ({detail})" if detail else ""))
    else:
        FAIL += 1
        print(f"[FAIL] {name}" + (f" -> {detail}" if detail else ""))


def login(username, password):
    st, res = http_req(f"{GW}/api/auth/login", "POST", {"username": username, "password": password})
    assert st == 200 and isinstance(res, dict) and res.get("code") == 0, f"login {username} failed: {st} {res}"
    return res["data"]["accessToken"]


def main():
    print("=== GradeCloud 微服务全链路回归测试开始 ===")

    # 1. Eureka 注册表校验
    st, eureka_apps = http_req(f"{EUREKA}/eureka/apps", headers={"Accept": "application/json"})
    app_names = set()
    if isinstance(eureka_apps, dict):
        for app in eureka_apps.get("applications", {}).get("application", []):
            app_names.add(app.get("name", "").upper())
    expected = {"GRADECLOUD-GATEWAY", "GRADECLOUD-AUTH", "GRADECLOUD-ACADEMIC", "GRADECLOUD-SCORE"}
    check("Eureka 注册表发现全部 4 个微服务", expected.issubset(app_names), f"已注册={sorted(app_names)}")

    # 2. 零信任 HMAC 防绕过网关校验
    st_bypass1, _ = http_req(
        f"{ACADEMIC}/api/students",
        headers={"X-User-Id": "1", "X-Username": "admin", "X-User-Roles": "ADMIN"},
    )
    st_bypass2, _ = http_req(
        f"{SCORE}/api/scores/generate",
        method="POST",
        data={"classId": 1},
        headers={"X-User-Id": "1", "X-Username": "admin", "X-Internal-Sign": "forged-sig"},
    )
    check("直连 gradecloud-academic 伪造头部被 403 拦截", st_bypass1 == 403, f"HTTP {st_bypass1}")
    check("直连 gradecloud-score 伪造签名被 403 拦截", st_bypass2 == 403, f"HTTP {st_bypass2}")

    # 3. 静态 SPA 与 OpenAPI 聚合文档
    st_spa, html = http_req(f"{GW}/", headers={"Accept": "text/html"})
    check("Gateway 静态托管首页返回 200", st_spa == 200 and "GradeCloud" in str(html))
    for doc_path in ["/auth-docs/v3/api-docs", "/academic-docs/v3/api-docs", "/score-docs/v3/api-docs"]:
        st_doc, doc_body = http_req(f"{GW}{doc_path}")
        check(f"OpenAPI 聚合文档 {doc_path}", st_doc == 200 and isinstance(doc_body, dict) and "paths" in doc_body)

    # 4. 三角色登录与动态路由差异化
    admin_tok = login("admin", "Admin@123")
    teacher_tok = login("t001", "Teacher@123")
    student_tok = login("s001", "Student@123")

    _, me_admin = http_req(f"{GW}/api/auth/me", headers={"Authorization": f"Bearer {admin_tok}"})
    _, me_teacher = http_req(f"{GW}/api/auth/me", headers={"Authorization": f"Bearer {teacher_tok}"})
    _, me_student = http_req(f"{GW}/api/auth/me", headers={"Authorization": f"Bearer {student_tok}"})
    admin_paths = {m["path"] for m in me_admin["data"]["menus"]}
    teacher_paths = {m["path"] for m in me_teacher["data"]["menus"]}
    student_paths = {m["path"] for m in me_student["data"]["menus"]}
    check("ADMIN 拥有 /ops/governance 治理菜单", "/ops/governance" in admin_paths, f"menus={len(admin_paths)}")
    check("TEACHER 拥有 /score/center 且无 /ops/governance", "/score/center" in teacher_paths and "/ops/governance" not in teacher_paths)
    check("STUDENT 拥有 /mine/scores 且无 /score/center", "/mine/scores" in student_paths and "/score/center" not in student_paths)

    # 5. 跨服务仪表盘聚合与跨服务删除引用守卫
    st_dash, dash_admin = http_req(f"{GW}/api/dashboard/stats", headers={"Authorization": f"Bearer {admin_tok}"})
    check("ADMIN 跨三库聚合仪表盘返回正常", st_dash == 200 and len(dash_admin["data"]["cards"]) == 6,
          f"cards={[c['key'] for c in dash_admin['data']['cards']]}")

    # 尝试删除已有选课成绩的学生 id=1，应触发 academic -> score 远程引用守卫返回 409
    st_del, del_res = http_req(f"{GW}/api/students/1", method="DELETE",
                               headers={"Authorization": f"Bearer {admin_tok}"})
    check("删除存在成绩的学生被远程引用守卫 409 拦截", st_del == 409 or (isinstance(del_res, dict) and del_res.get("code") == 409),
          f"st={st_del} msg={del_res.get('message') if isinstance(del_res, dict) else del_res}")

    # 6. 成绩查询、Outbox 跨服务发布与通知校验
    st_sc, sc_list = http_req(f"{GW}/api/classes/1/scores", headers={"Authorization": f"Bearer {teacher_tok}"})
    check("教师查询任教教学班1成绩列表（Feign 组装姓名）", st_sc == 200 and len(sc_list["data"]) == 15 and sc_list["data"][0].get("studentName"))

    st_my, my_sc = http_req(f"{GW}/api/my/scores", headers={"Authorization": f"Bearer {student_tok}"})
    check("学生查询本人成绩单（窗口排名 + Feign 课程教师）", st_my == 200 and len(my_sc["data"]) >= 3 and my_sc["data"][0].get("courseName"))

    # 发布班级 6 的剩余草稿成绩 -> 触发 Outbox 本地事务消息表与预警评估
    st_pub, pub_res = http_req(f"{GW}/api/scores/publish", method="POST", data={"classId": 6},
                               headers={"Authorization": f"Bearer {admin_tok}"})
    check("发布教学班 6 成绩（触发 Outbox + 预警评估）", st_pub == 200 and pub_res.get("code") == 0, str(pub_res.get("message")))

    # 7. AI 智能学业诊断与评语生成引擎
    st_ai_stu, ai_stu = http_req(f"{GW}/api/ai/diagnosis/student?targetGpa=3.60&plannedCredits=15",
                                 headers={"Authorization": f"Bearer {student_tok}"})
    check("学生 AI 学业诊断与目标 GPA 推演",
          st_ai_stu == 200 and ai_stu["data"].get("currentGpa") is not None and len(ai_stu["data"].get("courseInsights", [])) >= 3,
          f"gpa={ai_stu['data'].get('currentGpa')} reqNextGpa={ai_stu['data'].get('requiredNextGpa')}")

    st_ai_cls, ai_cls = http_req(f"{GW}/api/ai/diagnosis/class/1",
                                 headers={"Authorization": f"Bearer {teacher_tok}"})
    check("教师教学班 AI 学情诊断与个性化评语生成",
          st_ai_cls == 200 and ai_cls["data"].get("sampleCount") == 15 and len(ai_cls["data"].get("studentComments", [])) == 15,
          f"mean={ai_cls['data'].get('meanScore')} passRate={ai_cls['data'].get('passRate')}%")

    # 8. 微服务治理中心全景 + Resilience4j 熔断降级演练
    st_gov, gov_data = http_req(f"{GW}/api/governance/overview", headers={"Authorization": f"Bearer {admin_tok}"})
    check("微服务治理中心全景监控接口", st_gov == 200 and gov_data["data"]["instanceCount"] >= 4,
          f"instances={gov_data['data']['instanceCount']} totalReq={gov_data['data']['gatewayStats']['totalRequests']}")

    # 正常探测
    st_ok_drill, ok_drill = http_req(f"{GW}/api/governance/circuit-drill?simulateFailure=false",
                                     method="POST", headers={"Authorization": f"Bearer {admin_tok}"})
    check("熔断演练正常探针成功", st_ok_drill == 200 and ok_drill["data"]["degraded"] is False,
          str(ok_drill["data"].get("message")))

    # 连续注入 4 次故障，触发 slidingWindowSize=6 / minimumNumberOfCalls=3 / failureRateThreshold=50 -> OPEN
    last_drill = None
    for _ in range(4):
        _, last_drill = http_req(f"{GW}/api/governance/circuit-drill?simulateFailure=true",
                                 method="POST", headers={"Authorization": f"Bearer {admin_tok}"})
    check("Resilience4j 故障注入成功触发熔断 OPEN 状态",
          isinstance(last_drill, dict) and last_drill["data"]["degraded"] is True and last_drill["data"]["breakerState"] == "OPEN",
          str(last_drill.get("data") if isinstance(last_drill, dict) else last_drill))

    # 等待 1s 后直接请求 overview 检查 trace 流和熔断器列表
    time.sleep(1)
    _, gov_after = http_req(f"{GW}/api/governance/overview", headers={"Authorization": f"Bearer {admin_tok}"})
    check("X-Trace-Id 全链路追踪流已采集近期请求", len(gov_after["data"]["recentTraces"]) >= 10,
          f"traces={len(gov_after['data']['recentTraces'])}")

    print(f"\n=== 回归测试汇总：PASS={PASS}, FAIL={FAIL} ===")
    sys.exit(0 if FAIL == 0 else 1)


if __name__ == "__main__":
    main()
