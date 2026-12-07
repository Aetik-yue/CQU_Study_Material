import os
import subprocess
import sys
import time
import urllib.request

ROOT = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(ROOT))
MYSQL_EXE = r"C:\Users\yanha\.tools\mysql-8.4.11-winx64\bin\mysqld.exe"
MYSQL_INI = r"C:\Users\yanha\.tools\mysql-8.4.11-winx64\my.ini"
MYSQL_CLI = r"C:\Users\yanha\.tools\mysql-8.4.11-winx64\bin\mysql.exe"
INIT_SQL = os.path.join(REPO, "期末软件设计", "sql", "init-databases.sql")
LOGS = os.path.join(ROOT, "logs")
os.makedirs(LOGS, exist_ok=True)


def port_up(url):
    try:
        with urllib.request.urlopen(url, timeout=2) as r:
            return r.status == 200
    except Exception:
        return False


def main():
    procs = []
    # 1. Start MySQL
    mysql_proc = subprocess.Popen([MYSQL_EXE, f"--defaults-file={MYSQL_INI}"],
                                  stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    procs.append(mysql_proc)
    time.sleep(3)
    with open(INIT_SQL, "rb") as f:
        subprocess.run([MYSQL_CLI, "-u", "root", "-proot"], stdin=f, check=True)
    print("[OK] MySQL ready and 3 databases initialized.", flush=True)

    env = os.environ.copy()
    if "--no-captcha" in sys.argv:
        env["CAPTCHA_ENABLED"] = "false"

    def start_svc(name, jar_rel, mem="384m"):
        jar = os.path.join(ROOT, jar_rel)
        logf = open(os.path.join(LOGS, f"{name}-console.log"), "wb")
        p = subprocess.Popen(["java", f"-Xmx{mem}", "-jar", jar],
                             cwd=ROOT, env=env, stdout=logf, stderr=subprocess.STDOUT)
        procs.append(p)
        return p

    start_svc("registry", r"gradecloud-registry\target\gradecloud-registry.jar", "256m")
    for _ in range(45):
        if port_up("http://127.0.0.1:8761/actuator/health"):
            break
        time.sleep(1)
    else:
        print("[ERROR] registry failed to start", flush=True)
        sys.exit(1)
    print("[OK] gradecloud-registry :8761 UP", flush=True)

    start_svc("auth", r"gradecloud-auth\target\gradecloud-auth.jar")
    start_svc("academic", r"gradecloud-academic\target\gradecloud-academic.jar")
    start_svc("score", r"gradecloud-score\target\gradecloud-score.jar")
    start_svc("gateway", r"gradecloud-gateway\target\gradecloud-gateway.jar")

    urls = [
        ("auth", "http://127.0.0.1:8081/actuator/health"),
        ("academic", "http://127.0.0.1:8082/actuator/health"),
        ("score", "http://127.0.0.1:8083/actuator/health"),
        ("gateway", "http://127.0.0.1:8080/actuator/health"),
    ]
    for _ in range(60):
        if all(port_up(u) for _, u in urls):
            print("[READY] All 5 Spring Cloud microservices UP!", flush=True)
            break
        time.sleep(2)
    else:
        for name, u in urls:
            print(f"status {name}: {port_up(u)}", flush=True)
        sys.exit(1)

    try:
        while True:
            time.sleep(5)
    except KeyboardInterrupt:
        for p in procs:
            p.terminate()


if __name__ == "__main__":
    main()
