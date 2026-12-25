import zipfile,struct,hashlib,zlib
b=bytearray(zipfile.ZipFile('rawbridge.jar').read('classes.dex'))
u=lambda p:struct.unpack_from('<I',b,p)[0]
def name(i):
 p=u(u(60)+4*i)
 while b[p]&128:p+=1
 return b[p+1:b.index(0,p+1)].decode(errors='ignore')
def ix(n):
 a,=[i for i in range(u(88)) if name(u(u(92)+8*i+4))==n]
 return struct.pack('<H',a)
old=b'\x6e\x30'+ix('setSysClassValue')
pos=b.index(old)
assert b.count(old)==1
b[pos:pos+4]=b'\x71\x30'+ix('powerLepton')
b[12:32]=hashlib.sha1(b[32:]).digest()
struct.pack_into('<I',b,8,zlib.adler32(b[12:]))
with zipfile.ZipFile('bridge16.jar','w') as z:z.writestr('classes.dex',b)
print('OK')
