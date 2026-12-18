"""Generate the VIGYAN LENS temporary beaker. Original geometry, CC0-1.0."""
from pathlib import Path
import json, math, struct
vertices=[]
indices=[]
def quad(points):
    start=len(vertices)
    vertices.extend(points)
    indices.extend([start,start+1,start+2,start,start+2,start+3])
segments=48
# A revolved cross section forms the bottom, inner wall and open lip.
profile=[(0,0),(.035,0),(.035,.09),(.032,.09),(.032,.004),(0,.004)]
for i in range(segments):
    a,b=2*math.pi*i/segments,2*math.pi*(i+1)/segments
    for (r,y),(s,z) in zip(profile,profile[1:]):
        quad([(r*math.cos(a),y,r*math.sin(a)),(r*math.cos(b),y,r*math.sin(b)),
              (s*math.cos(b),z,s*math.sin(b)),(s*math.cos(a),z,s*math.sin(a))])
positions=b''.join(struct.pack('<3f',*v) for v in vertices)
elements=struct.pack('<'+'H'*len(indices),*indices)
blob=positions+elements
blob+=b'\0'*((-len(blob))%4)
gltf={"asset":{"version":"2.0","generator":"VIGYAN LENS procedural CC0 beaker"},
 "extensionsUsed":["KHR_materials_unlit"],"scene":0,"scenes":[{"nodes":[0]}],
 "nodes":[{"mesh":0}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1,"material":0}]}],
 "materials":[{"name":"Temporary frosted glass","doubleSided":True,"alphaMode":"BLEND",
 "pbrMetallicRoughness":{"baseColorFactor":[.35,.85,.95,.48],"metallicFactor":0,"roughnessFactor":.65},
 "extensions":{"KHR_materials_unlit":{}}}],
 "buffers":[{"byteLength":len(blob)}],
 "bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":len(positions),"target":34962},
 {"buffer":0,"byteOffset":len(positions),"byteLength":len(elements),"target":34963}],
 "accessors":[{"bufferView":0,"componentType":5126,"count":len(vertices),"type":"VEC3",
 "min":[-.035,0,-.035],"max":[.035,.09,.035]},
 {"bufferView":1,"componentType":5123,"count":len(indices),"type":"SCALAR"}]}
data=json.dumps(gltf,separators=(',',':')).encode()
data+=b' '*((-len(data))%4)
out=Path(__file__).resolve().parents[2]/'Android/src/platform/ar/src/main/assets/models/beaker.glb'
out.parent.mkdir(parents=True,exist_ok=True)
out.write_bytes(struct.pack('<III',0x46546c67,2,28+len(data)+len(blob))+
 struct.pack('<II',len(data),0x4e4f534a)+data+struct.pack('<II',len(blob),0x004e4942)+blob)
print(out.name,len(vertices),len(indices)//3,out.stat().st_size)
