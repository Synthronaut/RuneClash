"""RuneClash Phase 0.2. Run from Windows with Python 3.11+, Git and the installed offline libraries."""
import argparse
import datetime as dt
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess as sp
import sys
import time
import uuid
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
RUNNER_SHA = hashlib.sha256(Path(__file__).read_bytes()).hexdigest()
LAB = ROOT / ".phase0"
HOME = Path.home()
JDK = Path(os.environ.get("RC_JAVA_HOME", r"C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot"))
DIST = HOME / ".gradle/wrapper/dists/gradle-8.11-bin"
JAR = "game-server-0.0.5-all.jar"
PORT = 44697
TEST_PORT = int(os.environ.get("RC_TEST_PORT", "44699"))
if TEST_PORT not in (44699, 44799):
    raise ValueError("Use test port 44699 or 44799.")
HIDDEN = getattr(sp, "CREATE_NO_WINDOW", 0)
PROXY = HOME / ".rsprox/launcher/repository"
LIB = HOME / ".runelite/repository2"
MODES = ("menu", "solo", "equal", "engine", "save1", "save2", "migration", "death", "death2", "invalid", "panels", "persistence", "persistence2", "control")


def now():
    return dt.datetime.now().astimezone().isoformat(timespec="seconds")


def sha(file):
    with file.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def save(path, data):
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    tmp.replace(path)


def git(folder, *args):
    return sp.check_output(["git", "-C", str(folder), *args], stderr=sp.PIPE).decode().strip()


def inputs():
    files = set()
    for name in ("alter", "runelite"):
        if not (ROOT / name / ".git").is_dir():
            raise RuntimeError("Restore the upstream sources before building.")
    for line in git(ROOT / "alter", "ls-files", "-z", "--cached", "--others", "--exclude-standard").split("\0"):
        p = Path(line)
        if line and ("src" in p.parts or p.suffix in (".kts", ".toml") or line in (
                "versions.properties", "gradle.properties", "colony.yml")):
            files.add(ROOT / "alter" / p)
    for pattern in ("alter/data/cfg/**/*", "alter/data/cache/*", "alter/data/colony/monsters-complete.json",
                    "alter/data/api.yml", "alter/data/xteas.json*", "alter/dev-settings.yml",
                    "rsprox/colony/*.java", "rsprox/colony/build.gradle", "rsprox/Draft.java", "release/Play.java",
                    "tools/phase0/*.java", "tools/phase0/*.gradle",
                    "runelite/runelite-client/src/main/resources/skill_icons/*.png",
                    "runelite/runelite-client/src/main/resources/net/runelite/client/ui/runescape_bold.ttf"):
        files.update(p for p in ROOT.glob(pattern) if p.is_file())
    return sorted(files)


def inventory(base, files):
    return {f.relative_to(base).as_posix(): sha(f) for f in sorted(files)}


def libraries():
    deps = {}
    for key, lib in (("runelite",LIB),("proxy",PROXY),("launcher",HOME/".rsprox/runelite-launcher")):
        deps[key] = inventory(lib, lib.glob("*.jar"))
        if not deps[key]:
            raise RuntimeError(f"No installed JARs in {lib}")
    return deps


def free(port):
    with socket.socket() as s:
        s.bind(("127.0.0.1", port))


def environment():
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("COLONY_", "RUNECLASH_", "JX_"))
           and k.upper() not in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS", "CLASSPATH", "GRADLE_OPTS")}
    env["JAVA_HOME"] = str(JDK)
    env["PATH"] = str(JDK / "bin") + os.pathsep + env["PATH"]
    return env


def run(cmd, cwd, log, env=None, timeout=300, allow=False):
    print(now(), log.name, flush=True)
    with log.open("wb") as out:
        code = sp.run([str(s) for s in cmd], cwd=cwd, stdout=out, stderr=sp.STDOUT,
                      stdin=sp.DEVNULL, env=env or environment(), timeout=timeout, creationflags=HIDDEN).returncode
    if code and not allow:
        raise RuntimeError(f"{log} failed with exit {code}")
    return code


def compiler(work):
    c = work / "rsprox/colony"
    args = [JDK / "bin/javac.exe", "-proc:none", "-encoding", "UTF-8"]
    run([*args, "-d", ".", "release/Play.java", "tools/phase0/Prepare.java"], work, work/"prepare-compile.log")
    run([JDK / "bin/java.exe", "-cp", ".", "Prepare"], work, work/"prepare.log")
    # Compile Draft as well. The ordinary launcher build reuses an old Draft.class.
    run([*args, "-d", "..", "../Draft.java"], c, work/"draft.log")
    plugin = ["ColonyLocalPlugin", "PartyControls", "SettlementBuild", "ColonyAtmosphere",
              "GatheringMap", "ColonyHotkeys", "PartyCheck"]
    run([*args, "-cp", LIB / "*", "-d", "classes", *[s+".java" for s in plugin]], c, work/"plugin.log")
    run([JDK/"bin/jar.exe", "--create", "--file", "ColonyLocal.jar", "--date=2000-01-01T00:00:00Z",
         "-C", "classes", "colony"], c, work/"package.log")
    run([*args, "-cp", "..;"+str(PROXY/"*"), "-d", ".", "ColonyClient.java",
         "ColonyMenu.java", "FounderEditor.java", "RefugeArt.java"], c, work/"launcher.log")


def server_tests(work):
    directory = work/"alter/game-plugins/build/test-results/test"
    expected = {f.stem for f in (work/"alter/game-plugins/src/test").rglob("Colony*Test.kt")}
    cases, reports = [], {}
    for report in sorted(directory.glob("TEST-*.Colony*Test.xml")):
        suite = ET.parse(report).getroot()
        name = suite.get("name").split(".")[-1]
        reports[name] = sha(report)
        for case in suite.findall("testcase"):
            issue = next((e for e in case if e.tag in ("error", "failure", "skipped")), None)
            cases.append(dict(suite=name, name=case.get("name"),status=issue.tag if issue is not None else "pass",
                              message=issue.get("message","")[:400] if issue is not None else ""))
    missing=sorted(expected - {c["suite"] for c in cases})
    okay=not missing and len(cases)>=7 and all(c["status"]=="pass" for c in cases)
    return dict(status="pass" if okay else "fail", cases=cases, reports=reports, missing=missing)


def build(work, baseline=None):
    work.mkdir(parents=True, exist_ok=False)
    print("RUN", work, flush=True)
    gradle = next(DIST.glob("*/gradle-8.11/bin/gradle.bat"),None)
    if not gradle:
        raise RuntimeError(f"Gradle 8.11 missing under {DIST}")
    c = work/"rsprox/colony"
    base = baseline or ROOT
    hashes = json.loads((base/"inputs.json").read_text()) if baseline else {}
    sources = [base/k for k in hashes] if baseline else inputs()
    for source in sources:
        if source.is_symlink() or not source.resolve().is_relative_to(ROOT):
            raise ValueError(source)
        copy = work / source.relative_to(base)
        copy.parent.mkdir(parents=True, exist_ok=True)
        original = base/"original-colony.yml" if baseline and copy==work/"alter/colony.yml" else source
        shutil.copyfile(original, copy)
    for path in ("alter/data/cache/main_file_cache.dat2", "alter/data/api.yml", "alter/colony.yml",
                 "alter/data/colony/monsters-complete.json", "alter/dev-settings.yml"):
        if not (work/path).is_file():
            raise FileNotFoundError(path)
    desc = work / "build.json"
    source_map = inventory(work, (p for p in work.rglob("*") if p.is_file()))
    if hashes and hashes!=source_map:
        raise RuntimeError("Staged inputs drifted between clean builds")
    save(work/"inputs.json",source_map)
    ports = work/"alter/colony.yml"
    shutil.copyfile(ports,work/"original-colony.yml")
    data = ports.read_text(encoding="utf-8")
    if data.count("game-port: 43597") != 1 or "revision: 228" not in data:
        raise RuntimeError("Expected the revision 228 Survival configuration")
    ports.write_text(data.replace("game-port: 43597", f"game-port: {PORT}"),encoding="utf-8")
    if not (JDK/"bin/java.exe").exists() or not LIB.is_dir() or not PROXY.is_dir():
        raise RuntimeError("Missing JDK 21, RuneLite or RSProx repository")
    save(work/"libraries.json", libraries())
    java = sp.check_output([JDK/"bin/java.exe","-version"],stderr=sp.STDOUT,env=environment()).decode().splitlines()[0]
    if '"21.' not in java:
        raise RuntimeError(java)
    record = dict(started=now(),runner_sha256=RUNNER_SHA, java=java, gradle="8.11", gradle_sha256=sha(gradle),
                  git={d:git(ROOT/d,"rev-parse","HEAD") for d in (".","alter","runelite")},
                  dirty={d:bool(git(ROOT/d,"status","--porcelain")) for d in (".","alter","runelite")},
                  inputs_sha256=sha(work/"inputs.json"), libraries_sha256=sha(work/"libraries.json"),
                  config_sha256=sha(ports), revision=228, server_port=PORT, test_port=TEST_PORT)
    save(desc,record)
    compiler(work)
    free(TEST_PORT)
    code = run([gradle, f"-Dphase0.test.port={TEST_PORT}", "--offline","--no-build-cache","--no-daemon","--console=plain","--continue",
                "-I", "../rsprox/colony/build.gradle", "-I", "../tools/phase0/qa.gradle",
                ":game-server:shadowJar", ":game-plugins:test","--tests","org.alter.plugins.content.runeclash.Colony*Test"],
               work/"alter",work/"gradle.log",timeout=900,allow=True)
    log = (work/"gradle.log").read_text(errors="replace")
    toolchains = sorted(set(re.findall(r"jdkHome.*?argument: ([^\n\r]+)",log)))
    record["kotlin_jdk"] = [Path(name).name for name in toolchains]
    record.update(gradle_exit=code, server_tests=server_tests(work),finished=now())
    outputs = [c/JAR,c/"ColonyLocal.jar", *c.glob("*.class"),*(c.parent).glob("Draft*.class")]
    record["outputs"] = inventory(work,(p for p in outputs if p.is_file()))
    save(desc,record)
    print("Gradle exit",code,"server tests",record["server_tests"]["status"],flush=True)
    if not (c/JAR).is_file():
        raise RuntimeError(f"Missing server artifact. See {work/'gradle.log'}")
    return record



def private_env(work, home, mode):
    env = environment()
    env.update(RC_PHASE0="1", COLONY_TEST="1", COLONY_CHECK=mode, COLONY_LAUNCH_DIR=str(work/"rsprox/colony"),
               USERPROFILE=str(home), HOME=str(home), APPDATA=str(home/"roaming"), LOCALAPPDATA=str(home/"local"),
               TEMP=str(home/"tmp"), TMP=str(home/"tmp"),
               JAVA_TOOL_OPTIONS=f'-Duser.home="{home}" -Djava.io.tmpdir="{home / "tmp"}"')
    for name in ("tmp","local","roaming"):
        (home/name).mkdir(exist_ok=True,parents=True)
    return env


def prepare_profile(work, home):
    shutil.copytree(work/"profile/.rsprox",home/".rsprox")
    for rel in (".rsprox/runelite-launcher",".rsprox/caches",".runelite/repository2"):
        shutil.copytree(HOME/rel, home/rel)
    # Only game cache records, never user settings, tokens or random.dat.
    cache = home/".rlcustom/jagexcache/oldschool/LIVE"
    cache.mkdir(parents=True)
    for f in (HOME/".rlcustom/jagexcache/oldschool/LIVE").glob("main_file_cache.*"):
        shutil.copyfile(f,cache/f.name)


def guard(work):
    record = json.loads((work/"build.json").read_text())
    if not record.get("outputs"):
        raise RuntimeError(f"Build incomplete in {work}")
    for name in ("inputs","libraries"):
        if sha(work/(name+".json"))!=record[name+"_sha256"]:
            raise RuntimeError("Build inventory changed: "+name)
    for name, expected in record["outputs"].items():
        if sha(work/name) != expected:
            raise RuntimeError("Build output changed: "+name)
    if sha(work/"alter/colony.yml") != record["config_sha256"]:
        raise RuntimeError("Server configuration changed")
    return record


def execute(cmd, cwd, env, log, timeout):
    # A private Windows job contains only this launcher and its own descendants.
    import ctypes as ct
    from ctypes import wintypes as wt
    k = ct.WinDLL("kernel32",use_last_error=True)
    k.CreateJobObjectW.restype = wt.HANDLE
    k.AssignProcessToJobObject.argtypes = (wt.HANDLE, wt.HANDLE)
    k.TerminateJobObject.argtypes = (wt.HANDLE, wt.UINT)
    k.CloseHandle.argtypes = (wt.HANDLE,)
    job = k.CreateJobObjectW(None,None)
    if not job:
        raise ct.WinError(ct.get_last_error())
    with log.open("wb") as f:
        proc = sp.Popen(cmd,cwd=cwd,env=env,stdout=f,stderr=sp.STDOUT,stdin=sp.DEVNULL,creationflags=HIDDEN)
        try:
            if not k.AssignProcessToJobObject(job,int(proc._handle)):
                proc.kill()
                raise ct.WinError(ct.get_last_error())
            try:
                return proc.pid,proc.wait(timeout=timeout)
            except sp.TimeoutExpired:
                return proc.pid,"timeout"
        finally:
            k.TerminateJobObject(job,1)
            k.CloseHandle(job)
            proc.wait(timeout=10)


def read(file):
    return file.read_text(encoding="utf-8",errors="replace") if file.exists() else ""


def native(work, mode, suite, world=None):
    free(PORT)
    record = guard(work)
    c = work/"rsprox/colony"
    case = suite/mode
    case.mkdir(parents=True)
    print(now(),"Native",mode,case,flush=True)
    home = case/"home"
    prepare_profile(work,home)
    env = private_env(work,home,mode)
    if world:
        env["COLONY_WORLD_ID"]=world
    for file in ("result.tmp","result.txt","server.log","server.err","colony.pid","game-client.pid","party.txt","party.tmp"):
        if (c/file).exists():
            (c/file).rename(case/("prior-"+file))
    for file in c.glob("qa-*.png"):
        file.rename(case/("prior-"+file.name))
    (c/"menu-settings.properties").write_text("fullscreen=false\n",encoding="ascii")
    free(PORT)
    cmd = [JDK/"bin/java.exe","-Xmx1g",f"-Dcolony.test.port={PORT}","-cp",".;..;"+str(PROXY/"*"),"ColonyClient"]
    menu=mode=="menu"
    if menu:
        cmd.append("--menu-check")
    result=dict(mode=mode,world=world,started=now(),runner_sha256=RUNNER_SHA,status="running",build=sha(work/"build.json"),
                server_sha256=record["outputs"]["rsprox/colony/"+JAR],
                plugin_sha256=record["outputs"]["rsprox/colony/ColonyLocal.jar"])
    save(case/"result.json",result)
    pid,code=execute(cmd,c,env,case/"client.log",55 if menu else (270 if mode=="persistence" else 155))
    result.update(launcher_pid=pid,exit=code,finished=now(),status="blocked")
    for file in ["result.txt","server.log","server.err","colony.pid","game-client.pid","party.txt",*(f.name for f in c.glob("qa-*.png"))]:
        if (c/file).is_file():
            (c/file).rename(case/file)
    result["screenshots"]=sorted(p.name for p in case.glob("qa-*.png"))
    if menu:
        if code==0 and "ColonyMenu PASS" in read(case/"client.log") and len(result["screenshots"])>=4:
            result["status"]="pass"
    else:
        details=read(case/"result.txt").splitlines()
        server=read(case/"server.log")
        client=read(case/"client.log")
        result["client_errors"]=len(re.findall(r"\bERROR\b|Exception in thread|PartyQA FAIL",client))
        result["overlay_warnings"]=client.count("Mismatch in overlaid cache archive hash")
        result["server_started"]=server.split("]",1)[0].lstrip("[")[:15]
        result["server_pid"]=read(case/"colony.pid").strip()
        result["server_ready"]=f"Bound to ports: {PORT}" in server and "Revision: 228" in server
        result["server_errors"]=len(re.findall(r"\bERROR\b|Exception in thread|Colony save failed:",server+"\n"+read(case/"server.err")))
        result["status_file_errors"]=server.count("Colony status:")
        plugin=home/".rlcustom/sideloaded-plugins/ColonyLocal.jar"
        if plugin.exists():
            result["sideload_sha256"]=sha(plugin)
        if len(details)==5:
            marker,loaded,profile,client_pid,started=details
            result.update(marker=marker,client_pid=client_pid,client_started=started,
                          loaded_path=loaded,profile_matched=Path(profile)==home)
            result["loaded_plugin_matched"]=Path(loaded)==plugin and sha(plugin)==result["plugin_sha256"]
            expected="PartyQA PASS"+(" "+mode if mode!="panels" else "")
            if marker.startswith("PartyQA FAIL"):
                result["status"]="fail"
            elif (marker==expected or marker.startswith(expected+" ")) and code==0 and result["server_ready"] and result["loaded_plugin_matched"] and result["profile_matched"] and not result["server_errors"]:
                result["status"]="pass"
        if result["status"]=="pass" and (result["client_errors"] or result["status_file_errors"] or "Survival: game world ready." not in client):
            result["status"]="fail"
            result["reason"]="Client error, status write error or missing world readiness marker."
        if mode=="engine":
            result["native_transfer"]="PartyQA verified native Big bones transfer" in client
            if result["status"]=="pass" and not result["native_transfer"]:
                result["status"]="fail"
        if world:
            folder=c/"saves"/world
            if folder.exists():
                shutil.copytree(folder,case/"save")
    if result["status"]=="blocked":
        result["reason"]="Timeout" if code=="timeout" else "Missing completion marker or failed launch, profile, server or plugin verification. Check client.log and server.log."
    guard(work)
    save(case/"result.json",result)
    # Disposable client caches are large. Only remove our own freshly created guest profile.
    if home.resolve()==case.resolve()/"home" and case.resolve().is_relative_to(LAB) and not home.is_symlink():
        try:
            shutil.rmtree(home)
        except OSError as exc:
            print("Guest cache retained:",exc,flush=True)
    print(now(),mode,result["status"],"exit",code,flush=True)
    return result


def legacy(src, dest):
    """Make a synthetic v1 fixture from the known save1 trio, never a user save."""
    d = dict(line.split("=",1) for line in src.read_text(encoding="utf-8").splitlines())
    if d["roster"]!="1,2,3" or d["focus"]!="1" or d["version"]!="3":
        raise ValueError("Unexpected save1 fixture")
    data = {"version":"1","focus":"0"}
    for k in ("ticks","clock","registry.cells","registry.landmarks","wood.priority","wood.plan.0","wood.plan.1"):
        data[k]=d[k]
    for i in range(3):
        for name in ("info","unlocks","skills","inv","equip"):
            data[f"member.{i}.{name}"]=d[f"member.{i+1}.{name}"]
    dest.parent.mkdir(parents=True)
    dest.write_text("".join(f"{k}={v}\n" for k,v in data.items()), encoding="utf-8")


def replay_control(work, case):
    """Feed a disposable status snapshot into the built plugin with a simulated client."""
    guard(work)
    folder=case/"replay"
    folder.mkdir()
    source=work/"tools/phase0/ControlReplay.java"
    if not source.exists():
        raise RuntimeError("Rebuild to include the offline control replay")
    env=private_env(work,folder,"control")
    cp=os.pathsep.join(map(str,(folder,work/"rsprox/colony/ColonyLocal.jar",LIB/"*")))
    run([JDK/"bin/javac.exe","-proc:none","-encoding","UTF-8","-d",folder,"-cp",cp,source],
        folder,folder/"compile.log",env)
    code=run([JDK/"bin/java.exe","-cp",cp,"colony.ControlReplay",case/"party.txt"],
             folder,folder/"replay.log",env,allow=True)
    return code==0 and "ControlReplay PASS" in read(folder/"replay.log").splitlines()


def suite(work, requested):
    import msvcrt
    guard(work)
    for path, expected in json.loads(read(work/"inputs.json")).items():
        if path!="alter/colony.yml" and sha(work/path)!=expected:
            raise RuntimeError("Staged input changed since compilation: "+path)
    if libraries()!=json.loads(read(work/"libraries.json")):
        raise RuntimeError("Client libraries changed since compilation. Start a new build.")
    with (LAB/"native.lock").open("a+b") as lock:
        lock.seek(0)
        try:
            msvcrt.locking(lock.fileno(),msvcrt.LK_NBLCK,1)
        except OSError as exc:
            raise RuntimeError("Another Phase 0 client suite is running.") from exc
        free(PORT)
        return run_cases(work,requested)


def run_cases(work, requested):
    token=uuid.uuid4().hex[:10]
    folder=work/("qa-"+token)
    folder.mkdir()
    all_results={}
    dependencies={"save2":"save1","migration":"save1","persistence2":"persistence","death2":"death"}
    modes=set(requested)
    modes.update(dependencies[x] for x in requested if x in dependencies)
    for mode in MODES:
        if mode not in modes:
            continue
        dep=dependencies.get(mode)
        if dep and all_results[dep]["status"]!="pass":
            all_results[mode]=dict(status="blocked",reason=f"{dep} did not pass")
            print(mode,"blocked:",all_results[mode]["reason"],flush=True)
            save(folder/"summary.json",all_results)
            continue
        family=dep if mode in ("save2","death2","persistence2") else mode
        world=f"qa-{token}-{family}" if family in ("save1","migration","death","persistence","invalid") else None
        try:
            if world:
                dest=work/"rsprox/colony/saves"/world/"world.dat"
                if mode=="migration":
                    legacy(folder/"save1/save/world.dat",dest)
                    before=sha(dest)
                elif mode=="invalid":
                    dest.parent.mkdir(parents=True)
                    dest.write_text("version=3\nticks=0\nclock=125\nroster=1,1\n", encoding="utf-8")
                    before=sha(dest)
            result=native(work,mode,folder,world)
            if mode=="control" and result["status"]=="pass":
                result["native_status"]="pass"
                try:
                    okay=replay_control(work,folder/mode)
                    result["offline_replay"]="pass" if okay else "fail"
                    if not okay:
                        result.update(status="fail",reason="Native pass, offline roster replay failed")
                except (RuntimeError,OSError,sp.SubprocessError) as exc:
                    result.update(status="blocked",reason=f"Native pass, offline replay blocked. {exc}")
                save(folder/mode/"result.json",result)
            if mode in ("migration","invalid"):
                if mode=="migration":
                    backup=dest.with_name("world.v1.bak")
                    intact=backup.is_file() and sha(backup)==before and read(dest).startswith("version=3\n")
                else:
                    intact=dest.is_file() and sha(dest)==before
                result["save_protected"]=intact
                if not intact and result["status"]=="pass":
                    result["status"]="fail"
                save(folder/mode/"result.json",result)
        except (OSError, RuntimeError, ValueError, KeyError, sp.SubprocessError) as exc:
            result={"status":"blocked","reason":str(exc)}
            print(mode,result,flush=True)
        all_results[mode]=result
        save(folder/"summary.json",all_results)
    save(folder/"summary.json",all_results)
    print("Report",folder/"summary.json",flush=True)
    return all(v["status"]=="pass" for v in all_results.values())


def compare(a,b):
    x,y=guard(a),guard(b)
    result={k:x[k]==y[k] for k in ("inputs_sha256","libraries_sha256","java","gradle_sha256","config_sha256","test_port","outputs")}
    result["same_tests"]=x["server_tests"]["cases"]==y["server_tests"]["cases"]
    result["tests_passed"]=all(r["gradle_exit"]==0 and r["server_tests"]["status"]=="pass" for r in (x,y))
    result["differences"]=[p for p in sorted(set(x["outputs"])|set(y["outputs"])) if x["outputs"].get(p)!=y["outputs"].get(p)]
    result["status"]="pass" if all(v for k,v in result.items() if k!="differences") else "fail"
    save(a/"comparison.json",result)
    print("Reproducibility",result,flush=True)
    return result["status"]=="pass"


def report(work):
    record=guard(work)
    fingerprint=sha(work/"build.json")
    tests=record["server_tests"]
    def tally(rows):
        counts={}
        for row in rows:
            key=row["status"]
            counts[key]=counts.get(key,0)+1
        return ", ".join(f"{n} {k}" for k,n in sorted(counts.items())) or "No results"
    lines=["# RuneClash Phase 0.2", "", f"Run `{work.name}` started {record['started']}. "
           f"Revision {record['revision']}. [Build details](build.json) / [Inputs](inputs.json) / [Libraries](libraries.json).",
           "", "## Clean build", "", f"Server checks — {tally(tests['cases'])}. Gradle exit code {record['gradle_exit']}.",
           f"Missing suites — {', '.join(tests['missing']) or 'none'}.", ""]
    repeat=work.with_name(work.name+"-repeat")
    if (work/"comparison.json").is_file():
        second=guard(repeat)
        comparison=json.loads(read(work/"comparison.json"))
        lines.extend([f"Repeat checks — {tally(second['server_tests']['cases'])}. "
                      f"[Second build](../{repeat.name}/build.json).",
                      f"[Comparison](comparison.json) — **{comparison['status'].upper()}**. "
                      f"Matching compiled files — {len(record['outputs'])-len(comparison['differences'])} of {len(record['outputs'])}.",""])
    else:
        lines.extend(["Repeat verification pending or omitted.",""])
    for name in (JAR,"ColonyLocal.jar"):
        lines.append(f"- {name} SHA-256 `{record['outputs']['rsprox/colony/'+name]}`")
    lines.extend(["", "## Client checks", "",
                  "Each run has its own summary. A blocked check provides no gameplay verdict. "
                  "Only the engine case uses a native hover and left click for Big bones. "
                  "See the [test guide](../../tools/phase0/README.md) for setup and limits.", ""])
    for file in sorted(work.glob("qa-*/summary.json"),key=lambda f:f.stat().st_mtime,reverse=True):
        runs=json.loads(read(file))
        if any(r.get("build",fingerprint)!=fingerprint for r in runs.values()):
            raise RuntimeError("Mismatched client evidence in "+str(file))
        prefix=file.parent.name
        lines.extend([f"### [{prefix}]({prefix}/summary.json) — {tally(runs.values())}",""])
        for mode,r in runs.items():
            marker=r.get("reason",r.get("marker",""))
            extra=""
            if mode=="engine":
                extra=" Big bones transfer "+("verified." if r.get("native_transfer") else "unverified.")
            if r.get("offline_replay"):
                extra+=f" [Offline roster replay]({prefix}/{mode}/replay/replay.log) {r['offline_replay']}."
            if "save_protected" in r:
                extra+=" Original save bytes "+("preserved." if r["save_protected"] else "failed verification.")
            link=f"[{mode}]({prefix}/{mode}/result.json)" if (file.parent/mode/"result.json").exists() else mode
            lines.append(f"- **{r['status'].upper()}** {link} {marker[:320]}{extra}".rstrip())
        lines.extend(["",f"Cache overlay warnings — {sum(r.get('overlay_warnings',0) for r in runs.values())}. "
                      "Screenshots and process logs are in the individual case directories.", ""])
    lines.extend(["## Server assertions", ""])
    for row in tests["cases"]:
        lines.append(f"- **{row['status'].upper()}** {row['suite']} / {row['name']} {row['message']}".rstrip())
    path=work/"REPORT.md"
    path.write_text("\n".join(lines)+"\n",encoding="utf-8")
    print("Read",path,flush=True)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("build","verify","native","all","report"))
    parser.add_argument("--build",help="Existing run name for native checks or report")
    parser.add_argument("--cases",nargs="+",choices=MODES,default=list(MODES[:10]))
    args=parser.parse_args()
    if os.name!="nt":
        parser.error("This runner requires Windows.")
    if LAB.resolve().parent!=ROOT or LAB.is_symlink():
        parser.error("Expected a local .phase0 directory")
    LAB.mkdir(exist_ok=True)
    if args.action in ("native","report"):
        if not args.build or not re.fullmatch("[a-zA-Z0-9_-]+",args.build):
            parser.error("Specify a run name with --build")
        work=LAB/args.build
        if work.resolve().parent!=LAB or work.is_symlink():
            parser.error("Invalid run directory")
        okay=True
    else:
        work=LAB/(dt.datetime.now().strftime("%m%d-%H%M%S-")+uuid.uuid4().hex[:4])
        first=build(work)
        okay=first["gradle_exit"]==0 and first["server_tests"]["status"]=="pass"
        if args.action in ("verify","all"):
            second=LAB/(work.name+"-repeat")
            build(second,work)
            okay=compare(work,second) and okay
    try:
        if args.action in ("native","all"):
            okay=suite(work,args.cases) and okay
    finally:
        report(work)
    return 0 if okay else 1


if __name__=="__main__":
    try:
        sys.exit(main())
    except (OSError, RuntimeError, ValueError, sp.SubprocessError) as exc:
        sys.exit(f"Phase 0 stopped. {exc}")
