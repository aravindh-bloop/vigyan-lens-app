"""Original VIGYAN LENS CC0 laboratory kit. Metres, Y-up, base-centred pivots."""
from pathlib import Path
import math,json,struct
OUT=Path(__file__).resolve().parents[2]/'Android/src/platform/ar/src/main/assets/models'
def vessel(name,profile,spout=False,marks=False,colour=(.6,.85,.95,.3)):
 verts=[]; inds=[]
 def quad(q):
  n=len(verts);verts.extend(q);inds.extend([n,n+1,n+2,n,n+2,n+3])
 def ring(r,y,a):
  extension=.009*max(0,math.cos(a+math.pi/2))**16 if spout and y>.08 else 0
  return ((r+extension)*math.cos(a),y,(r+extension)*math.sin(a))
 for i in range(40):
  a,b=2*math.pi*i/40,2*math.pi*(i+1)/40
  for (r,y),(s,z) in zip(profile,profile[1:]):quad([ring(r,y,a),ring(r,y,b),ring(s,z,b),ring(s,z,a)])
 glass_count=len(inds)
 if marks:
  for level in range(1,5):
   y=.016*level
   # Raised graduation ticks on the front; calibration is schematic, not measuring glassware.
   for i in range(6):
    a=-math.pi/2-.24+i*.08;b=a+.08;r=.0353
    quad([(r*math.cos(a),y,r*math.sin(a)),(r*math.cos(b),y,r*math.sin(b)),(r*math.cos(b),y+.001,r*math.sin(b)),(r*math.cos(a),y+.001,r*math.sin(a))])
 pos=b''.join(struct.pack('<3f',*v) for v in verts);idx=struct.pack('<'+'H'*len(inds),*inds);blob=pos+idx;blob+=b'\0'*((-len(blob))%4)
 access=[{'bufferView':0,'componentType':5126,'count':len(verts),'type':'VEC3','min':[min(v[i] for v in verts) for i in range(3)],'max':[max(v[i] for v in verts) for i in range(3)]}, {'bufferView':1,'componentType':5123,'count':glass_count,'type':'SCALAR'}]
 prim=[{'attributes':{'POSITION':0},'indices':1,'material':0}]
 if marks:
  access.append({'bufferView':1,'byteOffset':glass_count*2,'componentType':5123,'count':len(inds)-glass_count,'type':'SCALAR'})
  prim.append({'attributes':{'POSITION':0},'indices':2,'material':1})
 def mat(c):return {'doubleSided':True,'alphaMode':'BLEND','pbrMetallicRoughness':{'baseColorFactor':c,'metallicFactor':0,'roughnessFactor':.7},'extensions':{'KHR_materials_unlit':{}}}
 g={'asset':{'version':'2.0','generator':'VIGYAN LENS original CC0 kit'},'extensionsUsed':['KHR_materials_unlit'],'scene':0,'scenes':[{'nodes':[0]}],'nodes':[{'mesh':0}],'meshes':[{'primitives':prim}],'materials':[mat(colour),mat([.05,.1,.15,1])],'buffers':[{'byteLength':len(blob)}],'bufferViews':[{'buffer':0,'byteOffset':0,'byteLength':len(pos),'target':34962},{'buffer':0,'byteOffset':len(pos),'byteLength':len(idx),'target':34963}],'accessors':access}
 data=json.dumps(g,separators=(',',':')).encode();data+=b' '*((-len(data))%4)
 path=OUT/(name+'.glb');path.write_bytes(struct.pack('<III',0x46546c67,2,28+len(data)+len(blob))+struct.pack('<II',len(data),0x4e4f534a)+data+struct.pack('<II',len(blob),0x004e4942)+blob)
 print(name,len(inds)//3,path.stat().st_size)
vessel('beaker',[(0,0),(.035,0),(.035,.09),(.032,.09),(.032,.003),(0,.003)],True,True)
vessel('test-tube',[(0,0),(.006,.002),(.01,.008),(.01,.15),(.008,.15),(.008,.01),(0,.004)])
vessel('flask',[(0,0),(.045,0),(.045,.015),(.014,.11),(.014,.14),(.012,.14),(.012,.11),(.042,.015),(.042,.003),(0,.003)])
vessel('gas-tube',[(.003,0),(.003,.16),(.002,.16),(.002,0)])
vessel('liquid',[(0,-.5),(1,-.5),(1,.5),(0,.5)],colour=(.5,.85,.95,.5))
vessel('particle',[(0,0),(.7,.15),(1,.5),(.7,.85),(0,1)],colour=(1,1,1,.6))
