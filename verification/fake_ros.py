import socket, threading, hashlib, sys, json, os, time

class Fake:
    def __init__(self, legacy=False):
        self.legacy=legacy
        self.users={}      # username -> dict
        self.hs={}
        self.exec_log=[]   # (cmd, words)
        self.next_id=1
        self.fault=None    # 'drop_after_exec:<cmd>' one-shot ; 'drop_before_exec' one-shot
        self.sessions=[]
        self.lock=threading.Lock()
        self.conn_count=0
    def start(self,port):
        s=socket.socket(); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('127.0.0.1',port)); s.listen(5)
        self.srv=s
        threading.Thread(target=self.accept,daemon=True).start()
    def accept(self):
        while True:
            c,_=self.srv.accept(); self.conn_count+=1
            threading.Thread(target=self.handle,args=(c,),daemon=True).start()

def enc_len(n):
    if n<0x80: return bytes([n])
    if n<0x4000: n|=0x8000; return bytes([n>>8&255,n&255])
    if n<0x200000: n|=0xC00000; return bytes([n>>16&255,n>>8&255,n&255])
    if n<0x10000000: n|=0xE0000000; return bytes([n>>24&255,n>>16&255,n>>8&255,n&255])
    return b'\xf0'+n.to_bytes(4,'big')

def rd(c,n):
    b=b''
    while len(b)<n:
        x=c.recv(n-len(b))
        if not x: raise EOFError
        b+=x
    return b
def read_len(c):
    b=rd(c,1)[0]
    if b&0x80==0: return b
    if b&0xC0==0x80: return ((b&0x3F)<<8)|rd(c,1)[0]
    if b&0xE0==0xC0: r=rd(c,2); return ((b&0x1F)<<16)|(r[0]<<8)|r[1]
    if b&0xF0==0xE0: r=rd(c,3); return ((b&0x0F)<<24)|(r[0]<<16)|(r[1]<<8)|r[2]
    r=rd(c,4); return int.from_bytes(r,'big')
def read_sentence(c):
    w=[]
    while True:
        n=read_len(c)
        if n==0: return w
        w.append(rd(c,n).decode('utf-8'))
def word(s): b=s.encode(); return enc_len(len(b))+b
def send(c,sentence):
    c.sendall(b''.join(word(w) for w in sentence)+b'\x00')
def attrs(words):
    d={}
    for w in words[1:]:
        if w.startswith('='):
            k,_,v=w[1:].partition('='); d[k]=v
    return d

def handle(self,c):
    challenge=bytes.fromhex('00112233445566778899aabbccddeeff')
    try:
        while True:
            s=read_sentence(c)
            cmd=s[0]; a=attrs(s)
            with self.lock: self.exec_log.append((cmd,list(s)))
            if cmd=='/login':
                if self.legacy:
                    if 'response' in a:
                        exp='00'+hashlib.md5(b'\x00'+b'secret'+challenge).hexdigest()
                        if a['response']==exp: send(c,['!done'])
                        else: send(c,['!trap','=message=cannot log in']); send(c,['!done'])
                    else: send(c,['!done','=ret='+challenge.hex()])
                else:
                    if a.get('name')=='admin' and a.get('password')=='secret': send(c,['!done'])
                    else: send(c,['!trap','=message=invalid user name or password (6)']); send(c,['!done'])
                continue
            f=self.fault
            if f=='drop_before_exec': self.fault=None; c.close(); return
            self.exec_log[-1]=(cmd,list(s))
            replies=self.run(cmd,s,a)
            if f and f.startswith('drop_after_exec:') and cmd==f.split(':',1)[1]:
                self.fault=None; c.close(); return
            if f=='drop_mid_stream' and cmd.endswith('/print'):
                self.fault=None
                for r in replies[:2]: send(c,r)
                c.close(); return
            for r in replies: send(c,r)
    except Exception as e:
        try: c.close()
        except: pass
Fake.handle=handle

def run(self,cmd,s,a):
    UM='/tool/user-manager'
    q={w[1:].split('=',1)[0]:w[1:].split('=',1)[1] for w in s if w.startswith('?') and '=' in w}
    if cmd=='/test/len':
        return [['!re','=len='+str(len(a.get('data','')))],['!done']]
    if cmd=='/system/resource/print':
        return [['!re','=version=6.49.23 (stable)','=board-name=RB1100AHx4','=free-hdd-space=35778560','=total-hdd-space=134217728','=cpu-load=7'],['!done']]
    if cmd=='/system/identity/print': return [['!re','=name=MikroTik'],['!done']]
    if cmd==UM+'/user/add':
        u=a.get('username')
        if u in self.users: return [['!trap','=message=failure: already have such user'],['!done']]
        self.users[u]={'.id':'*%X'%self.next_id,'username':u,'password':a.get('password',''),'customer':a.get('customer'),'actual-profile':'','comment':a.get('comment',''),'shared-users':a.get('shared-users','1'),'bind':a.get('caller-id-bind-on-first-use','no')}
        self.next_id+=1
        return [['!done','=ret='+self.users[u]['.id']]]
    if cmd==UM+'/user/create-and-activate-profile':
        u=self.users.get(a.get('numbers'))
        if not u: return [['!trap','=message=no such item'],['!done']]
        if a.get('profile')=='BAD': return [['!trap','=message=no such profile'],['!done']]
        u.setdefault('acts',0); u['acts']+=1; u['actual-profile']=a.get('profile'); return [['!done']]
    if cmd==UM+'/user/print':
        rows=list(self.users.values())
        if 'username' in q: rows=[r for r in rows if r['username']==q['username']]
        out=[]
        for r in rows:
            out.append(['!re','=.id='+r['.id'],'=username='+r['username'],'=password='+r['password'],'=customer='+str(r['customer']),'=actual-profile='+r['actual-profile'],'=comment='+r['comment'],'=shared-users='+r['shared-users'],'=disabled=false','=uptime-used=1d02:03:04','=download-used=1000','=upload-used=500','=active-sessions=0'])
        out.append(['!done']); return out
    if cmd==UM+'/user/remove':
        for k,v in list(self.users.items()):
            if v['.id']==a.get('.id'): del self.users[k]; return [['!done']]
        return [['!trap','=message=no such item'],['!done']]
    if cmd==UM+'/session/print':
        out=[['!re']+['='+k+'='+v for k,v in ss.items()] for ss in self.sessions]
        out.append(['!done']); return out
    if cmd=='/ip/hotspot/user/add':
        n=a.get('name')
        if n in self.hs: return [['!trap','=message=failure: already have user with this name for this server'],['!done']]
        self.hs[n]={'.id':'*H%d'%self.next_id,'name':n,'comment':a.get('comment','')}; self.next_id+=1
        return [['!done','=ret='+self.hs[n]['.id']]]
    if cmd=='/ip/hotspot/user/print':
        rows=[r for r in self.hs.values() if 'name' not in q or r['name']==q['name']]
        return [['!re','=.id='+r['.id'],'=name='+r['name'],'=comment='+r['comment']] for r in rows]+[['!done']]
    if cmd==UM+'/customer/print': return [['!re','=login=admin'],['!done']]
    if cmd=='/system/clock/print': return [['!re','=date=dec/18/2026','=time=%s'%self.clock_time],['!done']]
    return [['!trap','=message=no such command prefix'],['!done']]
Fake.run=run
Fake.clock_time='08:41:36'

if __name__=='__main__':
    f=Fake(legacy=len(sys.argv)>2 and sys.argv[2]=='legacy'); f.start(int(sys.argv[1]))
    # control channel on port+1000: JSON commands
    ctl=socket.socket(); ctl.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); ctl.bind(('127.0.0.1',int(sys.argv[1])+1000)); ctl.listen(5)
    while True:
        c,_=ctl.accept()
        line=c.makefile().readline().strip()
        if line.startswith('fault '): f.fault=line[6:]; c.sendall(b'ok\n')
        elif line.startswith('sessions '): f.sessions=json.loads(line[9:]); c.sendall(b'ok\n')
        elif line.startswith('count '):
            cmd=line[6:]; n=sum(1 for x,_ in f.exec_log if x==cmd); c.sendall((str(n)+'\n').encode())
        elif line=='users': c.sendall((json.dumps(f.users)+'\n').encode())
        elif line=='conns': c.sendall((str(f.conn_count)+'\n').encode())
        elif line.startswith('clock '): f.clock_time=line[6:]; c.sendall(b'ok\n')
        c.close()
