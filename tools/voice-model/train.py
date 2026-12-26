import numpy as np,sys,warnings,struct
warnings.filterwarnings('ignore')
from sklearn.ensemble import HistGradientBoostingClassifier as GBT
sys.argv=['x','det/y6.npy','det/h6.npy']; exec(open('det/gate.py').read().split("show('current")[0])
A6=np.load(sys.argv[1]); X=np.nan_to_num(np.load('det/c6.npy').astype(np.float64)); near=A6[:,25]
w=np.where(near>0,0.0,1.0)
mk=lambda: GBT(max_iter=300,learning_rate=0.08,max_leaf_nodes=31,l2_regularization=1.0,early_stopping=False,random_state=0)
uc=np.unique(clip); r=np.random.default_rng(1); r.shuffle(uc); folds=np.array_split(uc,5); med=np.median(t)
for sn,ss in [('5-fold',[np.isin(clip,f) for f in folds]),('time',[t>=med,t<med])]:
    p=np.zeros(len(y))
    for te in ss:
        tr=(~te)&(w>0); p[te]=mk().fit(X[tr],y[tr]).predict_proba(X[te])[:,1]
    np.save(f'det/fin_{sn}.npy',p)
    for thr in [0.4,0.5,0.6]:
        c,f,q=run((p>=thr)*1.0)
        bands=[f'{sum(x[0] for x in c if lo<=x[1]<hi)}/{sum(1 for x in c if lo<=x[1]<hi)}' for lo,hi in [(0,30),(30,60),(60,200)]]
        print(f'{sn} p>={thr}: {sum(x[0] for x in c)}/139 talk ({" ".join(bands)}), {len(f)} false',flush=True)
m=mk().fit(X[w>0],y[w>0])
preds=[pr[0] for pr in m._predictors]
with open('det/voice_trees.bin','wb') as fh:
    fh.write(struct.pack('<id',len(preds),float(np.ravel(m._baseline_prediction)[0])))
    for tr in preds:
        nd=tr.nodes; fh.write(struct.pack('<i',len(nd)))
        for n in nd:
            fh.write(struct.pack('<idiibbd',int(n['feature_idx']),float(n['num_threshold']),int(n['left']),int(n['right']),int(n['is_leaf']),int(n['missing_go_to_left']),float(n['value'])))
import pickle; pickle.dump(m,open('det/final_model.pkl','wb'))
print('exported',len(preds),'trees')
