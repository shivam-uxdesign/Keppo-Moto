# Vectorised, identical to cref.Combined, for training. Rows match y6.npy.
import json,subprocess,numpy as np,datetime,csv,bisect,sys,os
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from cref import Hand,Resample,SWIN,FB,DCT,N,SR,R
from scipy.signal import lfilter
from ai_edge_litert.interpreter import Interpreter
D=OUT=None; LIMIT=10**9
yam=Interpreter(model_path=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','models','yamnet.tflite')); yam.allocate_tensors()
yi=yam.get_input_details()[0]['index']; yo=yam.get_output_details()[0]['index']
def Y(x): yam.set_tensor(yi,x.astype(np.float32)); yam.invoke(); return yam.get_tensor(yo)[0].astype(float)
iso=lambda s: datetime.datetime.fromisoformat(s.replace('Z','+00:00')).timestamp()
def dec(p):
    b=subprocess.run(['ffmpeg','-v','error','-i',p,'-f','s16le','-ac','1','-ar',str(SR),'-'],capture_output=True).stdout
    return np.frombuffer(b,np.int16).astype(np.float64)/32768.0
def features(h,voices,speeds):
    n=len(voices); r=Resample()
    yf=lfilter([r.b0,r.b1,r.b2],[1,r.a1,r.a2],h[:n*N])
    L=n*N; K=int(np.floor((L-1+1)/r.step))+1
    c=-1+np.arange(K)*r.step; c=c[c<=L-1]
    x16=np.interp(c,np.arange(-1,L),np.concatenate([[0.0],yf]))
    emit=np.ceil(c-1e-9).astype(int)          # input index that emits each output
    m_end=np.searchsorted(emit,(np.arange(n)+1)*N-1,side='right')   # 16k samples emitted by end of chunk i
    yruns=list(range(15600,len(x16)+1,3840)); yvals=[Y(x16[m-15600:m]) for m in yruns]
    mruns=np.arange(512,len(x16)+1,256)
    mf=np.array([DCT@np.log(FB@(np.abs(np.fft.rfft(x16[m-512:m]*SWIN))**2)+1e-10) for m in mruns]) if len(mruns) else np.zeros((0,20))
    hand=Hand(); Hs=[]; Ys=[]; rows=[]
    for i in range(n):
        Hv=hand.step(h[i*N:(i+1)*N],voices[i],speeds[i]); Hs.append(Hv); Hs=Hs[-33:]
        j=np.searchsorted(yruns,m_end[i],side='right')-1; yv=yvals[j] if j>=0 else np.zeros(521)
        Ys.append(yv); Ys=Ys[-22:]
        k=np.searchsorted(mruns,m_end[i],side='right'); M=mf[max(0,k-62):k] if k>0 else np.zeros((1,20))
        Hm=np.array(Hs)
        rows.append(np.concatenate([Hv,Hm.mean(0),Hm.max(0),Hm.min(0),yv,np.mean(np.array(Ys),0),M.mean(0),M.std(0)]))
    return np.array(rows)
if __name__=='__main__':
    D=sys.argv[1]; OUT=sys.argv[2]
    rows_=list(csv.DictReader(open(D+'/voice-trace.csv'))); tt=np.array([int(r['t_ms'])/1000 for r in rows_])
    def tr(t): return rows_[min(bisect.bisect_left(tt,t),len(rows_)-1)]
    mj=json.load(open(D+'/moments.json')); out=[]; done=0
    for ci,m in enumerate(mj):
        if not m['file'].endswith('.mp4') or not m.get('clipStart'): continue
        vp=f"{D}/audio/{m['name']} voice.m4a"; ep=f"{D}/audio/{m['name']} engine.m4a"
        if not (os.path.exists(vp) and os.path.exists(ep)): continue
        v=dec(vp); e=dec(ep); n=min(len(v),len(e))//N; t0=iso(m['clipStart'])
        if done>=LIMIT: break
        rs=[tr(t0+(i+0.5)*N/SR) for i in range(n)]
        out.append(features(v,[float(r['voice']) for r in rs],[float(r['speed_kmh'] or 0) for r in rs])); done+=1
        print(m['name'],n,file=sys.stderr)
    np.save(OUT,np.vstack(out).astype(np.float32))
