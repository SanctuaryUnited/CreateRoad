from pathlib import Path
import subprocess,sys,time,re,shutil
root=Path('/workspace/scratch/8c43096b0ca4/crossing-fix/tools')
logroot=Path(__file__).resolve().parent
qa=root/'youer-qa'; server=qa/'server'
mode=sys.argv[1] if len(sys.argv)>1 else 'create-tests'
testing=mode.endswith('tests'); create=mode.startswith('create')
mods=server/'mods';mods.mkdir(exist_ok=True)
for f in mods.glob('*.jar'):f.unlink()
shutil.copy2(Path('/workspace/scratch/8c43096b0ca4/decoration-fix/work/Create-Roads-2.3.1-dev2/build/libs/create_roads-2.3.1-dev3.jar'),mods/'Create-Roads-2.3.1-dev3.jar')
if create:shutil.copy2(root/'create.jar',mods/'create-6.0.10.jar')
props=server/'server.properties'
world='crossings-'+mode+'-'+str(int(time.time()))
if not testing:
 candidates=sorted(server.glob('crossings-'+('create' if create else 'absent')+'-tests-*'),key=lambda p:p.stat().st_mtime)
 if candidates:world=candidates[-1].name
s=props.read_text();s=re.sub(r'^level-name=.*$', 'level-name='+world,s,flags=re.M);props.write_text(s)
logs=server/'logs'
if logs.exists():shutil.rmtree(logs)
java=root/'zulu21.46.19-ca-jdk21.0.9-linux_x64/bin/java'
java.chmod(0o755)
cmd=[str(java),'-Xms256M','-Xmx2G','-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts']
if testing:cmd+=['--add-exports=java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED','-javaagent:'+str(qa/'enable-gametests-agent.jar'),'-Dneoforge.enableGameTest=true','-Dneoforge.enabledGameTestNamespaces=create_roads']
cmd+=['-jar',str(root/'youer-dist/youer-1.21.1-e3158632-server.jar'),'--nogui']
log=logroot/('final-youer-'+mode+'.log')
with log.open('w') as out:
 p=subprocess.Popen(cmd,cwd=server,stdin=subprocess.PIPE,stdout=out,stderr=subprocess.STDOUT,text=True)
 start=time.monotonic();sent=False;stopping=False;summary=''
 while p.poll() is None:
  text='\n'.join(f.read_text(errors='replace') for f in [log,logs/'debug.log',logs/'latest.log'] if f.exists())
  if not sent and re.search(r'Done \([0-9.,]+s\)!',text):
   sent=True;print(mode+': ready'+('; starting GameTests' if testing else '; stopping normally'),flush=True)
   p.stdin.write('execute positioned 0 80 0 run test runall\n' if testing else 'save-all flush\nstop\n');p.stdin.flush()
   if not testing:stopping=True
  if testing and sent and not stopping and re.search(r'(All(?: \d+)? required tests passed|\d+ required tests failed)',text):
   summary=text;stopping=True;print(mode+': test summary detected',flush=True)
   p.stdin.write('save-all flush\nstop\n');p.stdin.flush()
  if time.monotonic()-start>600:
   print('QA timeout; requesting shutdown',flush=True)
   try:p.stdin.write('stop\n');p.stdin.flush();p.wait(timeout=30)
   except (BrokenPipeError,subprocess.TimeoutExpired):p.terminate()
   break
  time.sleep(.5)
 try:code=p.wait(timeout=20)
 except subprocess.TimeoutExpired:p.kill();code=p.wait()
alltext='\n'.join(f.read_text(errors='replace') for f in [log,logs/'debug.log',logs/'latest.log'] if f.exists())
for name in ['debug.log','latest.log']:
 if (logs/name).exists():shutil.copy2(logs/name,logroot/('final-youer-'+mode+'-'+name))
print(mode+': exit '+str(code),flush=True)
for line in alltext.splitlines():
 if re.search(r'required tests|GameTest done|failed at|This server is running|Done \(|Automatic level-crossing geometry failed|Could not refresh automatic',line,re.I):print(line[:400])
if not sent or (testing and not re.search(r'All(?: \d+)? required tests passed',alltext)):sys.exit(1)
sys.exit(code)
