# Streaming reference for the combined helmet-mic voice detector. Kotlin must match this.
import numpy as np, math
from collections import deque
SR=44100; N=2048; R=16000
# ---------- helmet hand features (helmet-only part of ref.py) ----------
freqs=np.arange(N//2+1)*SR/N
BANDS=[(80,300),(300,1000),(1000,3000),(3000,8000)]
BIDX=[(freqs>=a)&(freqs<b) for a,b in BANDS]
SPB=(freqs>=300)&(freqs<3000)
PASS=(freqs>=80)&(freqs<=1000)
WIN=0.5-0.5*np.cos(2*np.pi*np.arange(N)/(N-1))
LO,HI=SR//400,SR//75
def db(x): return 10*np.log10(x+1e-12)
def harm(x):
    X=np.fft.rfft(x); X[~PASS]=0; y=np.fft.irfft(X,N); y=y-y.mean()
    F=np.fft.rfft(y,2*N); ac=np.fft.irfft(F*np.conj(F),2*N)[:N]
    if ac[0]<=1e-9: return 0.0
    return float(np.max(ac[LO:HI]/ac[0]))
class Hand:
    def __init__(s): s.sp=deque(maxlen=108); s.rel=deque(maxlen=11); s.ha=deque(maxlen=22)
    def step(s,h,voice,speed):
        A=np.abs(np.fft.rfft(h*WIN))**2
        hb=np.array([db(A[i].sum()) for i in BIDX])
        speech=db(A[BIDX[1]].sum()+A[BIDX[2]].sum())
        a=A[SPB]+1e-12; flat=float(np.exp(np.mean(np.log(a)))/np.mean(a))
        ha=harm(h)
        s.sp.append(speech); rel=speech-np.percentile(list(s.sp),20)
        s.rel.append(rel); s.ha.append(ha)
        r=list(s.rel); hl=list(s.ha)
        return np.array([*(hb-hb.max()),hb[1]-hb[0],hb[2]-hb[0],hb[3]-hb[0],rel,flat,ha,
            np.mean(r),np.std(r),np.mean(hl[-11:]),np.mean([1.0 if x>0.5 else 0.0 for x in hl]),voice,speed/100])
# ---------- 44.1k -> 16k, as VoiceWindows ----------
class Resample:
    def __init__(s,fs=SR,f=7000.0):
        w=2*math.pi*f/fs; c=math.cos(w); al=math.sin(w)/(2/math.sqrt(2.0)); a0=1+al
        s.b0=(1-c)/2/a0; s.b1=(1-c)/a0; s.b2=(1-c)/2/a0; s.a1=-2*c/a0; s.a2=(1-al)/a0
        s.x1=s.x2=s.y1=s.y2=0.0; s.step=fs/R; s.pos=0.0; s.prev=0.0
    def feed(s,xs):
        out=[]
        for x in xs:
            y=s.b0*x+s.b1*s.x1+s.b2*s.x2-s.a1*s.y1-s.a2*s.y2
            s.x2=s.x1; s.x1=x; s.y2=s.y1; s.y1=y
            while s.pos<=1.0:
                out.append(s.prev+(y-s.prev)*s.pos); s.pos+=s.step
            s.pos-=1.0; s.prev=y
        return out
# ---------- wind scrub (causal spectral subtraction, overlap-add) ----------
F=512; H=256
SWIN=0.5-0.5*np.cos(2*np.pi*np.arange(F)/(F-1))
class Scrub:
    def __init__(s): s.buf=[]; s.hist=deque(maxlen=125); s.ola=np.zeros(F); s.n=0
    def feed(s,xs):
        """16 kHz samples in; scrubbed samples out (H at a time, 256 samples late)."""
        out=[]
        for v in xs:
            s.buf.append(v)
            if len(s.buf)==F:
                fr=np.array(s.buf); X=np.fft.rfft(fr*SWIN); P=np.abs(X)**2
                s.hist.append(P)
                Nn=np.percentile(np.array(s.hist),10,axis=0)
                g=np.maximum(1-2.0*Nn/(P+1e-12),0.05)
                s.ola+=np.fft.irfft(X*np.sqrt(g),F)*SWIN
                out.extend((s.ola[:H]/1.5).tolist())
                s.ola=np.concatenate([s.ola[H:],np.zeros(H)])
                s.buf=s.buf[H:]
        return out
# ---------- MFCC ----------
def mel(f): return 2595*np.log10(1+f/700)
def imel(m): return 700*(10**(m/2595)-1)
NM=40; fr=np.arange(257)*R/512; pts=imel(np.linspace(mel(80),mel(7600),NM+2))
FB=np.zeros((NM,257))
for m in range(NM):
    a,b,c=pts[m],pts[m+1],pts[m+2]
    FB[m]=np.clip(np.minimum((fr-a)/(b-a),(c-fr)/(c-b)),0,None)
DCT=np.cos(np.pi/NM*(np.arange(NM)[None,:]+0.5)*np.arange(20)[:,None])
class Windows:
    """Silero windows (64 context + 512) from a 16 kHz stream."""
    def __init__(s): s.p=[]; s.ctx=[0.0]*64
    def feed(s,xs):
        out=[]
        for v in xs:
            s.p.append(v)
            if len(s.p)==512:
                out.append(np.array(s.ctx+s.p,np.float32)); s.ctx=s.p[448:]; s.p=[]
        return out
class Combined:
    """Per 44.1 kHz chunk: the model's input vector. yamnet(x15600 float32) -> 521 scores."""
    def __init__(s,yamnet):
        s.hand=Hand(); s.res=Resample(); s.yam=yamnet
        s.r16=deque(maxlen=15600); s.since=0; s.yv=np.zeros(521)
        s.mbuf=deque(maxlen=512); s.mcount=0; s.mf=deque(maxlen=62)
        s.Hs=deque(maxlen=33); s.Ys=deque(maxlen=22)
    def step(s,h,voice,speed):
        Hv=s.hand.step(h,voice,speed)
        for v in s.res.feed(h):
            s.r16.append(v); s.since+=1
            if len(s.r16)==15600 and s.since>=3840:
                s.yv=np.asarray(s.yam(np.array(s.r16,np.float32)),float); s.since=0
            s.mbuf.append(v); s.mcount+=1
            if len(s.mbuf)==512 and s.mcount>=256:
                P=np.abs(np.fft.rfft(np.array(s.mbuf)*SWIN))**2
                s.mf.append(DCT@np.log(FB@P+1e-10)); s.mcount=0
        s.Hs.append(Hv); s.Ys.append(s.yv)
        Hm=np.array(s.Hs); M=np.array(s.mf) if s.mf else np.zeros((1,20))
        return np.concatenate([Hv,Hm.mean(0),Hm.max(0),Hm.min(0),s.yv,np.mean(np.array(s.Ys),0),M.mean(0),M.std(0)])
