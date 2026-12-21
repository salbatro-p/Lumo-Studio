import bpy as b,sys,os,numpy as np
for path in sys.argv[sys.argv.index('--')+1:]:
 b.ops.wm.read_factory_settings(use_empty=True)
 sc=b.context.scene;sc.render.fps=30
 b.ops.import_scene.gltf(filepath=os.path.abspath(path))
 ms=[ob for ob in sc.objects if ob.type=='MESH' and len(ob.data.vertices)!=42]
 assert len(ms)>0 and len(b.data.actions)>0
 shapes=[ob for ob in ms if ob.data.shape_keys]
 print('IMPORTED',path,len(ms),'meshes',len(b.data.actions),'actions',[(ob.name,len(ob.data.shape_keys.key_blocks)) for ob in shapes],[(a.name,tuple(a.frame_range)) for a in b.data.actions][:3],flush=True)
 values=[]
 for i in range(241):
  sc.frame_set(i)
  values.append([k.value for ob in shapes for k in ob.data.shape_keys.key_blocks])
  if i in [0,25,80,130,232]:
   graph=b.context.evaluated_depsgraph_get()
   points=[]
   for ob in ms:
    n=ob.evaluated_get(graph);xyz=np.empty(len(n.data.vertices)*3,'f');n.data.vertices.foreach_get('co',xyz);xyz=xyz.reshape(-1,3);M=np.asarray(n.matrix_world);points.append(xyz@M[:3,:3].T+M[:3,3])
   p=np.vstack(points)
   print('BOUNDS',i,len(p),p.min(0).round(3),p.max(0).round(3),flush=True)
   assert np.isfinite(p).all() and np.max(np.abs(p))<4
 names=[k.name for ob in shapes for k in ob.data.shape_keys.key_blocks]
 print('ANIMATED',[(k,round(float(m),3)) for k,m in zip(names,np.ptp(values,axis=0)) if m>0.01],flush=True)
 assert max(np.ptp(values,axis=0))>.3 and (np.max(values,axis=0)[names.index('Opensmile' if 'Opensmile' in names else 'Jaw')]>.25)
 print('PASS',path,flush=True)
