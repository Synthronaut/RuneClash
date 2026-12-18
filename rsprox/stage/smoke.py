import ctypes as c,ctypes.wintypes as w,os,subprocess as sp,sys,time,pathlib
from pathlib import Path
assert Path("CastleClient.java").is_file() and not Path("local-play.ticket").exists()
user=c.WinDLL('user32',use_last_error=True)
user.CreateDesktopW.restype=w.HANDLE
desk='RuneClashTesting'+str(os.getpid())
d=user.CreateDesktopW(desk,None,None,0,0x1ff,None)
assert d,c.get_last_error()
class SI(c.Structure):
 _fields_=[('cb',w.DWORD),('res',w.LPWSTR),('desk',w.LPWSTR),('title',w.LPWSTR),('fields',w.DWORD*7),('show',w.WORD),('r',w.WORD),('res2',w.LPVOID),('handles',w.HANDLE*3)]
class PI(c.Structure):
 _fields_=[('proc',w.HANDLE),('thread',w.HANDLE),('pid',w.DWORD),('tid',w.DWORD)]
si=SI();si.cb=c.sizeof(si);si.desk=desk
pi=PI()
os.environ['RUNECLASH_LAUNCH_DIR']=os.getcwd()
os.environ['JAVA_TOOL_OPTIONS']='-Xlog:exceptions=info:file='+os.getcwd()[2:].replace('\\','/')+'/stage/trace-%p.log'
f=Path('stage/probe.log')
src=Path('CastleClient.java').read_text().replace('public class CastleClient','public class Probe').replace('Draft.choose(HERE)','new Draft.Pick("TrailTest",'+sys.argv[1]+',2,'+sys.argv[2]+')').replace('try{\n            boolean check','try{\n            System.setOut(new PrintStream("stage/probe.log"));System.setErr(System.out);boolean check').replace('        try{\n            boolean check','        try{\n            System.setOut(new PrintStream("stage/probe.log"));System.setErr(System.out);boolean check')
Path('stage/Probe.java').write_text(src)
cp='stage;.;'+str(Path.home()/'.rsprox/launcher/repository/*')
sp.run(['javac','-proc:none','-cp',cp,'stage/Probe.java'],check=True)
cmd=sp.list2cmdline(['java','-cp',cp,'Probe'])
assert c.WinDLL('kernel32',use_last_error=True).CreateProcessW(None,c.create_unicode_buffer(cmd),None,None,False,0x08000000,None,None,c.byref(si),c.byref(pi)),c.get_last_error()
print('Probe',pi.pid,flush=True)
try:
 for i in range(40):
  time.sleep(1)
  if i%5==4:print(Path('server.log').read_text(errors='replace').splitlines()[-1][:100], flush=True)
finally:
 sp.run(['taskkill','/PID',str(pi.pid),'/T','/F'],capture_output=True)
 p=Path('local-play.ticket')
 if p.exists() and 'TrailTest' in p.read_text():p.unlink()
