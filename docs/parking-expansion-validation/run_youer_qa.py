from pathlib import Path
import subprocess,sys,time,re
r=Path(__file__).resolve().parent;root=r.parent;testing='--tests' in sys.argv
java=root/'parking-recovery-tools/zulu21.46.19-ca-jdk21.0.9-linux_x64/bin/java'
cmd=[str(java),'-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts']
if testing:cmd+=['--add-exports=java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED','-javaagent:'+str(r/'enable-gametests-agent.jar'),'-Dneoforge.enableGameTest=true','-Dneoforge.enabledGameTestNamespaces=create_roads']
cmd+=['-jar',str(r/'runtime/youer-1.21.1-e3158632-server.jar'),'--nogui']
if testing:
 props=r/'server/server.properties';text=props.read_text();text=re.sub(r'^level-name=.*$', 'level-name=roads-dev2-clean-'+str(int(time.time())), text, flags=re.M);props.write_text(text)
log=r/('youer-tests.log' if testing else 'youer-normal.log')
with log.open('w') as out:
 p=subprocess.Popen(cmd,cwd=r/'server',stdin=subprocess.PIPE,stdout=out,stderr=subprocess.STDOUT,text=True)
 started=time.monotonic();sent=False;stopping=False
 while p.poll() is None:
  text=log.read_text(errors='replace')
  if not sent and re.search(r'Done \([0-9.,]+s\)!',text):
   print('Youer ready'+('; starting GameTests' if testing else '; stopping normally'),flush=True);sent=True
   p.stdin.write('execute positioned 0 80 0 run test runall\n' if testing else 'save-all flush\nstop\n');p.stdin.flush()
   if not testing:stopping=True
  if testing and sent and not stopping and re.search(r'(All(?: \d+)? required tests passed|\d+ required tests failed)',text):
   print('GameTest summary detected',flush=True);p.stdin.write('save-all flush\nstop\n');p.stdin.flush();stopping=True
  if time.monotonic()-started>300:
   print('QA timeout; requesting shutdown',flush=True);p.stdin.write('stop\n');p.stdin.flush()
   try:p.wait(timeout=30)
   except subprocess.TimeoutExpired:p.terminate()
   break
  time.sleep(.5)
 try:code=p.wait(timeout=10)
 except subprocess.TimeoutExpired:p.kill();code=p.wait()
print('Youer exit',code,'log',log,flush=True)
text=log.read_text(errors='replace')
for line in text.splitlines():
 if re.search(r'required tests|tests complete|GameTest done|failed at|This server is running|Create: Roads|Done \(|Exception|ERROR',line,re.I):print(line[:300])
if testing and not re.search(r'All(?: \d+)? required tests passed',text):sys.exit(1)
sys.exit(code)
