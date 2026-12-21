"""Bake a mobile 3D rig from Blender Studio's Snow 4.2. Run with --disable-autoexec."""
import bpy as b, numpy as np, struct,sys,math
from mathutils import Matrix,Quaternion,Vector
rig=b.data.objects['RIG-Snow'];B=rig.pose.bones;dg=b.context.evaluated_depsgraph_get()
for side in ['left','right']:B['Properties']['ik_'+side+'_upperarm']=0.
def update():
 rig.update_tag();b.context.view_layer.update()
parts=['head','hair_base','eyebrows','eye_anim','teeth_lower','teeth_upper','gums_lower','gums_upper','tongue','body','shirt','pants','shoes_base','shoes_bottom','shoes_parts']
objects=[b.data.objects['GEO-snow-'+k] for k in parts]
for ob,k in zip(objects,parts):
 for m in ob.modifiers:
  if m.type=='SUBSURF':m.driver_remove('levels');m.levels=1 if k in ('head','hair_base','eyebrows','eye_anim','shirt') else 0
  if m.name=='Auto Smooth':m.show_viewport=False
# Matrices are in Blender world space. Each arm is evaluated with the source FK chain.
V=Vector
def frame(direction,palm):
 y=V(direction).normalized();z=V(palm).cross(y).normalized();x=y.cross(z)
 return Matrix((x,y,z)).transposed()
def chain(side,data):
 s=1 if side=='L' else -1
 base=frame((s,0,0),(0,0,-1))
 dirs=[(s*x,y,z) for x,y,z in data[:3]]
 up=V(dirs[0]).normalized()
 elbow=V(dirs[1]).normalized()
 # The bend axis is shared by the humerus and radius.
 sideaxis=up.cross(elbow)
 if sideaxis.length<.04:sideaxis=V((-s,0,0))
 sideaxis.normalize()
 if sideaxis.x*s>0:sideaxis.negate()
 wrist=(s*data[3][0],data[3][1],data[3][2])
 mats=[frame(up,sideaxis),frame(elbow,sideaxis),frame(dirs[2],wrist)]
 last=Matrix.Identity(3);out=[]
 for name,m in zip(['UpperArm','Forearm','Wrist'],mats):
  p=B['FK-'+name+'.'+side];rest=p.bone.matrix_local.to_3x3()
  delta=m@base.transposed()
  local=rest.inverted()@last.inverted()@delta@rest
  out.append((p,local.to_quaternion()));last=delta
 return out
idle=[(.225,.06,-1),(.02,-.34,-1),(.04,-.29,-1),(-1,-.2,.06)]
wave=[(.56,-.52,-.79),(-.14,-.59,1),(-.05,-.17,1),(-.11,-1,.04)]
point=[(.42,-.52,-.91),(-.35,-.78,.83),(-.02,-.23,1),(-.66,-1,0)]
show=[(.26,-.23,-1),(.23,-.95,.65),(.13,-.93,.41),(-.28,.45,1)]
shrug=[(.48,-.02,-.81),(.2,-.8,.8),(.4,-.8,.27),(-.14,.33,1)]
think=[(.15,-.4,-.96),(-.61,-.52,.76),(-.5,-.11,1),(-.97,.3,-.16)]
welcome=[(.5,-.46,-1),(.33,-.85,.74),(.4,-.72,.35),(-.51,.4,.83)]
def arms(data,t=1):
 for side in 'LR':
  for (p,q),(_,target) in zip(chain(side,idle),chain(side,data.get(side,idle))):
   p.rotation_euler=q.slerp(target,t).to_euler(p.rotation_mode)
 update()
def action(name):
 a=b.data.actions[name];rig.animation_data.action=a;b.context.scene.frame_set(int(a.frame_range[0]));update()
def detach():
 rig.animation_data.action=None;update()
def arr(items,name,count,dtype='f'):
 out=np.empty(len(items)*count,dtype=dtype);items.foreach_get(name,out)
 return out.reshape(-1,count)
def geo(ob):
 m=ob.evaluated_get(dg);mesh=m.data
 pos=arr(mesh.vertices,'co',3);norm=arr(mesh.vertices,'normal',3)
 p=np.concatenate((pos[:,[0,2,1]],norm[:,[0,2,1]]),1);p[:,[2,5]]*=-1
 return p
def elements(ob,k):
 o=ob.evaluated_get(dg);m=o.data;m.calc_loop_triangles()
 tri=arr(m.loop_triangles,'loops',3,'i').ravel()
 mat=arr(m.loop_triangles,'material_index',1,'i').ravel().repeat(3)
 uv=arr(m.uv_layers['UVMap'].data,'uv',2)[tri]
 indices=arr(m.loops,'vertex_index',1,'i').ravel()[tri]
 a=np.c_[indices,mat,np.round(uv*20000)].astype('i')
 keys,inverse=np.unique(a,axis=0,return_inverse=True)
 ids=keys[:,0];mat=keys[:,1];uv=keys[:,2:]/20000.
 xyz=geo(ob);raw=xyz[ids]
 u=uv[:,0];v=uv[:,1];tile=np.floor(u+.000001).astype('i')
 kind=np.zeros(len(mat))
 if k in ('head','body'):
  if k=='head':kind=mat.copy()
  uv[:,0]=np.where(tile==0,u*.5,.5+.25*(u-1))
  uv[:,1]=np.where(tile==0,(1-v)*.5,.5+.25*(1-v))
 elif k in ('hair_base','eyebrows'):
  kind[:]=4;uv[:,0]=.5+.5*np.clip(u,0,1);uv[:,1]=(1-v)*.5
 elif k=='shirt':
  kind[:]=5;uv[:,0]=u*.5;uv[:,1]=.5+.5*(1-v)
 elif k=='pants' or k.startswith('shoes'):
  kind[:]=6;uv[:,0]=(.5 if k=='pants' else .75)+.25*u;uv[:,1]=.75+.25*(1-v)
 elif k=='eye_anim':kind=7+mat
 elif k.startswith('teeth'):kind[:]=10
 elif k.startswith('gums'):kind[:]=11
 else:kind[:]=12
 # Mesh cavity term, evaluated in object space before UV splitting.
 edges=arr(m.edges,'vertices',2,'i')
 v1,v2=edges[:,0],edges[:,1];offset=xyz[v2,:3]-xyz[v1,:3];offset/=np.maximum(1e-7,np.linalg.norm(offset,axis=1,keepdims=True))
 neigh=np.zeros_like(xyz[:,:3]);np.add.at(neigh,v1,offset);np.add.at(neigh,v2,-offset)
 cavity=np.sum(neigh*xyz[:,3:],axis=1)/np.maximum(1,np.bincount(edges.ravel(),minlength=len(xyz)))
 ambient=np.clip(1-cavity[ids]*1.08,.38,1.055)
 weight=np.clip((raw[:,1]-1.405)/.105,0,1) if k in ('head','body') else np.full(len(ids),float(k not in ['pants','shirt'] and not k.startswith('shoes')))
 if k=='body':weight*=np.clip((.16-np.abs(raw[:,0]))/.06,0,1)
 assert len(ids)<65536
 return ids,np.c_[raw,uv,kind,ambient,weight].astype('<f4'),inverse.ravel().astype('<u2')
arms({});action('Hand Relaxed');detach()
for k in ('Mouth Default','Eyemask Default'):action(k);detach()
base=[];indices=[];ranges=[];mapping=[]
for ob,k in zip(objects,parts):
 ids,v,t=elements(ob,k);base.append(v);mapping.append(ids);indices.append(t);ranges.append([len(v),len(t)])
 print(k,len(v),len(t)//3,flush=True)
base=np.concatenate(base);indices=np.concatenate(indices);poses=[]
def record(label,section='face',side=0):
 ary=np.zeros((len(base),6),'f');off=0
 for i,(ob,ids,k) in enumerate(zip(objects,mapping,parts)):
  if (i<9 and section=='face') or (i in (9,10) and section=='body'):
   ary[off:off+len(ids)]=geo(ob)[ids]-base[off:off+len(ids),:6]
  off+=len(ids)
 if side:ary[side*base[:,0]<0]=0
 mask=(np.max(abs(ary[:,:3]),axis=1)>.000019)|(np.max(abs(ary[:,3:]),axis=1)>.006)
 idx=np.flatnonzero(mask)
 data=ary[mask];scale=np.maximum(.00001,np.max(abs(data),axis=0)/32760.)
 poses.append((label,idx.astype('<i4'),scale.astype('<f4'),np.round(data/scale).astype('<i2')))
 print('pose',label,len(idx),round(float(abs(data[:,:3]).max()),4),flush=True)
for name in ['Opensmile','Oo','Uu','Teethsmile','Ff','Compressed','Narrow','Openfrown']:
 action('Mouth '+name);record(name)
action('Mouth Default');detach()
for name in ['Closed','Scared','Relaxed','Cocky']:
 action('Eyemask '+name);record(name)
 if name=='Closed':record('Wink',side=1)
action('Eyemask Default');detach()
for label,sides,hand in [('Wave',{'L':wave},'Spread'),('Point',{'L':point},'Point'),('Show',{'L':show},'Relaxed'),('Shrug',{'L':shrug,'R':shrug},'Relaxed'),('Think',{'L':think},'Point'),('Welcome',{'L':welcome,'R':welcome},'Relaxed')]:
 action('Hand '+hand);detach()
 for j in range(1,5):
  arms(sides,j*.25);record(label+str(j),'body')
 if label=='Wave':
  for j,d in enumerate([-.40,.4]):
   q=wave[:];q[2]=(d,-.14,1);arms({'L':q});record('Swing'+str(j),'body')
with open('Lumo2/assets/snow.bin','wb') as f:
 def ints(*nums):f.write(struct.pack('<'+'i'*len(nums),*nums))
 ints(52,len(base),len(indices),len(ranges),len(poses))
 for a in ranges:ints(*a)
 f.write(base.tobytes());f.write(indices.tobytes())
 for name,idx,scale,delta in poses:
  ints(len(name),len(idx));f.write(name.encode());f.write(scale.tobytes());f.write(idx.tobytes());f.write(delta.tobytes())
