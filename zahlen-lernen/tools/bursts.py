import soundfile as sf, numpy as np, sys
def bursts(f):
    x,sr=sf.read(f); n=int(.02*sr)
    e=np.array([np.sqrt((x[i:i+n]**2).mean()) for i in range(0,len(x)-n,n)])
    on=e>e.max()*0.08; segs=[];start=None
    for i,v in enumerate(list(on)+[False]):
        if v and start is None: start=i
        if not v and start is not None:
            if i-start>2: segs.append((start*0.02,i*0.02))
            start=None
    # merge gaps < 0.35 s (normal pauses inside a word)
    m=[]
    for s in segs:
        if m and s[0]-m[-1][1]<0.35: m[-1]=(m[-1][0],s[1])
        else: m.append(s)
    return m
if __name__=='__main__':
    for f in sys.argv[1:]:
        b=bursts(f)
        if len(b)!=1: print(f,[(round(a,2),round(c,2)) for a,c in b])
