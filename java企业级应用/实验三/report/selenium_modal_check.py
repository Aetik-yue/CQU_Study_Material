# -*- coding: utf-8 -*-
"""回归：列表页 Modal 反复打开后不得残留 backdrop（卡死根因）。
断言：每次打开 backdrop 恰好 1 个；关闭后 0 个且 body 无 modal-open。"""
import io
import os
import sys
import time

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.edge.options import Options
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

BASE = os.path.dirname(os.path.abspath(__file__))
URL = "http://localhost:8080/webgrade"

STATE_JS = """
return {
  backdrops: document.querySelectorAll('.modal-backdrop').length,
  modalOpen: document.body.classList.contains('modal-open'),
  openModals: document.querySelectorAll('.modal.show').length
};
"""


def login(d, u, p):
    for attempt in range(1, 5):
        d.get(URL + "/login")
        WebDriverWait(d, 12).until(EC.presence_of_element_located((By.CSS_SELECTOR, "body")))
        time.sleep(0.6)
        d.find_element(By.NAME, "username").clear()
        d.find_element(By.NAME, "username").send_keys(u)
        d.find_element(By.NAME, "password").clear()
        d.find_element(By.NAME, "password").send_keys(p)
        cap = os.path.join(BASE, "_captcha.png")
        d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(cap)
        import ddddocr
        with open(cap, "rb") as f:
            code = ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
        print("captcha(%d):" % attempt, code)
        d.find_element(By.NAME, "captcha").send_keys(code)
        d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
        time.sleep(1.8)
        if "/dashboard" in d.current_url:
            print("login ok:", u)
            return
        print("  retry: OCR 未通过，换一张验证码")
    raise AssertionError("login failed after retries: " + d.current_url)


def state(d):
    return d.execute_script(STATE_JS)


def close_modal(d):
    """点 modal-footer 的取消按钮（data-bs-dismiss），等遮罩消失；失败回退 ESC。"""
    from selenium.webdriver.common.keys import Keys
    try:
        d.find_element(By.CSS_SELECTOR, ".modal.show .modal-footer .btn-secondary").click()
        WebDriverWait(d, 5).until(lambda x: state(x)["backdrops"] == 0)
    except Exception:
        # 点击被遮挡时用 ESC（用户同样可用的关闭方式）
        d.find_element(By.CSS_SELECTOR, "body").send_keys(Keys.ESCAPE)
        WebDriverWait(d, 5).until(lambda x: state(x)["backdrops"] == 0)


def ensure_clean(d):
    """进入页面前清掉任何已展开的弹窗，保证每页从干净状态开始。"""
    from selenium.webdriver.common.keys import Keys
    st = state(d)
    if st["backdrops"] > 0 or st["openModals"] > 0:
        print("  清理残留弹窗: %s" % st)
        d.find_element(By.CSS_SELECTOR, "body").send_keys(Keys.ESCAPE)
        time.sleep(0.8)


def check_page(d, path, add_label, edit_label, tag):
    """一轮：声明式新增→取消，编辑→取消，再编辑→取消(关键回归)，新增→取消。"""
    d.get(URL + path)
    time.sleep(1.0)
    fails = []

    # 1) 声明式新增打开
    d.find_element(By.XPATH, "//button[contains(.,'%s')]" % add_label).click()
    time.sleep(0.8)
    st = state(d)
    print("%s 新增打开: %s" % (tag, st))
    if st["backdrops"] != 1:
        fails.append("%s 新增打开 backdrop=%d (期望1)" % (tag, st["backdrops"]))
    close_modal(d)

    # 2) 编辑（JS 打开）
    d.find_element(By.XPATH, "//button[contains(.,'%s')]" % edit_label).click()
    time.sleep(0.8)
    st = state(d)
    print("%s 编辑打开: %s" % (tag, st))
    if st["backdrops"] != 1:
        fails.append("%s 编辑打开 backdrop=%d (期望1)" % (tag, st["backdrops"]))
    close_modal(d)

    # 3) 关键回归：再次编辑（历史 bug 在此累积第 2 个遮罩）
    d.find_elements(By.XPATH, "//button[contains(.,'%s')]" % edit_label)[0].click()
    time.sleep(0.8)
    st = state(d)
    print("%s 二次编辑: %s" % (tag, st))
    if st["backdrops"] != 1:
        fails.append("%s 二次编辑 backdrop=%d (期望1, 复现原bug)" % (tag, st["backdrops"]))
    close_modal(d)
    st = state(d)
    if st["backdrops"] != 0 or st["modalOpen"]:
        fails.append("%s 关闭后残留 backdrop=%d modalOpen=%s" % (tag, st["backdrops"], st["modalOpen"]))

    # 4) 关闭后页面必须可点：点侧栏其它菜单可正常跳转
    d.get(URL + path)
    time.sleep(0.8)
    try:
        d.find_element(By.CSS_SELECTOR, ".wg-menu a[href*='%s']" % ("/classes" if "student" in path else "/students")).click()
        time.sleep(1.0)
        if d.current_url.rstrip("/").endswith(path.rstrip("/")):
            fails.append("%s 关闭后导航未生效" % tag)
    except Exception as e:
        fails.append("%s 关闭后导航失败: %s" % (tag, str(e)[:60]))
    return fails


def main():
    o = Options()
    o.add_argument("--start-maximized")
    o.add_argument("--log-level=3")
    o.add_experimental_option("excludeSwitches", ["enable-logging"])
    d = webdriver.Edge(options=o)
    d.set_window_size(1366, 850)
    all_fails = []
    try:
        login(d, "admin", "Admin@123")
        all_fails += check_page(d, "/students", "新增学生", "编辑", "students")
        all_fails += check_page(d, "/classes", "新增教学班", "编辑", "classes")
        all_fails += check_page(d, "/teachers", "新增教师", "编辑", "teachers")
        all_fails += check_page(d, "/courses", "新增课程", "编辑", "courses")
        d.get(URL + "/admin/users")
        time.sleep(1.0)
        d.find_elements(By.XPATH, "//button[contains(.,'分配角色')]")[0].click()
        time.sleep(0.8)
        st = state(d)
        print("users 分配角色: %s" % st)
        if st["backdrops"] != 1:
            all_fails.append("users 分配角色 backdrop=%d (期望1)" % st["backdrops"])
        close_modal(d)
        d.find_elements(By.XPATH, "//button[contains(.,'分配角色')]")[0].click()
        time.sleep(0.8)
        st = state(d)
        print("users 二次分配角色: %s" % st)
        if st["backdrops"] != 1:
            all_fails.append("users 二次分配角色 backdrop=%d (期望1)" % st["backdrops"])
        close_modal(d)
    finally:
        d.quit()

    print("=" * 50)
    if all_fails:
        print("FAILED %d:" % len(all_fails))
        for f in all_fails:
            print("  -", f)
        sys.exit(1)
    print("ALL MODAL CHECKS PASSED")


if __name__ == "__main__":
    main()
