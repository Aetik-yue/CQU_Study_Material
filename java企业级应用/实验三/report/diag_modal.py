# -*- coding: utf-8 -*-
"""诊断：为什么 backdrop 盖住 modal（z-index / 层叠上下文取证）。"""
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

DIAG_JS = r"""
var m = document.querySelector('.modal.show');
var b = document.querySelector('.modal-backdrop');
function info(el, tag) {
  if (!el) return tag + ': null';
  var cs = getComputedStyle(el);
  var out = {
    tag: tag,
    zIndex: cs.zIndex,
    position: cs.position,
    parent: el.parentElement ? el.parentElement.tagName + '.' + (el.parentElement.className || '') : 'none'
  };
  // 沿祖先链找会创建层叠上下文的元素
  var chain = [];
  var p = el.parentElement;
  while (p && p !== document.documentElement) {
    var ps = getComputedStyle(p);
    if (ps.transform !== 'none' || ps.filter !== 'none' || ps.perspective !== 'none'
        || ps.contain === 'layout' || ps.contain === 'paint' || ps.contain === 'strict'
        || ps.willChange.indexOf('transform') >= 0
        || (ps.position !== 'static' && ps.zIndex !== 'auto')
        || (ps.opacity !== '1')) {
      chain.push(p.tagName + '.' + (p.className || '').toString().split(' ')[0]
        + '[z=' + ps.zIndex + ',pos=' + ps.position + ',tf=' + ps.transform.slice(0, 18)
        + ',op=' + ps.opacity + ',anim=' + ps.animationName + ']');
    }
    p = p.parentElement;
  }
  out.stackingAncestors = chain;
  return out;
}
return [info(m, 'MODAL'), info(b, 'BACKDROP')];
"""


def main():
    o = Options()
    o.add_argument("--start-maximized")
    o.add_argument("--log-level=3")
    o.add_experimental_option("excludeSwitches", ["enable-logging"])
    d = webdriver.Edge(options=o)
    d.set_window_size(1366, 850)
    try:
        d.get(URL + "/login")
        WebDriverWait(d, 12).until(EC.presence_of_element_located((By.CSS_SELECTOR, "body")))
        time.sleep(0.6)
        for attempt in range(4):
            d.find_element(By.NAME, "username").clear()
            d.find_element(By.NAME, "username").send_keys("admin")
            d.find_element(By.NAME, "password").clear()
            d.find_element(By.NAME, "password").send_keys("Admin@123")
            cap = os.path.join(BASE, "_captcha.png")
            d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(cap)
            import ddddocr
            with open(cap, "rb") as f:
                code = ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
            print("captcha:", code)
            d.find_element(By.NAME, "captcha").clear()
            d.find_element(By.NAME, "captcha").send_keys(code)
            d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
            time.sleep(1.8)
            if "/dashboard" in d.current_url:
                break
            d.get(URL + "/login")
            time.sleep(0.6)
        assert "/dashboard" in d.current_url, d.current_url

        d.get(URL + "/students")
        time.sleep(1.0)
        print("script order:", d.execute_script(
            "return Array.from(document.scripts).map(s=>s.src.split('/').pop()||'inline');"))
        d.find_element(By.XPATH, "//button[contains(.,'新增学生')]").click()
        time.sleep(0.8)
        for row in d.execute_script(DIAG_JS):
            print("=" * 30)
            for k, v in row.items():
                print("  %s: %s" % (k, v))
        print("MODAL in .wg-content?", d.execute_script(
            "return !!document.querySelector('.wg-content .modal');"))
    finally:
        d.quit()


if __name__ == "__main__":
    main()
