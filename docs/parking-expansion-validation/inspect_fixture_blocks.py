import struct,zlib,gzip,io,math
from pathlib import Path
class NBT:
 def __init__(self,b):self.f=io.BytesIO(b)
 def read(self,n):return self.f.read(n)
 def num(self,fmt):return struct.unpack('>'+fmt,self.read(struct.calcsize('>'+fmt)))[0]
 def string(self):return self.read(self.num('H')).decode('utf8')
 def tag(self,t):
  if t==1:return self.num('b')
  if t==2:return self.num('h')
  if t==3:return self.num('i')
  if t==4:return self.num('q')
  if t==5:return self.num('f')
  if t==6:return self.num('d')
  if t==7:return self.read(self.num('i'))
  if t==8:return self.string()
  if t==9:
   k=self.num('B');return [self.tag(k) for _ in range(self.num('i'))]
  if t==10:
   d={}
   while True:
    k=self.num('B')
    if not k:return d
    name=self.string();d[name]=self.tag(k)
  if t in (11,12):return [self.num('i' if t==11 else 'q') for _ in range(self.num('i'))]
  raise ValueError(t)
def chunk(world,x,z):
 path=world/'region'/f'r.{x//32}.{z//32}.mca'
 with path.open('rb') as f:
  f.seek(((x%32)+(z%32)*32)*4);location=int.from_bytes(f.read(4),'big')>>8
  if not location:return {}
  f.seek(location*4096);n=int.from_bytes(f.read(4),'big');t=f.read(1)[0];b=f.read(n-1)
 b=zlib.decompress(b) if t==2 else gzip.decompress(b) if t==1 else b
 r=NBT(b);t=r.num('B');r.string();return r.tag(t)
def state(world,x,y,z):
 c=chunk(world,x//16,z//16)
 for s in c.get('sections',[]):
  if s['Y']!=y//16:continue
  b=s.get('block_states',{});pal=b.get('palette',[{'Name':'minecraft:air'}]);data=b.get('data',[])
  if len(pal)==1:return pal[0]['Name']
  bits=max(4,(len(pal)-1).bit_length());per=64//bits;i=(y%16)*256+(z%16)*16+x%16
  return pal[((data[i//per]&((1<<64)-1))>>((i%per)*bits))&((1<<bits)-1)]['Name']
 return 'minecraft:air'
root=Path(__file__).resolve().parent/'server'
for world in [root/'roads-dev2-qa',*root.glob('roads-dev2-clean-*')]:
 print(world.name)
 for y in range(-50,-44):print(79,y,33,state(world,79,y,33))
