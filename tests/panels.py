import pathlib, re, subprocess, time, xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(["adb", *args])

def panel(name, heading, tab):
    global nodes
    if tab:
        button = next(n for n in nodes if n.get("text") == tab and n.get("clickable") == "true")
        x, y, r, b = map(int, re.findall(r"\d+", button.get("bounds")))
        adb("shell", "input", "tap", str((x+r)//2), str((y+b)//2))
        time.sleep(1)
    adb("shell","uiautomator","dump","/sdcard/window.xml")
    base = pathlib.Path("screenshots") / name
    adb("pull","/sdcard/window.xml",str(base)+".xml")
    base.with_suffix(".png").write_bytes(adb("exec-out","screencap","-p"))
    nodes = list(ET.parse(str(base)+".xml").iter("node"))
    assert any(n.get("text")==heading for n in nodes), name
    print("PASS", name)

panel("home","Paper mode",None)
panel("analysis","Analysis","Analysis")
assert any("PCR / max pain" == n.get("text") for n in nodes)
panel("builder","Advanced Strategy Builder","Builder")
panel("position","NIFTY  /  Paper baskets  •  Broker read-only","Position")
panel("return","Paper mode","Home")
