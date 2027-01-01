"""상황판 앱에 이 PC의 상태를 알려 주는 작은 프로그램.

파이썬 표준 라이브러리만 쓴다. http://<이 PC 주소>:8765/status 로 CPU, 메모리, GPU 사용률,
VRAM, ComfyUI 대기열을 JSON 으로 내준다. 읽기만 하고, 파일이나 생성 결과물은 건드리지 않는다.

    python agent.py            # 8765 포트, ComfyUI 는 127.0.0.1:8188
    python agent.py 9000 http://127.0.0.1:8000
"""

import json
import os
import subprocess
import sys
import threading
import time
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
COMFY = (sys.argv[2] if len(sys.argv) > 2 else "http://127.0.0.1:8188").rstrip("/")
STALE = 20  # 초. 이보다 오래된 값은 내보내지 않는다.

# 성능 카운터 이름은 윈도우 언어에 따라 바뀌지만 WMI 클래스 이름은 그대로라 이쪽을 쓴다.
# GPU 사용률은 그래픽 카드의 엔진 하나하나마다 프로세스들의 값을 더한 뒤, 가장 바쁜 엔진의 값을 쓴다.
SAMPLER = r"""
$ErrorActionPreference = 'SilentlyContinue'
$ramTotal = (Get-CimInstance Win32_OperatingSystem).TotalVisibleMemorySize
$vramTotal = (Get-ItemProperty 'HKLM:\SYSTEM\ControlSet001\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}\0*' |
    ForEach-Object { $_.'HardwareInformation.qwMemorySize' } | Measure-Object -Maximum).Maximum
# 이 프로그램을 띄운 파이썬이 사라지면 같이 끝난다. 창을 닫거나 강제로 끝내도 남지 않는다.
while (Get-Process -Id PARENT_PID -ErrorAction SilentlyContinue) {
    $cpu = (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime
    $ramFree = (Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory
    $byType = @{}
    foreach ($e in (Get-CimInstance Win32_PerfFormattedData_GPUPerformanceCounters_GPUEngine)) {
        if ($e.Name -match '(luid_\S+?_phys_\d+_eng_\d+)_engtype') {
            $byType[$Matches[1]] = [double]$byType[$Matches[1]] + [double]$e.UtilizationPercentage
        }
    }
    $gpu = $null
    foreach ($v in $byType.Values) { if ($null -eq $gpu -or $v -gt $gpu) { $gpu = $v } }
    $vramUsed = (Get-CimInstance Win32_PerfFormattedData_GPUPerformanceCounters_GPUAdapterMemory |
        Measure-Object DedicatedUsage -Maximum).Maximum
    @{ cpu = $cpu; ramTotalKb = $ramTotal; ramFreeKb = $ramFree; gpu = $gpu; vramUsed = $vramUsed; vramTotal = $vramTotal } |
        ConvertTo-Json -Compress
    [Console]::Out.Flush()
    Start-Sleep -Seconds 3
}
"""

lock = threading.Lock()
sampler = {"proc": None, "started": 0.0}
sample = {"at": 0.0, "data": {}}
comfy = {"at": 0.0, "data": None}


def number(value):
    return value if isinstance(value, (int, float)) and not isinstance(value, bool) else None


def gb(value, unit):
    value = number(value)
    return round(value * unit / 1024**3, 1) if value is not None and value > 0 else None


def watch_system():
    """파워셸을 한 번만 띄워 두고 3초마다 나오는 한 줄을 읽는다. 죽으면 다시 띄운다."""
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    while True:
        try:
            proc = subprocess.Popen(
                ["powershell", "-NoProfile", "-NonInteractive", "-Command", SAMPLER.replace("PARENT_PID", str(os.getpid()))],
                stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, stdin=subprocess.DEVNULL,
                text=True, encoding="utf-8", errors="replace", creationflags=flags,
            )
            with lock:
                sampler["proc"], sampler["started"] = proc, time.time()
            for line in proc.stdout:
                line = line.strip()
                if not line.startswith("{"):
                    continue
                try:
                    data = json.loads(line)
                except ValueError:
                    continue
                with lock:
                    sample["at"], sample["data"] = time.time(), data
            proc.wait()
        except OSError:
            pass
        time.sleep(5)


def watchdog():
    """파워셸이 죽지는 않고 멈춰 버리면 값이 영영 안 온다. 30초 넘게 조용하면 끝내서 다시 뜨게 한다."""
    while True:
        time.sleep(10)
        now = time.time()
        with lock:
            proc, started, last = sampler["proc"], sampler["started"], sample["at"]
        if proc is not None and proc.poll() is None and now - max(started, last) > 30:
            try:
                proc.kill()
            except OSError:
                pass


def watch_comfy():
    while True:
        found = None
        try:
            with urllib.request.urlopen(COMFY + "/queue", timeout=2) as res:
                queue = json.load(res)
            found = {"running": len(queue.get("queue_running", [])), "pending": len(queue.get("queue_pending", []))}
        except Exception:
            pass
        with lock:
            comfy["at"], comfy["data"] = time.time(), found
        time.sleep(3)


def status():
    now = time.time()
    with lock:
        data = sample["data"] if now - sample["at"] < STALE else {}
        queue = comfy["data"] if now - comfy["at"] < STALE else None
    ram_total, ram_free = number(data.get("ramTotalKb")), number(data.get("ramFreeKb"))
    cpu, gpu = number(data.get("cpu")), number(data.get("gpu"))
    return {
        "cpu": round(cpu) if cpu is not None else None,
        "ramUsed": gb(ram_total - ram_free, 1024) if ram_total and ram_free is not None else None,
        "ramTotal": gb(ram_total, 1024),
        "gpu": min(100, round(gpu)) if gpu is not None else None,
        "vramUsed": gb(data.get("vramUsed"), 1) or (0.0 if number(data.get("vramUsed")) == 0 else None),
        "vramTotal": gb(data.get("vramTotal"), 1),
        "comfy": queue,
    }


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path.split("?")[0].rstrip("/") != "/status":
            self.send_error(404)
            return
        body = json.dumps(status()).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


class Server(ThreadingHTTPServer):
    # 윈도우에서는 이 값이 켜져 있으면 이미 쓰는 포트에도 조용히 붙어 버린다
    allow_reuse_address = False


if __name__ == "__main__":
    try:
        server = Server(("0.0.0.0", PORT), Handler)
    except OSError:
        sys.exit(f"{PORT} 포트를 이미 다른 프로그램이 쓰고 있습니다. 상황판 PC 상태가 이미 켜져 있는지 확인하세요.")
    threading.Thread(target=watch_system, daemon=True).start()
    threading.Thread(target=watchdog, daemon=True).start()
    threading.Thread(target=watch_comfy, daemon=True).start()
    print(f"상황판 PC 상태: http://<이 PC 주소>:{PORT}/status  (끝내려면 Ctrl+C)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
