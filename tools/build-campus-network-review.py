"""Requires shapely. Builds reviewed geometry from explicit region roles; never infers walkability."""
import json,math,sys,hashlib,heapq
from pathlib import Path
from shapely.geometry import Polygon, LineString, Point
from shapely.ops import unary_union
from shapely.validation import explain_validity
source,out=map(Path,sys.argv[1:3]);data=json.loads(source.read_text(encoding='utf-8-sig'));out.mkdir(parents=True,exist_ok=True)
R=6371008.8;cos=math.cos(math.radians(39.733))
def xy(p):return (math.radians(p['longitude']-116.17)*R*cos,math.radians(p['latitude']-39.733)*R)
def gps(x,y):return {'latitude':39.733+math.degrees(y/R),'longitude':116.17+math.degrees(x/R/cos)}
def poly(ps):return Polygon([xy(p) for p in ps])
def ring(p):return [gps(x,y) for x,y in list(p.exterior.coords)[:-1]]
regions={r['id']:poly(r['outline']) for r in data['regions']}
rooms={r['zone']:regions[r['id']] for r in data['regions'] if r['purpose']=='campus'}
doors={d['id']:{k:poly(d[k]) for k in ['firstSide','secondSide','transitOutline']} for d in data['doors']}
internal={k:regions[k] for k in ['inpath_northeast_N','inpath_northeast_S']}
for i in range(1,4):internal[f'door_north_east_{i}:corridor']=doors[f'door_north_east_{i}']['transitOutline']
external={'outpath_east':regions['outpath_east'],'door_east':regions['door_east'],'door_north_south:corridor':doors['door_north_south']['transitOutline']}
audit={'networks':{},'doorSideGaps':{},'invalid':[],'eastBoundary':{}}
for name,p in list(regions.items())+[(f'{id}/{role}',p) for id,parts in doors.items() for role,p in parts.items()]:
    if not p.is_valid:audit['invalid'].append({'id':name,'reason':explain_validity(p)})
def components(items):
    pending=set(items);groups=[]
    while pending:
        group={min(pending)};pending-=group
        while True:
            add={k for k in pending if any(items[k].intersects(items[j]) for j in group)}
            if not add:break
            group|=add;pending-=add
        groups.append(sorted(group))
    return groups
for name,items in [('internal',internal),('external',external)]:
    audit['networks'][name]={'exactComponents':components(items),'boundaryToleranceMeters':0.5,'toleranceConnected':unary_union([p.buffer(.25) for p in items.values()]).geom_type=='Polygon','links':[{'from':a,'to':b,'gapMeters':round(items[a].distance(items[b]),3)} for i,a in enumerate(items) for b in list(items)[i+1:]]}
for id,parts in doors.items():audit['doorSideGaps'][id]=[round(parts[k].distance(parts['transitOutline']),3) for k in ['firstSide','secondSide']]
gate=regions['door_east'];east=rooms['EAST'];inside=gate.intersection(east);outside=gate.difference(east);line=gate.intersection(east.boundary)
audit['eastBoundary']={'insideType':inside.geom_type,'outsideType':outside.geom_type,'insideAreaMeters2':round(inside.area,2),'outsideAreaMeters2':round(outside.area,2),'crossingLengthMeters':round(line.length,2),'manualInsideOutsideCampusMeters2':round(regions['door_eastin'].difference(east).area,2),'manualOutsideInsideCampusMeters2':round(regions['door_eastout'].intersection(east).area,2)}
passages=[]
for name,items in [('internal',internal),('external',external)]:
    portals=[]
    if name=='internal':
        for i in range(1,4):
            id=f'door_north_east_{i}'
            for role,zone in [('firstSide','NORTH'),('secondSide','EAST')]:portals.append({'id':f'{id}:{zone}','zone':zone,'side':ring(doors[id][role]),'minInteriorDepthMeters':0})
    else:
        if inside.geom_type=='Polygon' and inside.area>0 and outside.area>0:portals.append({'id':'door_east:EAST','zone':'EAST','side':ring(inside),'minInteriorDepthMeters':3})
        for role,zone in [('firstSide','NORTH'),('secondSide','SOUTH')]:portals.append({'id':f'door_north_south:{zone}','zone':zone,'side':ring(doors['door_north_south'][role]),'minInteriorDepthMeters':0})
    passages.append({'id':name,'outlines':[ring(p) for p in items.values()],'portals':portals})
payload={'schemaVersion':'pinji-transit-review/1','coordinateSystem':'GCJ02','fieldVerified':False,'sourceSha256':hashlib.sha256(source.read_bytes()).hexdigest(),'schoolOutline':next(r['outline'] for r in data['regions'] if r['purpose']=='school'),'overviewAssetKey':'school-overview','rooms':[{'zone':r['zone'],'outline':r['outline'],'vectorAssetKey':r['zone'].lower()} for r in data['regions'] if r['purpose']=='campus'],'doors':[d for d in data['doors'] if d['id']=='flyover_north_south'],'passages':passages,'eastBoundaryWgsNote':'All coordinates GCJ02. 3m campus-depth confirmation, boundary alone is not an event.'}
for name,value in [('network-audit.json',audit),('transit.review.json',payload)]: (out/name).write_text(json.dumps(value,ensure_ascii=False,indent=2),encoding='utf-8')
# Geometric replay paths, NOT recorded human tracks. Buffers stay below runtime's 0.5m edge tolerance.
replays=[]
for network,entry_id,exit_id in [('internal','door_north_east_1:NORTH','door_north_east_2:EAST'),('external','door_east:EAST','door_north_south:NORTH'),('external','door_east:EAST','door_north_south:SOUTH')]:
    passage=next(p for p in passages if p['id']==network)
    portals={p['id']:p for p in passage['portals']}
    def interior(id):
        p=portals[id];shape=poly(p['side']).intersection(rooms[p['zone']].buffer(-max(1,p['minInteriorDepthMeters']+.5)))
        if shape.is_empty:raise ValueError(f'No reliable interior in {id}')
        return shape.representative_point()
    start,end=interior(entry_id),interior(exit_id)
    space=unary_union([poly(p) for p in passage['outlines']]+[poly(p['side']) for p in passage['portals']]).buffer(.25,join_style=2)
    if space.geom_type!='Polygon':raise ValueError(f'{network} replay space disconnected')
    nodes=[start,end]+[Point(x,y) for x,y in list(space.exterior.coords)[:-1]]
    adj=[[] for _ in nodes]
    for i,a in enumerate(nodes):
        for j in range(i):
            b=nodes[j]
            if space.buffer(.0001).covers(LineString([a,b])):
                dist=a.distance(b);adj[i].append((j,dist));adj[j].append((i,dist))
    heap=[(0,0)];dist={0:0};prev={}
    while heap:
        d,i=heapq.heappop(heap)
        if i==1:break
        if d>dist[i]:continue
        for j,w in adj[i]:
            nd=d+w
            if nd<dist.get(j,float('inf')):dist[j]=nd;prev[j]=i;heapq.heappush(heap,(nd,j))
    if 1 not in dist:raise ValueError('No geometric replay path')
    route=[1]
    while route[-1]!=0:route.append(prev[route[-1]])
    route=list(reversed(route));points=[]
    for a,b in zip(route,route[1:]):
        line=LineString([nodes[a],nodes[b]]);steps=max(1,math.ceil(line.length/3))
        for k in range(steps):
            pt=line.interpolate(k/steps,normalized=True);points.append(gps(pt.x,pt.y))
    points.extend([gps(end.x,end.y)]*3)
    replays.append({'network':network,'entry':entry_id,'exit':exit_id,'origin':portals[entry_id]['zone'],'target':portals[exit_id]['zone'],'points':points,'kind':'computed geometry replay, not field GPS'})
(out/'geometry-replays.json').write_text(json.dumps(replays,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(audit,ensure_ascii=False,indent=2))
