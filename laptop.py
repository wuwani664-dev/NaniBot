import io,json,threading,time
from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
from PIL import Image,ImageDraw
F=[]
for n in range(8):
    o=io.BytesIO(); Image.effect_noise((1600,900),25+n).convert('RGB').save(o,'JPEG',quality=35); F.append(o.getvalue())
print('frame KB',[len(f)//1024 for f in F],flush=True)
class H(BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(self,*a): print(time.strftime('%H:%M:%S'),self.server.server_port,self.headers.get('Host'),self.headers.get('X-Tunnel-Token'),*a,flush=True)
    def js(self,o,code=200):
        b=json.dumps(o).encode(); self.send_response(code); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        if self.headers.get('X-Key')!='k': return self.js({'msg':'key'},403)
        if '/stream' in self.path:
            self.send_response(200); self.send_header('Content-Type','multipart/x-mixed-replace; boundary=frame'); self.send_header('Connection','close'); self.end_headers()
            t=time.perf_counter()
            for n in range(10**9):
                b=F[n%8]; self.wfile.write(b'--frame\r\nContent-Type: image/jpeg\r\nContent-Length: %d\r\n\r\n'%len(b)+b+b'\r\n')
                t=max(t+1/60,time.perf_counter()-0.02); time.sleep(max(0,t-time.perf_counter()))
        self.js({'running':['Indura'],'paused':[],'session':{'wins':3,'losses':1,'clears':3,'uptime_s':900,'max_clears':None}})
    def do_POST(self):
        b=self.rfile.read(int(self.headers.get('Content-Length',0))); print('BODY',b,flush=True); self.js({'msg':'Paused by test'})
for p in(8765,8766): threading.Thread(target=ThreadingHTTPServer(('127.0.0.1',p),H).serve_forever).start()
