from pathlib import Path
import zipfile,struct
for fn in ['fwk/services.jar','fwk/framework.jar']:
 z=zipfile.ZipFile(fn)
 for n in z.namelist():
  if not n.endswith('.dex'):continue
  b=z.read(n)
  u=lambda p:struct.unpack_from('<I',b,p)[0]
  def string(i):
   p=u(u(60)+4*i)
   while b[p]&128:p+=1
   return b[p+1:b.index(b'\0',p+1)].decode(errors='ignore')
  def typ(i):return string(u(u(68)+4*i))

  sel=[]
  for j in range(u(96)):
   p=u(100)+32*j;c=typ(u(p))
   if '/lepton/' in c or 'flir/sdk/internal/' in c:sel.append(b[p:p+32])
  if not sel:continue
  import hashlib,zlib
  x=bytearray(b)
  struct.pack_into('<I',x,96,len(sel))
  x[u(100):u(100)+32*len(sel)]=b''.join(sel)
  for k in range(u(u(52))):
   q=u(52)+4+k*12
   if u(q)==6:struct.pack_into('<I',x,q+4,len(sel))
  x[12:32]=hashlib.sha1(x[32:]).digest()
  struct.pack_into('<I',x,8,zlib.adler32(x[12:]))
  Path('fwk/'+Path(fn).stem+'.dex').write_bytes(x)
  print(fn,len(sel))

