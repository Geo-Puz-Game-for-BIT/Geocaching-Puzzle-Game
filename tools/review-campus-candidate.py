"""Audit and explicitly normalize the first field candidate; no guessed roads or widening."""
import json, math, hashlib, argparse
from pathlib import Path

parser=argparse.ArgumentParser()
parser.add_argument('source',type=Path)
parser.add_argument('output',type=Path)
args=parser.parse_args()
raw=args.source.read_bytes(); data=json.loads(raw.decode('utf-8-sig'))
args.output.mkdir(parents=True,exist_ok=True)
mapping={'reg_north_side':('campus','NORTH'),'reg_east_side':('campus','EAST'),'reg_south_side':('campus','SOUTH'),'reg_whole_campus':('school',None)}
changes=[]
for r in data['regions']:
    if r['id'] in mapping:
        purpose,zone=mapping[r['id']];changes.append({'id':r['id'],'before':{'purpose':r['purpose'],'zone':r['zone']},'after':{'purpose':purpose,'zone':zone}});r.update(purpose=purpose,zone=zone)
    if r['id']=='door_north':r['id']='door_east'
for f in data['sourceCalibration']['features']:
    if f['entityId'] in mapping:
        purpose,zone=mapping[f['entityId']];f['purpose']=purpose
        if zone:f['zone']=zone
    if f['entityId']=='door_north':f.update(entityId='door_east',name='东门',zone='EAST')
data['review']={'sourceSha256':hashlib.sha256(raw).hexdigest(),'changes':changes,'activation':'review-only; no topology or field verification inferred'}
(args.output/'candidate.normalized.json').write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
lat0=39.733
def poly(ps):return [(math.radians(p['longitude']-116.17)*6371008.8*math.cos(math.radians(lat0)),math.radians(p['latitude']-lat0)*6371008.8) for p in ps]
def edges(p):return list(zip(p,p[1:]+p[:1]))
def pd(p,a,b):
    dx,dy=b[0]-a[0],b[1]-a[1];d=dx*dx+dy*dy
    t=max(0,min(1,((p[0]-a[0])*dx+(p[1]-a[1])*dy)/d)) if d else 0
    return math.hypot(p[0]-a[0]-t*dx,p[1]-a[1]-t*dy)
def cross(a,b,c):return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])
def hit(a,b,c,d):return (cross(a,b,c)*cross(a,b,d)<0 and cross(c,d,a)*cross(c,d,b)<0) or min(pd(a,c,d),pd(b,c,d),pd(c,a,b),pd(d,a,b))<1e-7
def inside(p,q):
    if min(pd(p,a,b) for a,b in edges(q))<.01:return True
    result=False
    for a,b in edges(q):
        if (a[1]>p[1])!=(b[1]>p[1]) and p[0]<(b[0]-a[0])*(p[1]-a[1])/(b[1]-a[1])+a[0]:result=not result
    return result
def gap(p,q):
    if any(inside(x,q) for x in p) or any(inside(x,p) for x in q) or any(hit(a,b,c,d) for a,b in edges(p) for c,d in edges(q)):return 0
    return min([pd(x,a,b) for x in p for a,b in edges(q)]+[pd(x,a,b) for x in q for a,b in edges(p)])
def self_cross(p):
    return [[i,j] for i,(a,b) in enumerate(edges(p)) for j,(c,d) in enumerate(edges(p)) if j>i+1 and not(i==0 and j==len(p)-1) and hit(a,b,c,d)]
def outside(p,q):return [i for i,x in enumerate(p) if not inside(x,q)]
regions={r['id']:poly(r['outline']) for r in data['regions']}
rooms={r['zone']:regions[r['id']] for r in data['regions'] if r['purpose']=='campus'}
school=regions['reg_whole_campus']; report={'sourceSha256':hashlib.sha256(raw).hexdigest(),'regions':[],'doors':[],'networkDistances':[]}
for r in data['regions']:
    p=regions[r['id']];report['regions'].append({'id':r['id'],'selfCrossingEdges':self_cross(p),'areaMeters2':round(abs(sum(a[0]*b[1]-b[0]*a[1] for a,b in edges(p)))/2,2),'outsideTaskVertexIndices':outside(p,school)})
roads={k:v for k,v in regions.items() if k.startswith('inpath') or k=='outpath_east'}
for d in data['doors']:
    a,b,t=[poly(d[k]) for k in ['firstSide','secondSide','transitOutline']]
    report['doors'].append({'id':d['id'],'selfCrossingEdges':[self_cross(a),self_cross(b),self_cross(t)],'sideCampusGapsMeters':[round(gap(a,rooms[d['firstZone']]),2),round(gap(b,rooms[d['secondZone']]),2)],'sideCorridorGapsMeters':[round(gap(a,t),2),round(gap(b,t),2)],'sideOutsideCampusVertexIndices':[outside(a,rooms[d['firstZone']]),outside(b,rooms[d['secondZone']])],'sideOutsideCorridorVertexIndices':[outside(a,t),outside(b,t)],'roadGapsMeters':{k:round(gap(t,v),2) for k,v in roads.items()}})
for k,p in roads.items():
    for k2,p2 in regions.items():
        if k2 in roads or k2=='door_east':report['networkDistances'].append({'from':k,'to':k2,'gapMeters':round(gap(p,p2),2)})
(args.output/'geometry-audit.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
